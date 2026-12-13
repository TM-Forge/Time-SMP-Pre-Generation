package studio.timeandtime.claimmap;

import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Combat tagging (combat-log). A player who takes real damage (PvP, mob or
 * environment) while in Survival/Adventure is "in combat" for
 * {@link ClaimMapConfig#combatTagSeconds} seconds. While tagged, leaving the
 * fight — disconnecting, or changing dimension (which covers {@code /home},
 * {@code /tpa}, the world commands and nether/end portals) — kills them.
 */
public final class CombatTagManager {

	private final ClaimMapConfig config;
	/** Player -> epoch ms the tag expires. */
	private final Map<UUID, Long> combatUntil = new ConcurrentHashMap<>();
	/** Player -> the last whole-second value shown, so the bar changes once a second. */
	private final Map<UUID, Long> lastShown = new ConcurrentHashMap<>();

	public CombatTagManager(ClaimMapConfig config) {
		this.config = config;
	}

	private boolean enabled() {
		return config.combatTagEnabled;
	}

	private long durationMs() {
		return Math.max(1, config.combatTagSeconds) * 1000L;
	}

	/** True while {@code player} is tagged. */
	public boolean inCombat(UUID player) {
		if (player == null || !enabled()) return false;
		Long until = combatUntil.get(player);
		return until != null && until > System.currentTimeMillis();
	}

	/** Tags the victim (and the attacker, when there is one) after real damage lands. */
	public void mark(UUID victim, UUID attacker) {
		if (!enabled()) return;
		long until = System.currentTimeMillis() + durationMs();
		if (victim != null) combatUntil.put(victim, until);
		if (attacker != null) combatUntil.put(attacker, until);
	}

	/** Drops a player's tag (death, safety reached, disconnect handled elsewhere). */
	public void clear(UUID player) {
		if (player == null) return;
		combatUntil.remove(player);
		lastShown.remove(player);
	}

	/** Per-tick: count down, show the remaining seconds, and clear finished tags. */
	public void tick(MinecraftServer server) {
		if (!enabled()) {
			if (!combatUntil.isEmpty()) {
				combatUntil.clear();
				lastShown.clear();
			}
			return;
		}
		long now = System.currentTimeMillis();
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			UUID id = player.getUUID();
			Long until = combatUntil.get(id);
			if (until == null) continue;
			if (until <= now) {
				clear(id);
				ActionBar.send(player, "§a[Combat] ปลอดภัยแล้ว — ออกจากสถานะต่อสู้");
				continue;
			}
			long seconds = (until - now + 999L) / 1000L;
			Long shown = lastShown.put(id, seconds);
			if (shown == null || shown != seconds) {
				ActionBar.send(player, "§c[Combat] ห้ามออก/เปลี่ยนมิติ §e" + seconds
						+ "§c วิ §7" + bar(seconds));
			}
		}
	}

	/**
	 * Kills a tagged player who tried to leave the fight.
	 *
	 * <p>The disconnect event is fired on the Netty network thread, while the
	 * dimension-change event runs on the server thread. Dying spawns the dropped
	 * items as entities, and c2me refuses entity spawns off the server thread
	 * ("Async entity load"), which aborted the kill right after the death message
	 * was announced — so combat-loggers stayed alive and kept every item. Always
	 * run the death on the server thread, before the player is removed.
	 */
	public void killIfTagged(ServerPlayer player, String reason) {
		if (player == null || !inCombat(player.getUUID())) return;
		clear(player.getUUID());
		MinecraftServer server = player.level().getServer();
		if (server == null) return;
		Runnable kill = () -> {
			if (player.isRemoved() || !player.isAlive()) return;
			// The 30s spawn protection (and the lobby) cancel generic damage, so a
			// freshly joined/respawned logger would shrug off the penalty; drop it.
			WorldSpawnProtection protection = ClaimMap.instance() == null ? null : ClaimMap.instance().spawnProtection();
			if (protection != null) protection.clearProtection(player);
			server.getPlayerList().broadcastSystemMessage(Component.literal(
					"§c[Combat] §f" + player.getScoreboardName() + " §cหนีการต่อสู้ (" + reason + ") และถูกสังหาร"), false);
			player.hurtServer(player.level(), player.damageSources().genericKill(), Float.MAX_VALUE);
		};
		if (server.isSameThread()) {
			kill.run();
		} else {
			server.execute(kill);
		}
	}

	/** The green/grey "|||||" bar for {@code seconds}, up to ten cells. */
	private static String bar(long seconds) {
		int filled = (int) Math.min(10, Math.max(0, (seconds + 2) / 3));
		StringBuilder sb = new StringBuilder("§a");
		for (int i = 0; i < 10; i++) {
			if (i == filled) sb.append("§7");
			sb.append('|');
		}
		return sb.toString();
	}
}
