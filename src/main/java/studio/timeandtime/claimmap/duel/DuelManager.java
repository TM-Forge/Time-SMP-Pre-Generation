package studio.timeandtime.claimmap.duel;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.Vec3;
import studio.timeandtime.claimmap.ActionBar;
import studio.timeandtime.claimmap.ClaimMap;
import studio.timeandtime.claimmap.ClaimMapConfig;
import studio.timeandtime.claimmap.CombatTagManager;
import studio.timeandtime.claimmap.WorldSpawnProtection;
import studio.timeandtime.claimmap.world.SavedPos;
import studio.timeandtime.claimmap.world.WorldDefinition;
import studio.timeandtime.claimmap.world.WorldManager;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The {@code /duel} arena.
 *
 * <p>Someone opens a challenge to everyone; the first player to accept becomes
 * the opponent. Both are warped to a single random safe spot in the
 * {@code find} world (same block, facing each other), given the normal 30s
 * spawn protection as a preparation window, then fight. The loser dies and
 * respawns in the lobby as usual; the winner gets 60 seconds to loot, during
 * which every world change is locked (only {@code /pl} or waiting out the timer
 * works), after which they are warped back to exactly where they stood before
 * the duel.
 *
 * <p>The duel is <b>not</b> time-limited: it ends only when someone dies, leaves
 * the game mid-fight (which counts as a loss + death) or the winner finishes
 * looting. If the arena cannot be found the challenge is cancelled rather than
 * dropping the players on the world spawn.
 */
public final class DuelManager {
	/** Scoreboard tag marking items dropped by a duel so the 30-minute sweeper skips them. */
	public static final String DUEL_DROP_TAG = "timesmp_duel_drop";

	private static final int ARENA_RADIUS_FALLBACK = 10000;
	private static final int DROP_TAG_RADIUS = 6;

	private final ClaimMapConfig config;
	private final WorldManager worldManager;

	/** Open challenges: challenger UUID -> expiry epoch ms. */
	private final Map<UUID, Long> challenges = new ConcurrentHashMap<>();
	/** Pending restore of a player's permanent {@code find} position (null pos = was unset). */
	private final Map<UUID, FindSnapshot> findSnapshots = new ConcurrentHashMap<>();

	private volatile Duel active;

	public DuelManager(ClaimMapConfig config, WorldManager worldManager) {
		this.config = config;
		this.worldManager = worldManager;
	}

