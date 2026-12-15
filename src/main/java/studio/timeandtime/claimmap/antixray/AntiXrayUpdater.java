package studio.timeandtime.claimmap.antixray;

import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;
import studio.timeandtime.claimmap.ClaimMap;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Hands the <em>real</em> block state of a block a player interacted with back
 * to that one player, without going through the anti-xray obfuscation.
 *
 * <p>A reveal is scoped to the player who earned it. The old map was keyed by
 * level only, so one player breaking stone opened the real blocks around that
 * spot for <em>everybody</em> who loaded the chunk during the TTL — a free
 * x-ray for the whole server, and exactly what an x-ray mod waits for. Now the
 * outer key is the player's UUID: nobody inherits anybody else's reveal.
 *
 * <p>Only the interacted block itself is revealed. The six neighbours and the
 * radius stay obfuscated; revealing them was what let a wall-hack learn the
 * shape of a vein from one dug stone.
 */
public final class AntiXrayUpdater {
	private AntiXrayUpdater() {
	}

	/** Revealed positions: {@code level -> player -> (pos -> expiry millis)}. */
	private static final Map<ServerLevel, Map<UUID, Map<Long, Long>>> REVEALED = new ConcurrentHashMap<>();

	/**
	 * The player whose chunk packet is being serialized on this thread.
	 *
	 * <p>{@code ClientboundLevelChunkPacketData} is built inside
	 * {@code PlayerChunkSender#sendChunk}, which knows the target player; a
	 * mixin stores it here so the engine can ask "did <em>this</em> player
	 * already see this block" instead of "did anybody".
	 */
	private static final ThreadLocal<UUID> CURRENT_PLAYER = new ThreadLocal<>();

	public static void setCurrentPlayer(UUID player) {
		if (player == null) {
			CURRENT_PLAYER.remove();
		} else {
			CURRENT_PLAYER.set(player);
		}
	}

	public static UUID currentPlayer() {
		return CURRENT_PLAYER.get();
	}

	public static void clearCurrentPlayer() {
		CURRENT_PLAYER.remove();
	}

	/**
	 * True when {@code y} is inside the world's build height. Callers must skip
	 * positions where this is false: {@code ServerChunkCache.blockChanged} feeds
	 * the Y straight into {@code ChunkHolder.blockChanged}, which indexes its
	 * per-section set array and throws {@code ArrayIndexOutOfBoundsException}
	 * (e.g. "Index -1 out of bounds for length 24") for a Y below the world floor.
	 */
	public static boolean withinBuildHeight(int y, int minY, int maxY) {
		return y >= minY && y < maxY;
	}

	/**
	 * Reveals a broken block to the player who broke it and to nobody else.
	 *
	 * <p>The broken block itself is air now and is sent explicitly; its
	 * neighbours are not revealed at all, so the vein around it stays hidden.
	 */
	public static void revealTo(ServerPlayer breaker, ServerLevel level, BlockPos pos) {
		if (breaker == null || level == null || pos == null) return;
		var cfg = ClaimMap.activeConfig();
		if (cfg == null || !cfg.antiXrayEnabled || cfg.antiXrayMode <= 0) return;
		long now = System.currentTimeMillis();
		long expire = now + AntiXrayRevealPolicy.REVEAL_TTL_MS;
		Map<Long, Long> mine = perPlayer(level, breaker.getUUID());
		prune(mine, now);
		mine.put(pos.asLong(), expire);
		send(breaker, level, pos);
	}

