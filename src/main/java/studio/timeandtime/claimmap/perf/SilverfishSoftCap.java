package studio.timeandtime.claimmap.perf;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.Silverfish;
import net.minecraft.world.phys.AABB;
import studio.timeandtime.claimmap.ActionBar;
import studio.timeandtime.claimmap.ClaimMap;
import studio.timeandtime.claimmap.ClaimMapConfig;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Soft cap for the silverfish the {@code Infested} effect spawns.
 *
 * <p>An infested farm can walk a single player's swarm into the hundreds within
 * seconds, and every silverfish ticks pathfinding and AI. Killing the excess
 * would delete the XP the player earned, so the spawn is throttled instead:</p>
 *
 * <ul>
 *   <li>below {@code softCap}: every spawn batch is allowed,</li>
 *   <li>from {@code softCap} up to {@code hardCap}: an ever smaller share of
 *       batches is allowed,</li>
 *   <li>at or above {@code hardCap}, or while the server runs slow
 *       ({@code msptLimit}): the batch is refused for now.</li>
 * </ul>
 *
 * <p>The swarm is counted around the spawn point, so two players near the same
 * farm share the budget instead of each getting a full swarm. The count is
 * refreshed every {@code sampleTicks} ticks, not per hit, so the cap costs one
 * entity scan per second.</p>
 *
 * <p>{@link #spawnChance} is pure maths so the bands are testable without a
 * running server.</p>
 */
public final class SilverfishSoftCap {

	/** Box half-width used to count a swarm, so stepping aside does not reset it. */
	private static final double DEFAULT_CLUSTER_RADIUS = 16.0;

	private final Map<UUID, Swarm> swarms = new HashMap<>();
	private boolean warnedSlow;
	private boolean warnedFull;

	/** Per-player sample: how many silverfish are near them, refreshed once a second. */
	private static final class Swarm {
		int count;
		long sampledAtTick;
	}

	/** How many silverfish are within {@code radius} blocks of the point. */
	public static int count(ServerLevel level, double x, double y, double z, double radius) {
		if (level == null) return 0;
		AABB box = new AABB(x - radius, y - radius, z - radius, x + radius, y + radius, z + radius);
		List<Silverfish> found = level.getEntitiesOfClass(Silverfish.class, box, Entity::isAlive);
		return found.size();
	}

	/**
	 * Band decision for one spawn batch, as the probability of being allowed.
	 *
	 * @param near      silverfish already around the spawn point
	 * @param mspt      the server's average tick time in milliseconds (0 = unknown)
	 * @param softCap   full speed below this count
	 * @param hardCap   nothing spawns at or above this count
	 * @param msptLimit start throttling once the average tick time reaches this
	 * @return 1.0 allow, 0.0 refuse, in between = chance to allow
	 */
	public static double spawnChance(int near, long mspt, int softCap, int hardCap, int msptLimit) {
		int soft = Math.max(1, softCap);
		int hard = Math.max(soft + 1, hardCap);
		if (near >= hard) return 0.0;
		double ratio = (double) Math.max(0, near - soft) / (double) (hard - soft);
		double byCount = near < soft ? 1.0 : 1.0 - ratio;
		if (msptLimit > 0 && mspt >= msptLimit) {
			// Slow server: cut the allowance further, but never to zero on server
			// load alone, so a lone farm keeps ticking instead of stalling.
			byCount = Math.min(byCount, 0.1 + 0.4 * (1.0 - ratio));
		}
		return Math.max(0.0, Math.min(1.0, byCount));
	}

	/** Rolls {@link #spawnChance} against the live config. */
	public boolean allowSpawn(int near, long mspt) {
		ClaimMapConfig config = ClaimMap.activeConfig();
		if (config == null || !config.silverfishSoftCapEnabled) return true;
		double chance = spawnChance(near, mspt, config.silverfishSoftCap, config.silverfishSoftCapHard,
				config.silverfishSoftCapMspt);
		if (chance >= 1.0) return true;
		if (chance <= 0.0) return false;
		return ThreadLocalRandom.current().nextDouble() < chance;
	}

	/**
	 * Called from the spawn mixin for every {@code Infested} pulse.
	 *
	 * @param owner the player whose hit triggered the effect, or null when the
	 *              effect fired with no attributable attacker
	 */
	public boolean shouldSpawn(ServerLevel level, ServerPlayer owner, double x, double y, double z) {
		ClaimMapConfig config = ClaimMap.activeConfig();
		if (config == null || !config.silverfishSoftCapEnabled) return true;
		if (level == null || level.getServer() == null) return true;

		ServerPlayer target = owner != null ? owner : nearestPlayerTo(level, x, y, z);
		if (target == null) return true;
		long mspt = averageMspt(level.getServer());
		int near = sample(level, target, x, y, z, config);
		boolean allow = allowSpawn(near, mspt);
		if (!allow) notify(target, config, mspt);
		return allow;
	}

	/** Refreshes a player's swarm count at most once per configured sample window. */
	private int sample(ServerLevel level, ServerPlayer player, double x, double y, double z, ClaimMapConfig config) {
		int window = Math.max(20, config.silverfishSoftCapSampleTicks);
		long now = level.getGameTime();
		Swarm swarm = swarms.computeIfAbsent(player.getUUID(), key -> new Swarm());
		if (now - swarm.sampledAtTick >= window) {
			double radius = Math.max(1, config.silverfishSoftCapRadius);
			swarm.count = count(level, x, y, z, radius);
			swarm.sampledAtTick = now;
		}
		return swarm.count;
	}

	private static ServerPlayer nearestPlayerTo(ServerLevel level, double x, double y, double z) {
		ServerPlayer best = null;
		double bestSq = Double.MAX_VALUE;
		for (ServerPlayer player : level.players()) {
			double d = player.distanceToSqr(x, y, z);
			if (d < bestSq) {
				bestSq = d;
				best = player;
			}
		}
		return best;
	}

	/** Shows one short action-bar line per band change, never a per-hit spam. */
	private void notify(ServerPlayer player, ClaimMapConfig config, long mspt) {
		boolean slow = config.silverfishSoftCapMspt > 0 && mspt >= config.silverfishSoftCapMspt;
		if (slow && !warnedSlow) {
			warnedSlow = true;
			warnedFull = false;
			ActionBar.send(player, "§7เซิร์ฟเวอร์เริ่มหนัก — §eมอดจาก Infested เกิดช้าลงชั่วคราว");
		} else if (!slow && !warnedFull) {
			warnedFull = true;
			warnedSlow = false;
			ActionBar.send(player, "§7มอดใกล้คุณถึงเพดาน (§e" + config.silverfishSoftCapHard
					+ "§7) — §eเก็บก่อนแล้วเกิดใหม่");
		}
	}

	/** Average tick time in ms, or 0 when the server has not measured yet. */
	public static long averageMspt(MinecraftServer server) {
		if (server == null) return 0L;
		// tickTimesNanos is the raw ring Minecraft uses for its own "Can't keep up"
		// report; it is not exposed as a field, so the server's smoothed value is used.
		float ms = server.getCurrentSmoothedTickTime();
		return ms <= 0.0F ? 0L : (long) ms;
	}

	/** Drops a player's sample when they leave, so the map cannot grow forever. */
	public void forget(UUID player) {
		if (player != null) swarms.remove(player);
	}
}