	/** Registers the global duel hooks (death, level change, disconnect). */
	public void register() {
		net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
			if (entity instanceof ServerPlayer sp) onDeath(sp);
		});
		net.fabricmc.fabric.api.entity.event.v1.ServerEntityLevelChangeEvents.AFTER_PLAYER_CHANGE_LEVEL.register(
				(player, origin, destination) -> onLevelChange(player, origin));
		net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.DISCONNECT.register(
				(handler, server) -> {
					if (handler.player != null) onDisconnect(handler.player);
				});
	}

	public boolean enabled() {
		return config.duelEnabled;
	}

	private long collectSeconds() {
		return Math.max(5, config.duelReturnCountdownSeconds);
	}

	private long challengeSeconds() {
		return Math.max(10, config.duelChallengeTimeoutSeconds);
	}

	private record FindSnapshot(WorldDefinition def, SavedPos pos) {
	}

	/** Where a player should be returned after the duel. */
	public record DuelSpot(String worldName, double x, double y, double z, float yaw, float pitch) {
	}

	/** A listed open challenge for the GUI. */
	public record ChallengeInfo(String name, UUID id, long secondsLeft) {
	}

	private static final class Duel {
		UUID a;
		UUID b;
		DuelSpot spotA;
		DuelSpot spotB;
		ServerLevel findLevel;
		long protectUntilMs;
		boolean started;
		UUID winner;
		long collectUntilMs;
		long lastCollectShown = -1;
		ServerLevel pendingTagLevel;
		BlockPos pendingTagPos;

		boolean isParticipant(UUID id) {
			return id != null && (id.equals(a) || id.equals(b));
		}

		UUID other(UUID id) {
			return id == null ? null : (id.equals(a) ? b : a);
		}

		DuelSpot spotOf(UUID id) {
			return id != null && id.equals(a) ? spotA : spotB;
		}
	}

	// ---- open challenges ----------------------------------------------------

	public List<ChallengeInfo> openChallenges() {
		MinecraftServer server = ClaimMap.getServer();
		List<ChallengeInfo> out = new ArrayList<>();
		if (server == null) return out;
		long now = System.currentTimeMillis();
		for (Map.Entry<UUID, Long> e : challenges.entrySet()) {
			if (e.getValue() <= now) continue;
			ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
			if (p == null) continue;
			out.add(new ChallengeInfo(p.getScoreboardName(), e.getKey(),
					Math.max(0, (e.getValue() - now + 999) / 1000)));
		}
		return out;
	}

	public void openChallenge(ServerPlayer player) {
		if (player == null) return;
		if (!enabled()) {
			player.sendSystemMessage(Component.literal("§c[ท้าประลอง] ระบบท้าประลองปิดอยู่"));
			return;
		}
		UUID id = player.getUUID();
		if (isReturnLocked(id)) {
			player.sendSystemMessage(Component.literal("§c[ท้าประลอง] คุณกำลังดวลอยู่"));
			return;
		}
		long now = System.currentTimeMillis();
		Long existing = challenges.get(id);
		if (existing != null && existing > now) {
			player.sendSystemMessage(Component.literal("§e[ท้าประลอง] คุณเปิดคำท้าไว้แล้ว รอให้มีคนกดรับ"));
			return;
		}
		challenges.put(id, now + challengeSeconds() * 1000L);
		player.sendSystemMessage(Component.literal("§a[ท้าประลอง] เปิดคำท้าแล้ว — รอใครก็ได้กดรับภายใน "
				+ challengeSeconds() + " วินาที"));
		broadcastChallenge(player);
	}

	private void broadcastChallenge(ServerPlayer challenger) {
		MinecraftServer server = ClaimMap.getServer();
		if (server == null) return;
		String name = challenger.getScoreboardName();
		Component line = Component.literal("§6⚔ §e" + name + " §6ท้าประลองทุกคน! §7กด ")
				.append(Component.literal("§a§l[รับคำท้า]")
						.withStyle(s -> s.withClickEvent(new net.minecraft.network.chat.ClickEvent.RunCommand(
								"/duel accept " + name)))
						.withStyle(s -> s.withHoverEvent(new net.minecraft.network.chat.HoverEvent.ShowText(
								Component.literal("§7กดเพื่อรับคำท้าของ " + name)))))
				.append(Component.literal(" §7หรือพิมพ์ §f/duel accept " + name));
		server.getPlayerList().broadcastSystemMessage(line, false);
	}

	public boolean cancelChallenge(ServerPlayer player) {
		if (player == null) return false;
		Long removed = challenges.remove(player.getUUID());
		if (removed == null || removed <= System.currentTimeMillis()) {
			player.sendSystemMessage(Component.literal("§7[ท้าประลอง] คุณไม่มีคำท้าที่เปิดอยู่"));
			return false;
		}
		player.sendSystemMessage(Component.literal("§e[ท้าประลอง] ยกเลิกคำท้าแล้ว"));
		return true;
	}

	// ---- accepting / starting ----------------------------------------------

	public boolean accept(ServerPlayer acceptor, String challengerName) {
		if (acceptor == null || challengerName == null) return false;
		if (!enabled()) {
			acceptor.sendSystemMessage(Component.literal("§c[ท้าประลอง] ระบบท้าประลองปิดอยู่"));
			return false;
		}
		MinecraftServer server = acceptor.level().getServer();
		if (server == null) return false;

		ServerPlayer challenger = server.getPlayerList().getPlayerByName(challengerName);
		if (challenger == null) {
			acceptor.sendSystemMessage(Component.literal("§c[ท้าประลอง] ไม่พบผู้เล่นชื่อ " + challengerName + " ออนไลน์อยู่"));
			return false;
		}
		if (challenger.getUUID().equals(acceptor.getUUID())) {
			acceptor.sendSystemMessage(Component.literal("§c[ท้าประลอง] รับคำท้าของตัวเองไม่ได้"));
			return false;
		}
		Long expiry = challenges.get(challenger.getUUID());
		if (expiry == null || expiry <= System.currentTimeMillis()) {
			challenges.remove(challenger.getUUID());
			acceptor.sendSystemMessage(Component.literal("§c[ท้าประลอง] คำท้านี้หมดอายุแล้ว"));
			return false;
		}
		if (active != null) {
			acceptor.sendSystemMessage(Component.literal("§c[ท้าประลอง] มีการดวลกำลังเกิดขึ้นอยู่ รอให้จบก่อน"));
			return false;
		}

		CombatTagManager combat = ClaimMap.combatTag();
		if (combat != null && (combat.inCombat(challenger.getUUID()) || combat.inCombat(acceptor.getUUID()))) {
			acceptor.sendSystemMessage(Component.literal("§c[ท้าประลอง] ออกจากสถานะต่อสู้ก่อนจึงจะดวลได้"));
			challenger.sendSystemMessage(Component.literal("§c[ท้าประลอง] ออกจากสถานะต่อสู้ก่อนจึงจะดวลได้"));
			return false;
		}

		ServerLevel findLevel;
		WorldDefinition findDef;
		try {
			findLevel = worldManager.loadAndGetLevel("find");
			findDef = worldManager.definitionOf(findLevel);
		} catch (RuntimeException e) {
			acceptor.sendSystemMessage(Component.literal("§c[ท้าประลอง] โหลดโลก find ไม่สำเร็จ: " + e.getMessage()));
			return false;
		}
		if (findLevel == null || findDef == null) {
			acceptor.sendSystemMessage(Component.literal("§c[ท้าประลอง] โลก find ยังไม่พร้อม"));
			return false;
		}

		int radius = ARENA_RADIUS_FALLBACK;
		if (findDef.config() != null && findDef.config().randomSpawnRadius() > 0) {
			radius = findDef.config().randomSpawnRadius();
		}

		// A single search picks one safe block and both fighters spawn on it:
		// findRandomSafeLocation already samples several candidate columns
		// internally, so no outer retry loop is needed. (The old 50-iteration
		// loop multiplied the synchronous 3x3 chunk generation per attempt and
		// stalled the server — dozens of loads for every duel.)
		BlockPos arena = WorldSpawnProtection.findRandomSafeLocation(findLevel, -radius, radius, -radius, radius);
		if (arena == null) {
			challenges.remove(challenger.getUUID());
			broadcast("§c[ท้าประลอง] หาพื้นที่ดวลไม่สำเร็จ ลองเปิดคำท้าใหม่อีกครั้ง");
			return false;
		}

		// Snapshot each player's permanent find position <b>first</b>, then where
		// they are now. Snapshotting find first means that even if the origin
		// snapshot happens to touch a managed world's saved position, the arena
		// can never overwrite the position they need to return to.
		snapshotFind(challenger, findDef);
		snapshotFind(acceptor, findDef);
		// Snapshot where each player is now (for the return warp).
		DuelSpot spotChallenger = snapshotSpot(challenger);
		DuelSpot spotAcceptor = snapshotSpot(acceptor);

		challenges.remove(challenger.getUUID());
		Duel duel = new Duel();
		duel.a = challenger.getUUID();
		duel.b = acceptor.getUUID();
		duel.spotA = spotChallenger;
		duel.spotB = spotAcceptor;
		duel.findLevel = findLevel;
		duel.protectUntilMs = System.currentTimeMillis() + 30_000L;
		this.active = duel;

		double x = arena.getX() + 0.5;
		double y = arena.getY();
		double z = arena.getZ() + 0.5;
		float baseYaw = findLevel.getRandom().nextFloat() * 360f;
		// Same block, 180° apart → the two players face each other.
		// saveOriginPosition=false so warping into the arena can never rewrite
		// find's saved position (the pre-duel origin was already captured).
		worldManager.teleportToPosition(findLevel, challenger, x, y, z, baseYaw, 0f, false);
		worldManager.teleportToPosition(findLevel, acceptor, x, y, z, baseYaw + 180f, 0f, false);

		WorldSpawnProtection protection = spawnProtection();
		if (protection != null) {
			protection.clearProtection(challenger);
			protection.clearProtection(acceptor);
			protection.grantProtection(challenger);
			protection.grantProtection(acceptor);
		}

		broadcast("§6⚔ §e" + challenger.getScoreboardName() + " §6vs §e" + acceptor.getScoreboardName()
				+ " §6เริ่มแล้ว! เตรียมตัว §e30 §6วินาที");
		return true;
	}

	private DuelSpot snapshotSpot(ServerPlayer player) {
		MinecraftServer server = player.level().getServer();
		ServerLevel level = (ServerLevel) player.level();
		String worldName;
		if (server != null && level == server.overworld()) {
			worldName = "main";
			// Record the main-world origin for /main. Only done in the overworld
			// so the duel can never rewrite a managed world's saved position
			// (in particular find's — the arena must not become the new /find).
			worldManager.recordPlayerCurrentWorldPosition(player);
		} else {
			String managed = worldManager.managedWorldName(level);
			worldName = managed != null ? managed : WorldManager.MAIN_WORLD_NAME;
		}
		return new DuelSpot(worldName, player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot());
	}

	private void snapshotFind(ServerPlayer player, WorldDefinition findDef) {
		if (findSnapshots.containsKey(player.getUUID())) return;
		findSnapshots.put(player.getUUID(), new FindSnapshot(findDef, findDef.getSavedPosition(player.getUUID())));
	}

	// ---- death / disconnect / level change ----------------------------------

	/** Called from the global AFTER_DEATH hook. */
	public void onDeath(ServerPlayer player) {
		Duel duel = active;
		if (duel == null || player == null || !duel.isParticipant(player.getUUID())) return;
		if (duel.winner != null) return; // already decided

		UUID loser = player.getUUID();
		UUID winner = duel.other(loser);
		duel.winner = winner;
		duel.collectUntilMs = System.currentTimeMillis() + collectSeconds() * 1000L;
		duel.pendingTagLevel = (ServerLevel) player.level();
		duel.pendingTagPos = player.blockPosition();

		MinecraftServer server = player.level().getServer();
		if (server != null) {
			ServerPlayer w = server.getPlayerList().getPlayer(winner);
			String winnerName = w != null ? w.getScoreboardName() : "ผู้ชนะ";
			broadcast("§c☠ §e" + player.getScoreboardName() + " §cพ่ายแพ้! §e" + winnerName
					+ " §aชนะ — มีเวลา " + collectSeconds() + " วินาทีเก็บของ (§b/pl §aเพื่อกลับก่อนกำหนด)");
		}
	}

	/** Called from the global player disconnect hook. */
	public void onDisconnect(ServerPlayer player) {
		if (player == null) return;
		UUID id = player.getUUID();
		ServerLevel level = (ServerLevel) player.level();
		BlockPos pos = player.blockPosition();
		MinecraftServer server = level.getServer();

		Duel duel = active;
		boolean midFight = duel != null && duel.isParticipant(id) && duel.winner == null;
		if (midFight) {
			// Enforce "leaving mid-duel = loss + death" even during the
			// preparation window (no combat tag yet).
			CombatTagManager combat = ClaimMap.combatTag();
			if (combat != null) combat.killNow(player, "ออกกลางการดวล");
		}
		if (server != null) {
			server.execute(() -> finishDisconnect(id, midFight, level, pos));
		}
	}

	private void finishDisconnect(UUID id, boolean midFight, ServerLevel level, BlockPos pos) {
		restoreFind(id);
		Duel duel = active;
		if (duel == null || !duel.isParticipant(id)) return;

		if (duel.winner == null) {
			if (!midFight) return;
			UUID winner = duel.other(id);
			duel.winner = winner;
			duel.collectUntilMs = System.currentTimeMillis() + collectSeconds() * 1000L;
			duel.pendingTagLevel = level;
			duel.pendingTagPos = pos;
			MinecraftServer server = ClaimMap.getServer();
			String name = server == null ? "คู่ต่อสู้" : nameOf(server, id);
			String winnerName = server == null ? "ผู้ชนะ" : nameOf(server, winner);
			broadcast("§c☠ §e" + name + " §cออกกลางการดวล (แพ้) — §e" + winnerName + " §aชนะ");
		} else if (duel.winner.equals(id)) {
			// Winner left while looting: quietly finish up.
			finalizeDuel(false);
		}
	}

	private String nameOf(MinecraftServer server, UUID id) {
		ServerPlayer p = server.getPlayerList().getPlayer(id);
		return p != null ? p.getScoreboardName() : id.toString().substring(0, 8);
	}

	/** Called from the global level-change hook to restore a {@code find} position. */
	public void onLevelChange(ServerPlayer player, ServerLevel origin) {
		if (player == null || origin == null) return;
		FindSnapshot snap = findSnapshots.get(player.getUUID());
		if (snap != null && snap.def().level() == origin) {
			restoreFind(player.getUUID());
		}
	}

	private void restoreFind(UUID id) {
		FindSnapshot snap = findSnapshots.remove(id);
		if (snap == null) return;
		if (snap.pos() == null) {
			snap.def().clearSavedPosition(id);
		} else {
			SavedPos p = snap.pos();
			snap.def().recordPosition(id, p.x(), p.y(), p.z(), p.yaw(), p.pitch());
		}
	}

	// ---- return lock --------------------------------------------------------

	/** True while {@code id} must not change worlds (whole duel + winner's loot window). */
	public boolean isReturnLocked(UUID id) {
		Duel duel = active;
		if (duel == null || id == null) return false;
		if (duel.winner == null) return duel.isParticipant(id);
		return id.equals(duel.winner);
	}

	/** True while {@code id} is one of the two fighters in the running duel. */
	public boolean isParticipant(UUID id) {
		Duel duel = active;
		return duel != null && duel.isParticipant(id);
	}

	/** True when {@code id} is the winner of the still-running duel. */
	public boolean isWinner(UUID id) {
		Duel duel = active;
		return duel != null && duel.winner != null && duel.winner.equals(id);
	}

	/** {@code /pl}: the winner returns to their pre-duel spot immediately. */
	public void returnNow(ServerPlayer player) {
		if (player == null) return;
		Duel duel = active;
		if (duel == null || duel.winner == null || !duel.winner.equals(player.getUUID())) {
			player.sendSystemMessage(Component.literal(
					"§c[ท้าประลอง] /pl ใช้ได้เฉพาะผู้ชนะ หลังการดวลจบและระหว่างช่วงเก็บของเท่านั้น"));
			return;
		}
		finalizeDuel(true);
	}

	// ---- tick ---------------------------------------------------------------

	public void tick(MinecraftServer server) {
		long now = System.currentTimeMillis();
		// Expire stale open challenges.
		challenges.entrySet().removeIf(e -> e.getValue() <= now);

		Duel duel = active;
		if (duel == null) return;

		// Tag duel drops a tick after death so the dropped item entities exist.
		if (duel.pendingTagPos != null && duel.pendingTagLevel != null) {
			tagDropsNear(duel.pendingTagLevel, duel.pendingTagPos);
			duel.pendingTagPos = null;
			duel.pendingTagLevel = null;
		}

		if (!duel.started && now >= duel.protectUntilMs) {
			duel.started = true;
			broadcast("§6⚔ §aเริ่มต่อสู้ได้เลย!");
		}

		if (duel.winner != null) {
			long left = duel.collectUntilMs - now;
			if (left <= 0) {
				finalizeDuel(true);
				return;
			}
			long secondsLeft = (left + 999) / 1000;
			ServerPlayer winner = server.getPlayerList().getPlayer(duel.winner);
			if (winner != null && duel.lastCollectShown != secondsLeft) {
				duel.lastCollectShown = secondsLeft;
				ActionBar.send(winner, "§a[ผู้ชนะ] เก็บของได้อีก §e" + secondsLeft
						+ "§a วิ §7(§b/pl §7กลับก่อนกำหนด)");
			}
		}
	}

	private void tagDropsNear(ServerLevel level, BlockPos pos) {
		if (level == null || pos == null) return;
		Vec3 center = Vec3.atCenterOf(pos);
		double maxSq = (double) DROP_TAG_RADIUS * DROP_TAG_RADIUS;
		for (Entity entity : level.getAllEntities()) {
			if (entity instanceof ItemEntity item && item.isAlive() && !item.isRemoved()
					&& item.position().distanceToSqr(center) <= maxSq) {
				item.addTag(DUEL_DROP_TAG);
			}
		}
	}

	private void removeTaggedDrops(ServerLevel level) {
		if (level == null) return;
		List<ItemEntity> kill = new ArrayList<>();
		for (Entity entity : level.getAllEntities()) {
			if (entity instanceof ItemEntity item && item.entityTags().contains(DUEL_DROP_TAG)) {
				kill.add(item);
			}
		}
		for (ItemEntity item : kill) {
			item.discard();
		}
	}

	// ---- finalize -----------------------------------------------------------

	private void finalizeDuel(boolean announce) {
		Duel duel = active;
		if (duel == null) return;
		active = null;

		CombatTagManager combat = ClaimMap.combatTag();
		if (combat != null) {
			combat.clear(duel.a);
			combat.clear(duel.b);
		}
		restoreFind(duel.a);
		restoreFind(duel.b);
		removeTaggedDrops(duel.findLevel);

		MinecraftServer server = ClaimMap.getServer();
		if (server != null && duel.winner != null) {
			ServerPlayer winner = server.getPlayerList().getPlayer(duel.winner);
			if (winner != null && winner.isAlive()) {
				DuelSpot spot = duel.spotOf(duel.winner);
				teleportBack(winner, spot);
				if (announce) {
					winner.sendSystemMessage(Component.literal(
							"§a[ท้าประลอง] กลับสู่ตำแหน่งก่อนการดวลแล้ว"));
				}
			}
		}
		if (announce) {
			broadcast("§6[ท้าประลอง] การดวลจบลงแล้ว");
		}
	}

	private void teleportBack(ServerPlayer player, DuelSpot spot) {
		if (spot == null) return;
		MinecraftServer server = player.level().getServer();
		if (server == null) return;
		try {
			ServerLevel dest;
			if ("main".equalsIgnoreCase(spot.worldName())) {
				dest = server.overworld();
			} else {
				dest = worldManager.loadAndGetLevel(spot.worldName());
			}
			worldManager.teleportToPosition(dest, player, spot.x(), spot.y(), spot.z(),
					spot.yaw(), spot.pitch(), false);
		} catch (RuntimeException e) {
			ClaimMap.LOGGER.warn("[duel] Could not return {} to {}: {}",
					player.getScoreboardName(), spot.worldName(), e.getMessage());
		}
	}

	private WorldSpawnProtection spawnProtection() {
		ClaimMap mod = ClaimMap.instance();
		return mod == null ? null : mod.spawnProtection();
	}

	private void broadcast(String message) {
		MinecraftServer server = ClaimMap.getServer();
		if (server == null) return;
		server.getPlayerList().broadcastSystemMessage(Component.literal(message), false);
	}
}