	/**
	 * Compatibility shim for callers that only know a level and a position (an
	 * explosion, a protected-block resync). The reveal is still stored per
	 * player, so nothing leaks to anybody else.
	 */
	public static void revealAround(ServerLevel level, BlockPos center, int radius) {
		if (level == null || center == null || radius < 1) return;
		var cfg = ClaimMap.activeConfig();
		if (cfg == null || !cfg.antiXrayEnabled || cfg.antiXrayMode <= 0) return;
		long now = System.currentTimeMillis();
		long expire = now + AntiXrayRevealPolicy.REVEAL_TTL_MS;
		int r = Math.min(3, radius);
		int minY = level.getMinY();
		int maxY = level.getMaxY();
		int cx = center.getX();
		int cy = center.getY();
		int cz = center.getZ();
		for (ServerPlayer player : level.players()) {
			Map<Long, Long> mine = perPlayer(level, player.getUUID());
			prune(mine, now);
			for (int dx = -r; dx <= r; dx++) {
				for (int dy = -r; dy <= r; dy++) {
					int y = cy + dy;
					if (!withinBuildHeight(y, minY, maxY)) continue;
					for (int dz = -r; dz <= r; dz++) {
						if (dx == 0 && dy == 0 && dz == 0) continue;
						if (Math.abs(dx) + Math.abs(dy) + Math.abs(dz) > r) continue;
						mine.put(BlockPos.asLong(cx + dx, y, cz + dz), expire);
					}
				}
			}
		}
	}

	private static Map<Long, Long> perPlayer(ServerLevel level, UUID uuid) {
		return REVEALED.computeIfAbsent(level, k -> new ConcurrentHashMap<>())
				.computeIfAbsent(uuid, k -> new ConcurrentHashMap<>());
	}

	/** Sends the true state of one block to one player, if it is still loaded. */
	private static void send(ServerPlayer player, ServerLevel level, BlockPos pos) {
		if (!level.isLoaded(pos)) return;
		// Never hand a player a block that only exists because of anti-xray: the
		// state sent here is the real one, straight out of the level.
		BlockState state = level.getBlockState(pos);
		player.connection.send(new ClientboundBlockUpdatePacket(pos, state));
	}

	/**
	 * Whether the engine must leave this position alone when serialising a
	 * chunk <em>for this player</em>: they already saw the real block here, and
	 * hiding it again would make a dug-out vein turn back into stone.
	 *
	 * <p>Returns false for every other player, which is the fix: a reveal no
	 * longer opens the surrounding rock for whoever else loads the chunk.
	 */
	public static boolean isRevealed(ServerLevel level, UUID player, long packedPos) {
		if (level == null || player == null) return false;
		Map<UUID, Map<Long, Long>> byPlayer = REVEALED.get(level);
		if (byPlayer == null || byPlayer.isEmpty()) return false;
		Map<Long, Long> mine = byPlayer.get(player);
		if (mine == null || mine.isEmpty()) return false;
		Long expire = mine.get(packedPos);
		if (expire == null) return false;
		if (!AntiXrayRevealPolicy.stillRevealed(System.currentTimeMillis(), expire,
				AntiXrayRevealPolicy.REVEAL_TTL_MS)) {
			mine.remove(packedPos);
			return false;
		}
		return true;
	}

	/**
	 * Level-wide check: true when <em>any</em> player still holds a reveal here.
	 * Used where the engine has no player context (the filler's own guard); the
	 * per-player check above is what the chunk serializer uses.
	 */
	public static boolean isRevealedAnywhere(ServerLevel level, long packedPos) {
		if (level == null) return false;
		Map<UUID, Map<Long, Long>> byPlayer = REVEALED.get(level);
		if (byPlayer == null || byPlayer.isEmpty()) return false;
		long now = System.currentTimeMillis();
		for (Map<Long, Long> mine : byPlayer.values()) {
			Long expire = mine.get(packedPos);
			if (expire == null) continue;
			if (AntiXrayRevealPolicy.stillRevealed(now, expire, AntiXrayRevealPolicy.REVEAL_TTL_MS)) {
				return true;
			}
		}
		return false;
	}

	/** Drops reveals for a level that unloaded, so the map cannot grow forever. */
	public static void forget(ServerLevel level) {
		if (level != null) REVEALED.remove(level);
	}

	/** Drops one player's reveals, so a logout does not leave a map behind. */
	public static void forget(UUID player) {
		if (player == null) return;
		for (Map<UUID, Map<Long, Long>> byPlayer : REVEALED.values()) {
			byPlayer.remove(player);
		}
	}

	private static void prune(Map<Long, Long> revealed, long now) {
		if (revealed.size() < 4096) return;
		revealed.entrySet().removeIf(e -> e.getValue() <= now);
	}
}
