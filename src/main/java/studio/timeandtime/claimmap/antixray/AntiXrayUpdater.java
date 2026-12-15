package studio.timeandtime.claimmap.antixray;

import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;
import studio.timeandtime.claimmap.ClaimMap;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Hands the <em>real</em> block state of a just-mined block back to the player
 * who mined it, without going through the anti-xray obfuscation.
 *
 * <p>The old implementation called {@code ServerChunkCache#blockChanged}, which
 * is a server-wide "this block changed" notification: it sends the true state
 * to every tracking player and marks the chunk dirty. That had two effects:
 * <ul>
 *   <li>every player near a mined block got a free x-ray (the ore around it was
 *       revealed to them as well), and</li>
 *   <li>the update bypassed the chunk-packet obfuscation, so a block that the
 *       engine was hiding came back as its real state — reported as "กล่องด้าน
 *       หน้ากลายเป็นหิน" / "ขุดแล้วเป็นหินสลับกันไปมา".</li>
 * </ul>
 *
 * <p>Now the reveal is a targeted {@link ClientboundBlockUpdatePacket} to the
 * single player who broke the block, a radius of exactly one block, and a short
 * TTL so a re-sent chunk does not hide the vein the player is standing in.
 */
public final class AntiXrayUpdater {
	private AntiXrayUpdater() {
	}

	/** Revealed positions, per level: {@code (chunk) -> (pos -> expiry millis)}. */
	private static final Map<ServerLevel, Map<Long, Long>> REVEALED = new ConcurrentHashMap<>();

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

	public static void revealAround(ServerLevel level, BlockPos center, int radius) {
		if (level == null || center == null || radius < 1) return;
		var cfg = ClaimMap.activeConfig();
		if (cfg == null || !cfg.antiXrayEnabled || cfg.antiXrayMode <= 0) return;
		int r = Math.min(3, radius);
		int minY = level.getMinY();
		int maxY = level.getMaxY();
		int cx = center.getX();
		int cy = center.getY();
		int cz = center.getZ();
		long now = System.currentTimeMillis();
		long expire = now + AntiXrayRevealPolicy.REVEAL_TTL_MS;
		Map<Long, Long> revealed = REVEALED.computeIfAbsent(level, k -> new ConcurrentHashMap<>());
		prune(revealed, now);
		for (int dx = -r; dx <= r; dx++) {
			for (int dy = -r; dy <= r; dy++) {
				int y = cy + dy;
				// Breaking a block near the world floor (e.g. bedrock at y=-63)
				// used to scan past the bottom and crash the server tick.
				if (!withinBuildHeight(y, minY, maxY)) continue;
				for (int dz = -r; dz <= r; dz++) {
					if (dx == 0 && dy == 0 && dz == 0) continue;
					if (Math.abs(dx) + Math.abs(dy) + Math.abs(dz) > r) continue;
					revealed.put(BlockPos.asLong(cx + dx, y, cz + dz), expire);
				}
			}
		}
	}

	/**
	 * Reveals a mined block to the player who mined it and to nobody else.
	 *
	 * <p>Also records the whole radius (the block plus its six faces) so a chunk
	 * that gets resent within the TTL keeps showing the true state.
	 */
	public static void revealTo(ServerPlayer breaker, ServerLevel level, BlockPos pos) {
		if (breaker == null || level == null || pos == null) return;
		var cfg = ClaimMap.activeConfig();
		if (cfg == null || !cfg.antiXrayEnabled || cfg.antiXrayMode <= 0) return;
		revealAround(level, pos, AntiXrayRevealPolicy.revealRadius());
		// The broken block itself is always sent explicitly: it is now air.
		send(breaker, level, pos);
		for (var dir : net.minecraft.core.Direction.values()) {
			send(breaker, level, pos.relative(dir));
		}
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
	 * chunk: the player already saw the real block here, and hiding it again
	 * would make a dug-out vein turn back into stone.
	 */
	public static boolean isRevealed(ServerLevel level, long packedPos) {
		if (level == null) return false;
		Map<Long, Long> revealed = REVEALED.get(level);
		if (revealed == null || revealed.isEmpty()) return false;
		Long expire = revealed.get(packedPos);
		if (expire == null) return false;
		if (!AntiXrayRevealPolicy.stillRevealed(System.currentTimeMillis(), expire,
				AntiXrayRevealPolicy.REVEAL_TTL_MS)) {
			revealed.remove(packedPos);
			return false;
		}
		return true;
	}

	/** Drops reveals for a level that unloaded, so the map cannot grow forever. */
	public static void forget(ServerLevel level) {
		if (level != null) REVEALED.remove(level);
	}

	private static void prune(Map<Long, Long> revealed, long now) {
		if (revealed.size() < 4096) return;
		revealed.entrySet().removeIf(e -> e.getValue() <= now);
	}

}
