package studio.timeandtime.claimmap.anticheat;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import studio.timeandtime.claimmap.ClaimMap;
import studio.timeandtime.claimmap.ClaimMapConfig;
import studio.timeandtime.claimmap.DiscordBridge;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Server-side Anti-Cheat engine with VL accumulation, decay, soft-cancel /
 * rubberband, OP + Discord alerts, and automatic kick on threshold.
 */
public final class AntiCheatManager {
	/**
	 * Ping at or above this (ms) is treated as a lag spike: movement checks are
	 * skipped for that packet and a short grace is granted. Ping-aware tuning is
	 * always on (no config key); see {@link #reachAllowance(int)} and friends.
	 */
	private static final int HIGH_PING_MS = 500;

	/**
	 * A measured distance beyond this many blocks is impossible for a real
	 * client and can only come from a stale/desynced position packet. Such a
	 * reading is re-synced and ignored (never flagged), because punishing it was
	 * how honest high-ping players got kicked.
	 */
	public static final double DESYNC_CEILING = 16.0;

	private static Set<Block> rareOres() {
		return Set.of(Blocks.DIAMOND_ORE, Blocks.DEEPSLATE_DIAMOND_ORE, Blocks.ANCIENT_DEBRIS);
	}

	private static Set<Block> baseStones() {
		return Set.of(Blocks.STONE, Blocks.DEEPSLATE, Blocks.NETHERRACK, Blocks.TUFF,
				Blocks.ANDESITE, Blocks.DIORITE, Blocks.GRANITE);
	}

	private final ClaimMapConfig config;
	private final ViolationStore store;
	private final Map<UUID, PlayerACData> players = new ConcurrentHashMap<>();
	private volatile DiscordBridge discord;

	public AntiCheatManager(ClaimMapConfig config, Path dir) {
		this.config = config;
		this.store = new ViolationStore(dir, 30);
	}

	public void attachDiscord(DiscordBridge discord) {
		this.discord = discord;
	}

	public ViolationStore store() {
		return store;
	}

	public PlayerACData data(UUID uuid) {
		return players.computeIfAbsent(uuid, k -> new PlayerACData());
	}

	public void grantGrace(UUID uuid, long durationMs) {
		if (uuid == null) return;
		data(uuid).grantGrace(System.currentTimeMillis(), durationMs);
	}

	/** Rebuild VL after a reconnect from the violation log (see VlPersistencePolicy). */
	public void onPlayerJoin(ServerPlayer player) {
		if (player == null) return;
		PlayerACData d = data(player.getUUID());
		ViolationStore.Record last = store.lastFor(player.getUUID().toString());
		if (last == null || last.vl() <= 0) return;
		long offlineMs = System.currentTimeMillis() - last.t();
		int restored = VlPersistencePolicy.restore(last.vl(), offlineMs);
		if (restored <= 0) return;
		d.vl = restored;
		d.lastViolationMs = last.t();
		ClaimMap.LOGGER.info("[anticheat] restored VL={} for {} after {}m offline",
				restored, player.getScoreboardName(), offlineMs / 60_000L);
	}

	public void clearVl(UUID uuid) {
		PlayerACData d = players.get(uuid);
		if (d != null) d.vl = 0;
	}

	public int vlOf(UUID uuid) {
		PlayerACData d = players.get(uuid);
		return d == null ? 0 : d.vl;
	}

	/** Periodic decay (1 VL every 15s of clean play) and offline cleanup. */
	public void tick(MinecraftServer server) {
		long now = System.currentTimeMillis();
		// Snapshot: a kick from inside freecamTick/signProbeTick calls
		// connection.disconnect(), which removes the player from this very list
		// and used to abort the tick with a ConcurrentModificationException
		// (crash 2026-12-15 19:02:03, right after ray_ was kicked for VL=24).
		for (ServerPlayer p : java.util.List.copyOf(server.getPlayerList().getPlayers())) {
			PlayerACData d = players.get(p.getUUID());
			if (d != null && d.vl > 0
					&& now - d.lastViolationMs >= 15_000L && now - d.lastDecayMs >= 15_000L) {
				d.vl = Math.max(0, d.vl - 1);
				d.lastDecayMs = now;
			}
			freecamTick(p, now);
			fullbrightTick(p, now);
			signProbeTick(p, now);
			graceAuditTick(p, now);
			swapTrackingTick(p, now);
		}
	}

	/**
	 * Grace audit: a player who spent most of a minute in ping grace is either
	 * on a link that bad or is holding the checks off on purpose. Monitor only —
	 * a mobile link on a moving train produces the same numbers.
	 */
	private void graceAuditTick(ServerPlayer p, long now) {
		if (isExempt(p)) return;
		PlayerACData d = data(p.getUUID());
		if (!GracePolicy.isAbnormal(d.graceGrantedInWindowMs)) return;
		if (now - d.lastGraceAlertMs < 300_000L) return;
		d.lastGraceAlertMs = now;
		alert(p, "GraceAbuse", "grace=" + d.graceGrantedInWindowMs + "ms/60s");
	}

	/**
	 * Tracks the two facts the swap hints compare against: how much health was
	 * just lost, and when an armor slot was emptied. Both are server-side
	 * observations, so a client cannot claim a different timeline.
	 */
	private void swapTrackingTick(ServerPlayer p, long now) {
		if (!config.antiCheatSwapEnabled || isExempt(p)) return;
		PlayerACData d = data(p.getUUID());
		float health = p.getHealth();
		if (health < d.lastHealth) {
			float drop = d.lastHealth - health;
			// Ignore the half-heart wobble of regeneration and drowning.
			if (drop > 0.5f) {
				d.lastHealthDrop = drop;
				d.lastHealthDropMs = now;
			}
		}
		d.lastHealth = health;
		boolean head = !p.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).isEmpty();
		boolean chest = !p.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST).isEmpty();
		boolean legs = !p.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.LEGS).isEmpty();
		boolean feet = !p.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.FEET).isEmpty();
		if ((d.hadArmorHead && !head) || (d.hadArmorChest && !chest)
				|| (d.hadArmorLegs && !legs) || (d.hadArmorFeet && !feet)) {
			d.lastArmorBreakMs = now;
		}
		d.hadArmorHead = head;
		d.hadArmorChest = chest;
		d.hadArmorLegs = legs;
		d.hadArmorFeet = feet;
	}

	// ---- Fullbright suspicion (monitor only, never kicks) ------------------

	/**
	 * One {@link FullbrightPolicy} sample per second: is the body standing in
	 * unlit deep ground with no light source, for long enough that an op should
	 * take a look?
	 *
	 * <p>This check deliberately shares nothing with {@link #flag}: it adds no
	 * VL, it cannot cancel an action and it never disconnects. Fullbright mods
	 * write brightness into the client's render state, which the server cannot
	 * see at all; the only observable consequence is a player moving through
	 * pitch-dark ground without carrying light. That is a hint for a human, not
	 * proof, so the output is an alert to ops and nothing else.
	 */
	private void fullbrightTick(ServerPlayer p, long now) {
		if (!config.antiCheatEnabled || "off".equalsIgnoreCase(config.antiCheatMode)) return;
		if (p.isCreative() || p.isSpectator() || p.isDeadOrDying()) return;
		PlayerACData d = data(p.getUUID());
		if (now < d.fullbrightNextSampleMs) return;
		d.fullbrightNextSampleMs = now + FullbrightPolicy.SAMPLE_INTERVAL_MS;

		var level = p.level();
		BlockPos feet = p.blockPosition();
		int blockLight = level.getBrightness(LightLayer.BLOCK, feet);
		boolean survival = p.gameMode.getGameModeForPlayer().isSurvival();
		boolean nightVision = p.hasEffect(MobEffects.NIGHT_VISION);
		boolean glowing = p.hasEffect(MobEffects.GLOWING);
		boolean holdingLight = emitsLight(p.getMainHandItem()) || emitsLight(p.getOffhandItem());

		boolean dark = FullbrightPolicy.isDarkDeepSample(blockLight, feet.getY(), survival,
				nightVision, glowing, holdingLight);
		int count = d.fullbright.record(dark, now);
		if (!FullbrightPolicy.shouldAlert(count, now - d.fullbrightLastAlertMs)) return;

		d.fullbrightLastAlertMs = now;
		d.fullbright.reset();
		String detail = String.format("blockLight=%d y=%d %d samples/3min",
				blockLight, feet.getY(), count);
		// Recorded for ops, never with a VL and never as a kick.
		store.append(new ViolationStore.Record(now, p.getUUID().toString(),
				p.getScoreboardName(), "FullbrightSuspect", 0, "monitor", detail));
		var ev = ClaimMap.events();
		if (ev != null) {
			ev.log("anticheat", "SUSPECT", p.getScoreboardName(), p.getUUID().toString(),
					level.dimension().toString(), p.getBlockX(), p.getBlockY(), p.getBlockZ(),
					"FullbrightSuspect " + detail);
		}
		ClaimMap.LOGGER.warn("[anticheat] {} suspect FullbrightSuspect (monitor only): {}",
				p.getScoreboardName(), detail);
		DiscordBridge dc = this.discord;
		if (dc != null) {
			dc.sendAnticheat("👁 **[Fullbright?]** `" + p.getScoreboardName()
					+ "` เดินในที่มืดสนิทติดกัน " + count + " ครั้งใน 3 นาที (" + detail
					+ ") — เฝ้าดูเท่านั้น ไม่ได้ลงโทษ");
		}
	}

	/** Whether a stack would light the ground next to the player. */
	private static boolean emitsLight(net.minecraft.world.item.ItemStack variety) {
		if (variety == null || variety.isEmpty()) return false;
		return variety.getItem() instanceof BlockItem block
				&& block.getBlock().defaultBlockState().getLightEmission() > 0;
	}

	/** Suspicions inside the current window, for `/ac vl`. */
	public int fullbrightSuspicions(UUID uuid) {
		PlayerACData d = players.get(uuid);
		return d == null ? 0 : d.fullbright.count();
	}

	// ---- Sign translation probe (MC-265322) --------------------------------

	/** The configured probe keys, parsed once per call site (cheap split). */
	private List<String> probeKeys() {
		return SignProbe.parseKeys(config.antiCheatSignProbeKeys);
	}

	/**
	 * Drives one probe cycle per player: first probe a few seconds after
	 * join, then every {@code antiCheatSignProbeSeconds}. A cycle sends one
	 * sign per {@link SignProbe#KEY_LINES} keys, so every configured key is
	 * asked on the first probe; a quick confirming re-probe after a hit lets
	 * two agreeing signs reach the kick threshold. Runs on the server thread.
	 */
	private void signProbeTick(ServerPlayer p, long now) {
		if (!config.antiCheatSignProbeEnabled || isExempt(p)) return;
		PlayerACData d = data(p.getUUID());
		if (d.signJoinMs == 0) {
			d.signJoinMs = now;
			d.signNextAtMs = now + SignProbe.JOIN_DELAY_MS;
			return;
		}
		// A hit the network thread recorded: flag it and drop the rest of the
		// cycle, then re-probe soon for the confirming second hit.
		java.util.List<String> hitKeys = d.signHitKeys;
		if (hitKeys != null) {
			d.signHitKeys = null;
			d.signPending.clear();
			d.signNextAtMs = now + SignProbe.RETRY_AFTER_HIT_MS;
			flag(p, "SignProbe", 10, "keys=" + String.join("|", hitKeys), false);
			return;
		}
		// A dimension change re-probes right away: the freecam is usually turned
		// on after a portal or a warp, and waiting for the next 5-minute cycle
		// leaves the whole mining trip unchecked.
		String dimension = p.level().dimension().identifier().toString();
		if (d.signLastDimension != null && !d.signLastDimension.equals(dimension)) {
			d.signPending.clear();
			d.signNextAtMs = now + SignProbe.JOIN_DELAY_MS;
		}
		d.signLastDimension = dimension;
		// Time out probes the client never answered (blocked or still loading).
		int expired = 0;
		SignProbe.Pending head;
		while ((head = d.signPending.peek()) != null
				&& now - head.sentAtMs() >= SignProbe.REPLY_TIMEOUT_MS) {
			d.signPending.poll();
			expired++;
		}
		if (expired > 0) {
			ClaimMap.LOGGER.info("[anticheat] {} did not answer {} sign probe(s) (blocked or still loading)",
					p.getScoreboardName(), expired);
			// A client that never answers while its connection is healthy is
			// dropping the packet on purpose: that is the fingerprint of a client
			// patched against the probe, not of a slow one. Slow links time out too,
			// so only a healthy ping counts.
			d.signSilentCycles += expired;
			if (d.signSilentCycles >= 3 && pingOf(p) < 300) {
				d.signSilentCycles = 0;
				flag(p, "SignProbeSilent", 3, "no reply to " + expired + " probe(s)", false);
			}
		}
		// The cycle is over when the last sign was answered or timed out;
		// until then only bookkeeping happens here.
		if (!d.signPending.isEmpty()) return;
		if (now < d.signNextAtMs) return;

		java.util.List<String> keys = probeKeys();
		if (keys.isEmpty()) return;
		// One sign per batch: all keys, every cycle, on distinct air blocks.
		java.util.Set<BlockPos> used = new java.util.HashSet<>();
		int sent = 0;
		for (java.util.List<String> batch : SignProbe.batches(keys, SignProbe.KEY_LINES)) {
			SignProbe.Pending pending = SignProbe.send(p, batch, used);
			if (pending != null) {
				d.signPending.add(pending);
				used.add(pending.pos());
				sent++;
			}
		}
		if (sent == 0) {
			// No air block around (solid spawn, chunk not loaded): retry soon.
			d.signNextAtMs = now + 5_000L;
			return;
		}
		d.signNextAtMs = now + probeIntervalMs();
	}

	private long probeIntervalMs() {
		int seconds = config.antiCheatSignProbeSeconds;
		return seconds > 0 ? seconds * 1000L : Long.MAX_VALUE / 4;
	}

	/**
	 * Records a sign reply from the network thread. Returns {@code true} when
	 * the packet answers one of our probes, so the caller cancels vanilla
	 * handling — the fake signs never existed server-side. Only thread-safe
	 * bookkeeping happens here; the VL flag itself is raised later on the
	 * server thread.
	 */
	public boolean onSignReply(ServerPlayer player, BlockPos pos, List<String> lines) {
		PlayerACData d = players.get(player.getUUID());
		if (d == null) return false;
		SignProbe.Pending pending = null;
		for (SignProbe.Pending candidate : d.signPending) {
			if (candidate.pos().equals(pos)) {
				pending = candidate;
				break;
			}
		}
		if (pending == null) return false;
		SignProbe.Reply reply = SignProbe.match(pending, lines);
		if (reply == SignProbe.Reply.UNMATCHED) return false;
		d.signPending.remove(pending);
		if (reply == SignProbe.Reply.HIT) d.signHitKeys = pending.rawKeys();
		return true;
	}

	public void onPlayerQuit(UUID uuid) {
		players.remove(uuid);
	}

	/** The check engine's own exemption test (creative, spectator, disabled). */
	private boolean isExempt(ServerPlayer player) {
		if (!config.antiCheatEnabled || "off".equalsIgnoreCase(config.antiCheatMode)) return true;
		if (player == null || player.isCreative() || player.isSpectator()) return true;
		return false;
	}

	// ---- Ping-aware tolerances ----------------------------------------------
	// Mobile links are jittery: a lag spike can inflate a measured distance by
	// several blocks before the server sees the next packet. Every geometric
	// tolerance grows a little with ping so honest high-ping players are not
	// flagged; a genuine cheat (far above any bonus) still is.

	/** Latency in ms, clamped to [0, 1000]. */
	private static int pingOf(ServerPlayer player) {
		int ping = player.connection.latency();
		if (ping < 0) return 0;
		return Math.min(ping, 1000);
	}

	/**
	 * Ping steps for the geometric allowances. A continuous ramp pays a cheat
	 * for inventing latency (sleep before the packet, padded uplink): every extra
	 * millisecond bought another fraction of a block. A step ladder gives the
	 * same protection to an honest high-ping player at the cap while removing
	 * the reward in between — at 60 ms a cheating client now gets nothing.
	 */
	private static final int[] REACH_STEPS_MS = {0, 100, 250, 500, 750};
	private static final double[] REACH_STEPS = {0.00, 0.20, 0.45, 0.70, 1.00};
	private static final double[] REACH_BREAK_STEPS = {0.00, 0.20, 0.45, 1.00, 1.50};

	private static double step(int pingMs, double[] table) {
		int i = 0;
		while (i + 1 < REACH_STEPS_MS.length && pingMs >= REACH_STEPS_MS[i + 1]) i++;
		return table[i];
	}

	/** Extra attack reach for lag (max +1.0 block), in steps. */
	static double reachAllowance(int pingMs) {
		return step(pingMs, REACH_STEPS);
	}

	/** Extra block-break reach for lag (max +1.5 blocks), in steps. */
	static double reachBreakAllowance(int pingMs) {
		return step(pingMs, REACH_BREAK_STEPS);
	}

	/** Extra horizontal speed for lag (max +0.5 b/tick) — the rate check's is in {@link SpeedPolicy}. */
	static double speedAllowance(int pingMs) {
		return Math.min(0.5, pingMs / 1000.0 * 1.2);
	}

	/** Extra upward jump for lag (max +0.8 block). */
	static double vclipAllowance(int pingMs) {
		return Math.min(0.8, pingMs / 1000.0 * 1.5);
	}

	/** Extra air ticks before the Fly check engages (max +10). */
	static int flyAirAllowance(int pingMs) {
		return pingMs / 100;
	}

	/**
	 * Pure desync test (unit-tested): a distance past {@link #DESYNC_CEILING}
	 * cannot be produced by a genuine client and is treated as stale data.
	 */
	public static boolean isDesync(double dist) {
		return dist > DESYNC_CEILING;
	}

	/**
	 * True when the interaction came from further than the body can reach plus
	 * a full block: the camera was flown away from the body. This is the only
	 * evidence a view-only freecam leaves, because the body it drags around
	 * stays in a legal state (grounded, loaded, outside blocks).
	 *
	 * <p>One flag per 2s window, shared by all three interaction paths, for the
	 * same reason every other reach check dedups: a burst of stale packets must
	 * never stack VL into a kick.</p>
	 */
	private boolean cameraDetached(ServerPlayer player, PlayerACData d, double dist, double limit, long now) {
		if (!config.antiCheatFreecamReachEnabled || config.antiCheatFreecamReachVl <= 0) return false;
		if (!FreecamPolicy.isCameraDetached(dist, limit, d.inGeometryGrace(now))) return false;
		if (now - d.freecamReachWindowStartMs >= 2_000L) {
			d.freecamReachWindowStartMs = now;
			d.freecamReachFlaggedThisWindow = false;
		}
		if (d.freecamReachFlaggedThisWindow) return false;
		d.freecamReachFlaggedThisWindow = true;
		return flag(player, "FreecamReach", config.antiCheatFreecamReachVl,
				String.format("dist=%.2f > %.2f", dist, limit + FreecamPolicy.CAMERA_MARGIN_BLOCKS), true);
	}

	/**
	 * Pure reach test for block breaking (unit-tested): the ping-aware limit is
	 * {@code 5.6 + reachBreakAllowance(ping)}.
	 */
	public static double breakReachLimit(int pingMs) {
		return 5.6 + reachBreakAllowance(pingMs);
	}

	/**
	 * Pure reach test for block breaking (unit-tested): the ping-aware limit is
	 * {@code 5.6 + reachBreakAllowance(ping)}.
	 */
	public static boolean beyondBreakReach(double dist, int pingMs) {
		return dist > breakReachLimit(pingMs);
	}

	/**
	 * Pure reach test for attacking (unit-tested): the ping-aware limit is
	 * {@code 3.85 + reachAllowance(ping)}.
	 */
	public static double attackReachLimit(int pingMs) {
		return 3.85 + reachAllowance(pingMs);
	}

	/**
	 * Pure reach test for attacking (unit-tested): the ping-aware limit is
	 * {@code 3.85 + reachAllowance(ping)}.
	 */
	public static boolean beyondAttackReach(double dist, int pingMs) {
		return dist > attackReachLimit(pingMs);
	}

	// ---- Movement & Packet Checks -------------------------------------------

	/** @return true if the movement packet should be cancelled/rubberbanded. */
	public boolean onMovePacket(ServerPlayer player, double x, double y, double z,
			float yaw, float pitch, boolean onGround, boolean hasPos, boolean hasRot) {
		if (isExempt(player)) return false;
		long now = System.currentTimeMillis();
		PlayerACData d = data(player.getUUID());
		// Any look packet proves the client is alive and aiming: the freecam
		// checks need it to tell a detached camera (keeps rotating while the
		// body hangs) from a dead or stalled connection (stops rotating too).
		if (hasRot) {
			d.lastRotMs = now;
			recordRotation(d, yaw, pitch);
		}
		// Any movement packet — position or look — proves the client is still
		// talking to us. A freecam flown with WASD or a controller never sends
		// a look packet, so liveness can no longer depend on rotation alone.
		d.lastMoveMs = now;
		int ping = pingOf(player);
		boolean lagSpike = ping >= HIGH_PING_MS;
		if (lagSpike) d.grantPingGrace(now, GracePolicy.PING_GRACE_MS);

		// 1. BadPackets (NaN / Infinity / invalid pitch)
		if ((hasPos && (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)))
				|| (hasRot && (!Float.isFinite(pitch) || !Float.isFinite(yaw) || Math.abs(pitch) > 90.05f))) {
			flag(player, "BadPackets", 10, "invalid coords/pitch", true);
			return true;
		}

		// 2. Timer check — a RATE over 5 s, not a packet count. A vanilla client
		//    that splits position and rotation sends ~40 pkt/s, which the old
		//    "> 75 per 2 s" rule read as cheating (every flag in the log was the
		//    exact same 76). At 20 packets per second a vanilla client peaks at
		//    20 and a split client at 40+23 = 63 (position + rotation + the
		//    periodic sprint/onGround packet), well under the 60/s ceiling below.
		//    Two packets per tick are 38-40/s, so the ceiling has to sit above
		//    that, not below it. Nothing is sent to the split client at 20 b/s,
		//    so 60 is only reachable by a timer.
		if (d.moveWindowStartMs == 0) {
			d.moveWindowStartMs = now;
			d.movePacketsInWindow = 1;
		} else {
			d.movePacketsInWindow++;
			long windowMs = now - d.moveWindowStartMs;
			double rate = TimerPolicy.rate(d.movePacketsInWindow, windowMs);
			if (rate > 0) {
				// Learn what this client normally sends for the first minute of
				// play, then hold the ceiling there. A modded HUD or a proxy that
				// honestly sends 70 pkt/s raises its own ceiling instead of being
				// kicked by a constant that does not apply to it; a cheat cannot
				// walk the baseline up because learning stops.
				if (!d.baselineLocked) {
					d.baselinePps = TimerPolicy.learnBaseline(d.baselinePps, rate, false);
					if (d.baselineWindowStartMs == 0) d.baselineWindowStartMs = now;
					if (now - d.baselineWindowStartMs >= 60_000L) d.baselineLocked = true;
				}
				if (!d.inPhysicsGrace(now)) {
					if (TimerPolicy.rateOverCeiling(rate, ping, d.baselinePps)) {
						d.timerOverWindows++;
						if (d.timerOverWindows >= TimerPolicy.OVER_WINDOWS_TO_FLAG) {
							d.timerOverWindows = 0;
							flag(player, "Timer", 4, String.format("%.0f pkt/s > %.0f", rate,
									TimerPolicy.ceiling(d.baselinePps)), false);
						}
					} else {
						d.timerOverWindows = 0;
					}
				}
				d.moveWindowStartMs = now;
				d.movePacketsInWindow = 0;
			}
		}

		if (!hasPos) return false;
		String currentDim = player.level().dimension().toString();
		// Reset tracking on dimension change (e.g. lobby -> main, overworld -> nether)
		// so we NEVER compare coordinates across worlds or rubberband into the void!
		if (d.lastDimension == null || !d.lastDimension.equals(currentDim)) {
			d.lastDimension = currentDim;
			d.hasLastPos = true;
			d.lastX = x; d.lastY = y; d.lastZ = z;
			d.hasSafePos = false;
			d.safeDimension = null;
			d.hoverStreak = 0;
			d.grant(now, GracePolicy.TELEPORT_GRACE_MS, GracePolicy.Scope.PHYSICS, GracePolicy.Scope.GEOMETRY);
			return false;
		}
		if (!d.hasLastPos) {
			d.hasLastPos = true;
			d.lastX = x; d.lastY = y; d.lastZ = z;
			if (onGround) {
				d.safeX = x; d.safeY = y; d.safeZ = z;
				d.safeDimension = currentDim;
				d.hasSafePos = true;
			}
			return false;
		}

		// If the server itself teleported the player (/home, /warp, /tp, respawn, ender pearl),
		// player.getX/Y/Z already jumped away from d.lastX/Y/Z — sync instead of flagging VClip!
		double serverJump = Math.hypot(player.getX() - d.lastX, player.getZ() - d.lastZ);
		double serverJumpY = Math.abs(player.getY() - d.lastY);
		if (serverJump > 8.0 || serverJumpY > 6.0) {
			d.lastX = player.getX();
			d.lastY = player.getY();
			d.lastZ = player.getZ();
			d.hasSafePos = false;
			d.safeDimension = null;
			d.hoverStreak = 0;
			d.grant(now, GracePolicy.TELEPORT_GRACE_MS, GracePolicy.Scope.PHYSICS, GracePolicy.Scope.GEOMETRY);
			return false;
		}

		double dx = x - d.lastX;
		double dy = y - d.lastY;
		double dz = z - d.lastZ;
		double horiz = Math.hypot(dx, dz);

		// Grant brief grace on knockback / damage / riptide so legit physics bursts never flag.
		if (player.hurtTime > 0 || player.isAutoSpinAttack()) {
			d.grantPhysicsGrace(now, GracePolicy.KNOCKBACK_GRACE_MS);
		}

		boolean skipPhysics = lagSpike
				|| d.inPhysicsGrace(now)
				|| player.isFallFlying()
				|| player.isPassenger()
				|| player.isInWater()
				|| player.isInLava()
				|| player.isInPowderSnow
				|| player.onClimbable()
				|| player.getAbilities().mayfly
				|| player.hasEffect(MobEffects.LEVITATION)
				|| player.hasEffect(MobEffects.SLOW_FALLING)
				// Riptide (trident) launches the player in rain and glides them with
				// a small positive delta; the 1.5s damage grace above expires long
				// before the glide ends, so treat the spin itself as exempt.
				|| player.isAutoSpinAttack();

		boolean cancel = false;
		if (!skipPhysics) {
			// 3. VClip / Impossible vertical jump.
			// A real VClip pushes the player UP THROUGH solid blocks. Legit upward
			// bursts (slime/honey/bed bounce, explosion or mob knockback, wind
			// charge) always happen in open air, so only flag when the swept path
			// is actually blocked — or when the delta is so large that no survival
			// mechanic could produce it (elytra / levitation are already skipped).
			// Ladders, vines and scaffolding are all in minecraft:climbable, so
			// `skipPhysics` (onClimbable) already bypasses this; keep the guard here
			// too so climbing can never be mistaken for a vertical clip.
			// The block sweep only runs once the delta is already suspicious.
			if (dy > 2.0 + vclipAllowance(ping)
					&& !player.hasEffect(MobEffects.JUMP_BOOST)
					&& !player.onClimbable()) {
				boolean clipPath = clipsThroughBlocks(player, d.lastX, d.lastY, d.lastZ, x, y, z);
				if (isVclip(dy, ping, clipPath, false)) {
					cancel = flag(player, "VClip", 6,
							String.format("dy=%.2f%s", dy, clipPath ? " clip" : ""), true);
				}
			}

			// 4. Speed check: a RATE (blocks per second over a full one-second
			// window), not one packet's distance. Late packets batch several ticks
			// into one delta, which doubles a per-packet reading and used to kick
			// honest players (h=1.56 at ping=53ms). A whole second of distance
			// divided by the whole second of time is immune to that batching, so
			// only a genuinely fast player (~31 b/s) keeps exceeding the cap.
			var speedEff = player.getEffect(MobEffects.SPEED);
			int speedAmplifier = speedEff == null ? -1 : speedEff.getAmplifier();
			Block under = player.level().getBlockState(player.blockPosition().below()).getBlock();
			boolean slickFloor = under == Blocks.ICE || under == Blocks.PACKED_ICE
					|| under == Blocks.BLUE_ICE || under == Blocks.SOUL_SAND
					|| under == Blocks.SOUL_SOIL;
			double maxRate = SpeedPolicy.maxBlocksPerSecond(ping, speedAmplifier, slickFloor,
					!onGround || d.airTicks > 0);
			if (d.speedWindowStartMs == 0L) {
				d.speedWindowStartMs = now;
				d.speedWindowDistance = 0.0;
			}
			d.speedWindowDistance += horiz;
			long windowMs = now - d.speedWindowStartMs;
			if (windowMs >= SpeedPolicy.WINDOW_MS) {
				double rate = SpeedPolicy.rate(d.speedWindowDistance, windowMs);
				if (SpeedPolicy.overLimit(rate, maxRate)) {
					d.speedOverWindows++;
					// Three consecutive over-limit windows. One second of a phone
					// stall, one knockback slide or one ice patch cannot reach three;
					// a speed hack is over every second by definition.
					if (d.speedOverWindows >= SpeedPolicy.OVER_WINDOWS_TO_FLAG) {
						d.speedOverWindows = 0;
						cancel = flag(player, "Speed", 4,
								String.format("%.1f b/s > %.1f", rate, maxRate), true) || cancel;
					}
				} else {
					d.speedOverWindows = 0;
				}
				d.speedWindowStartMs = now;
				d.speedWindowDistance = 0.0;
			}

			// 5. Fly / Hover check (requires sustained non-falling hover in mid-air)
			if (!onGround && !isNearGround(player)) {
				if (!d.hasAirStartY) {
					d.airStartY = y;
					d.hasAirStartY = true;
				}
				d.airTicks++;
				boolean support = hasNonBlockSupport(player);
				if (!support && d.airTicks > 22 + flyAirAllowance(ping) && dy >= -0.01) {
					d.hoverStreak++;
					if (d.hoverStreak >= 5 && AirSupportPolicy.isFlying(true, false,
							d.hasAirStartY, d.airStartY, y, d.airTicks)) {
						cancel = flag(player, "Fly", 7,
								String.format("air=%d dy=%.2f rise=%.2f",
										d.airTicks, dy, y - d.airStartY), true) || cancel;
						d.hoverStreak = 0;
					}
				} else {
					d.hoverStreak = 0;
				}
			} else {
				d.airTicks = 0;
				d.hoverStreak = 0;
				d.hasAirStartY = false;
				if (onGround && isNearGround(player)) {
					d.safeX = x; d.safeY = y; d.safeZ = z;
					d.safeDimension = currentDim;
					d.hasSafePos = true;
				}
			}
		} else {
			d.airTicks = 0;
			d.hoverStreak = 0;
			// No physics this tick (grace, lag spike, riding, swimming): drop the
			// partial speed window so a later tick cannot average real distance
			// over time the player spent in grace.
			d.speedWindowStartMs = 0L;
			d.speedWindowDistance = 0.0;
		}

		if (cancel && d.hasSafePos && currentDim.equals(d.safeDimension)
				&& d.safeY >= player.level().getMinY() && isEnforce()) {
			double sx = d.safeX, sy = d.safeY, sz = d.safeZ;
			player.teleportTo(sx, sy, sz);
			// Re-base the movement tracker on the position we just forced the
			// player to. Without this the next packet is still compared with the
			// pre-rubberband position, so the same delta is measured again and
			// the check re-flags itself forever (one honest desync could snowball
			// into a Speed kick). Streaks are cleared for the same reason.
			d.lastX = sx;
			d.lastY = sy;
			d.lastZ = sz;
			d.airTicks = 0;
			d.hoverStreak = 0;
			d.grantPhysicsGrace(now, 1_000L);
			return true;
		}

		d.lastX = x; d.lastY = y; d.lastZ = z;
		return false;
	}

	/**
	 * True when something other than a block collision holds the player up:
	 * water/lava/bubble column under the feet, powder snow, or an entity (boat,
	 * magma cube, ...) they stand on. {@link #isNearGround} only asks for block
	 * collisions, which miss all of these and used to make a swimmer look like a
	 * flyer.
	 */
	private static boolean hasNonBlockSupport(ServerPlayer player) {
		if (player.isInWater() || player.isInLava() || player.isInPowderSnow
				|| player.isUnderWater()) {
			return true;
		}
		double feetY = player.getY();
		var level = player.level();
		// Sample the four feet corners: a player treading a single water column
		// may straddle dry ground on the other three.
		double[][] offsets = {{-1.0, -1.0}, {1.0, -1.0}, {-1.0, 1.0}, {1.0, 1.0}};
		double[] surfaces = new double[offsets.length];
		for (int i = 0; i < offsets.length; i++) {
			var pos = BlockPos.containing(
					player.getX() + AirSupportPolicy.FEET_RADIUS * offsets[i][0],
					feetY + 0.01,
					player.getZ() + AirSupportPolicy.FEET_RADIUS * offsets[i][1]);
			var fluid = level.getFluidState(pos);
			surfaces[i] = fluid.isEmpty()
					? Double.NEGATIVE_INFINITY
					: pos.getY() + fluid.getHeight(level, pos);
		}
		if (AirSupportPolicy.fluidUnderFeet(feetY, surfaces)) return true;
		AABB supportBox = player.getBoundingBox().inflate(0.3, 0.0, 0.3).move(0, -0.5, 0);
		return !level.getEntityCollisions(player, supportBox).isEmpty();
	}

	/** Feet-level block probe for solid ground / floors. */
	private static boolean isNearGround(ServerPlayer player) {
		AABB box = player.getBoundingBox().inflate(0.3, 0.0, 0.3).move(0, -0.5, 0);
		return !player.level().noCollision(player, box);
	}

	/**
	 * Pure decision for the VClip check (unit-tested). A jump is only a VClip
	 * when it rises further than survival movement allows AND either the swept
	 * path goes through a solid block ({@code blockedPath}) or the delta is so
	 * large that no survival mechanic could produce it.
	 */
	public static boolean isVclip(double dy, int pingMs, boolean blockedPath, boolean hasJumpBoost) {
		if (hasJumpBoost) return false;
		double allowance = vclipAllowance(pingMs);
		if (dy <= 2.0 + allowance) return false;
		return blockedPath || dy > 6.0 + allowance * 2.0;
	}

	/**
	 * True when the straight path from the previous position to the new one
	 * passes through a block that has collision. A genuine VClip moves the player
	 * up through a floor/wall; a legit upward boost (slime/bed bounce, knockback,
	 * wind charge) happens in open air and never trips this. Feet and head are
	 * both sampled because the player is ~1.8 blocks tall.
	 */
	private static boolean clipsThroughBlocks(ServerPlayer player, double x0, double y0, double z0,
			double x1, double y1, double z1) {
		var level = player.level();
		double reach = Math.max(Math.abs(x1 - x0), Math.max(Math.abs(y1 - y0), Math.abs(z1 - z0)));
		int steps = (int) Math.min(32, Math.max(2, Math.ceil(reach * 3.0)));
		for (int i = 1; i <= steps; i++) {
			double t = (double) i / steps;
			double sx = x0 + (x1 - x0) * t;
			double sy = y0 + (y1 - y0) * t;
			double sz = z0 + (z1 - z0) * t;
			BlockPos feet = BlockPos.containing(new Vec3(sx, sy + 0.1, sz));
			if (!level.getBlockState(feet).getCollisionShape(level, feet).isEmpty()) return true;
			BlockPos head = BlockPos.containing(new Vec3(sx, sy + 1.5, sz));
			if (!level.getBlockState(head).getCollisionShape(level, head).isEmpty()) return true;
		}
		return false;
	}

	// ---- Combat Checks ------------------------------------------------------

	/** @return true if the attack should be cancelled. */
	public boolean onAttackEntity(ServerPlayer player, Entity target) {
		if (isExempt(player) || target == null) return false;
		long now = System.currentTimeMillis();
		PlayerACData d = data(player.getUUID());
		int ping = pingOf(player);
		// A lag spike inflates geometric measurements; grant a short grace
		// (mirrors onMovePacket) so a stale position never snowballs into a kick.
		if (ping >= HIGH_PING_MS) d.grantPingGrace(now, GracePolicy.PING_GRACE_MS);
		boolean geometryTrusted = !d.inGeometryGrace(now);

		// 1. Reach check (eye to closest point on target AABB; survival = 3.0, allow 3.85 for lag)
		Vec3 eye = player.getEyePosition();
		double dist = distanceToBox(eye, target.getBoundingBox().inflate(0.35));
		if (isDesync(dist)) {
			// Far past any real reach used to be dropped as "desync", which a
			// freecam simply aimed past to become invisible. A repeated distance
			// is a detached camera, so it is recorded (never cancelled: a single
			// stale packet must still pass).
			recordFarInteraction(player, d, dist, "attack", now);
			geometryTrusted = false;
		} else if (geometryTrusted && beyondAttackReach(dist, ping)) {
			d.farInteractCount = 0;
			// At most one Reach flag per 2s window so a single burst cannot
			// stack VL three times in one second and trigger a kick.
			if (now - d.attackWindowStartMs >= 2_000L) {
				d.attackWindowStartMs = now;
				d.attackFlaggedThisWindow = false;
			}
			if (!d.attackFlaggedThisWindow) {
				d.attackFlaggedThisWindow = true;
				if (flag(player, "Reach", 7, String.format("dist=%.2f", dist), true)) return true;
			}
		}
		// Camera-distance rule: an attack from past the body's reach means the
		// camera was flown forward and the click came from there.
		if (cameraDetached(player, d, dist, attackReachLimit(ping), now)) return true;

		// 2. WallHit check (raycast eye -> bottom/center/top of target; only flag if ALL 3 rays hit full solid opaque cubes)
		if (geometryTrusted) {
			AABB tb = target.getBoundingBox();
			Vec3[] targets = new Vec3[] {
					tb.getCenter(),
					new Vec3(tb.getCenter().x, tb.minY + 0.2, tb.getCenter().z),
					new Vec3(tb.getCenter().x, tb.maxY - 0.2, tb.getCenter().z)
			};
			BlockState blocking = null;
			boolean allBlocked = true;
			for (Vec3 pt : targets) {
				var hit = player.level().clip(new ClipContext(
						eye, pt, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
				if (hit.getType() != HitResult.Type.BLOCK || hit.getLocation().distanceTo(eye) + 0.35 >= eye.distanceTo(pt)) {
					allBlocked = false;
					break;
				}
				BlockState bs = player.level().getBlockState(hit.getBlockPos());
				if (!bs.isSolidRender() || !Block.isShapeFullBlock(bs.getOcclusionShape())) {
					allBlocked = false;
					break;
				}
				blocking = bs;
			}
			if (allBlocked && blocking != null) {
				if (flag(player, "WallHit", 8, "hit through " + blocking.getBlock().getName().getString(), true)) {
					return true;
				}
			}
		}

		// 3. MultiAura check: three or more different entities attacked in the
		//    exact same tick. Two is far too easy to reach honestly — on a
		//    laggy link two attack packets often land in one server tick, and a
		//    quick combo on a mob group does the same — so require a third
		//    distinct target before calling it an aura. (This used to flag at
		//    two, which false-positived on a ~69ms ping.)
		long tick = player.level().getGameTime();
		if (tick != d.lastAttackTick) {
			d.lastAttackTick = tick;
			d.lastTargetEntityId = -1;
			d.attackTargetsThisTick = 0;
		}
		if (d.lastTargetEntityId != target.getId()) {
			d.lastTargetEntityId = target.getId();
			d.attackTargetsThisTick++;
			if (d.attackTargetsThisTick >= 3) {
				if (flag(player, "MultiAura", 8,
						"multi-target in 1 tick (" + d.attackTargetsThisTick + " targets)", true)) return true;
			}
		}

		// 4. AutoClicker check (> 22 CPS in 1s window). Skipped during a lag
		// grace because a stalled link delivers a burst of clicks at once.
		if (geometryTrusted) {
			if (d.clickWindowStartMs == 0 || now - d.clickWindowStartMs >= 1_000L) {
				d.clickWindowStartMs = now;
				d.clicksInWindow = 1;
			} else {
				d.clicksInWindow++;
				if (d.clicksInWindow > 22) {
					if (flag(player, "AutoClicker", 5, d.clicksInWindow + " CPS", true)) return true;
				}
			}
		}

		// 5. Aim hints (monitor only): a rotation quantum shared by every
		//    look packet, or a view that jumped and still landed a hit.
		aimCheck(player, d, now);
		return false;
	}

	// ---- World / Mining Checks ----------------------------------------------

	/** @return true if the block break action should be cancelled. */
	public boolean onBlockBreakAction(ServerPlayer player, ServerLevel level, BlockPos pos,
			ServerboundPlayerActionPacket.Action action) {
		if (isExempt(player) || pos == null) return false;
		PlayerACData d = data(player.getUUID());
		long now = System.currentTimeMillis();

		int ping = pingOf(player);
		// A lag spike inflates measured distances; grant a short grace
		// (mirrors onMovePacket) so stale geometry is not punished.
		if (ping >= HIGH_PING_MS) d.grantPingGrace(now, GracePolicy.PING_GRACE_MS);
		boolean checksAllowed = !d.inGeometryGrace(now);

		// Reach check on block interaction (> 5.6 blocks, plus a ping allowance)
		double dist = player.getEyePosition().distanceTo(Vec3.atCenterOf(pos));
		if (isDesync(dist)) {
			// Far past any real reach is not always stale: a freecam parked away
			// from its body keeps interacting from a fixed distance. Record it
			// for ops and never cancel (a genuine stale packet looks the same).
			recordFarInteraction(player, d, dist, "break", now);
			return false;
		}
		d.farInteractCount = 0;
		// The camera-distance rule runs first: an interaction from past the body's
		// reach is the freecam signature, and it must not be reported twice as the
		// plain ReachBreak below (both would fire on the same packet).
		if (cameraDetached(player, d, dist, breakReachLimit(ping), now)) return true;
		if (checksAllowed && beyondBreakReach(dist, ping)) {
			// One flag per 2s window: a burst of stale packets must not push
			// VL from 4 to 22 (and past the kick threshold) in one second.
			if (now - d.breakWindowStartMs >= 2_000L) {
				d.breakWindowStartMs = now;
				d.breakFlaggedThisWindow = false;
			}
			if (!d.breakFlaggedThisWindow) {
				d.breakFlaggedThisWindow = true;
				return flag(player, "ReachBreak", 6, String.format("dist=%.2f", dist), true);
			}
		}

		if (action == ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK) {
			d.breakStartMs = now;
			d.breakStartPos = pos.immutable();
		} else if (action == ServerboundPlayerActionPacket.Action.STOP_DESTROY_BLOCK) {
			boolean samePos = d.breakStartPos != null && d.breakStartPos.equals(pos);
			d.breakStartPos = null;
			// No `onGround` gate: jumping while mining used to disable the check
			// completely, which is one key press. Mining in the air is allowed
			// but measured with a wider tolerance, because the start/stop
			// timestamps straddle a fall.
			if (checksAllowed && samePos) {
				BlockState state = level.getBlockState(pos);
				float progressPerTick = state.getDestroyProgress(player, level, pos);
				if (progressPerTick > 0f && progressPerTick < 0.35f) {
					long expectedMs = (long) ((1.0f / progressPerTick) * 50.0f);
					long actualMs = now - d.breakStartMs;
					boolean airborne = !player.onGround() && !isNearGround(player);
					double tolerance = airborne ? config.antiCheatFastBreakAirborneTolerance : 0.45;
					// Ignore <50ms (same-tick lag burst) and allow generous tolerance for ping jitter
					if (expectedMs > 600 && actualMs >= 50 && actualMs < (long) (expectedMs * tolerance)) {
						return flag(player, "FastBreak", 7,
								String.format("%dms < %dms%s", actualMs, expectedMs,
										airborne ? " air" : ""), true);
					}
				}
			}
		}
		return false;
	}

	/**
	 * Placement reach: a block placed (or a chest/door used) beyond normal
	 * reach. A freecam flies the camera to the target and leaves the body far
	 * behind, so this catches the same distance ReachBreak does — right-click
	 * was simply never checked before.
	 */
	public boolean onBlockUseAction(ServerPlayer player, BlockPos pos) {
		if (isExempt(player) || pos == null) return false;
		PlayerACData d = data(player.getUUID());
		long now = System.currentTimeMillis();
		int ping = pingOf(player);
		if (ping >= HIGH_PING_MS) d.grantPingGrace(now, GracePolicy.PING_GRACE_MS);
		if (d.inGeometryGrace(now)) return false;
		double dist = player.getEyePosition().distanceTo(Vec3.atCenterOf(pos));
		if (isDesync(dist)) {
			recordFarInteraction(player, d, dist, "use", now);
			return false;
		}
		d.farInteractCount = 0;
		if (cameraDetached(player, d, dist, breakReachLimit(ping), now)) return true;
		if (!beyondBreakReach(dist, ping)) return false;
		// One flag per 2s window (mirrors ReachBreak): a burst of stale packets
		// must never push VL past the kick threshold in a single second.
		if (now - d.useWindowStartMs >= 2_000L) {
			d.useWindowStartMs = now;
			d.useFlaggedThisWindow = false;
		}
		if (d.useFlaggedThisWindow) return false;
		d.useFlaggedThisWindow = true;
		return flag(player, "ReachUse", 6, String.format("dist=%.2f", dist), true);
	}

	public void onBlockBroken(ServerPlayer player, ServerLevel level, BlockPos pos, BlockState state) {
		if (isExempt(player) || state == null) return;
		PlayerACData d = data(player.getUUID());
		long tick = level.getGameTime();
		float progress = state.getDestroyProgress(player, level, pos);

		// Nuker check: breaking >= 3 non-instamine blocks in a single tick.
		// Alert only. It used to add VL (weight 8), so two of these in one life
		// reached the kick threshold — on a check whose own comment says it must
		// never kick, because a chunk load or a burst of stale packets produces
		// the same picture.
		if (progress < 1.0f) {
			if (d.lastBreakTick == tick) {
				d.breaksThisTick++;
				if (d.breaksThisTick >= 3 && d.breaksThisTick < 6) {
					alert(player, "Nuker", d.breaksThisTick + " breaks/tick");
				}
			} else {
				d.lastBreakTick = tick;
				d.breaksThisTick = 1;
			}
		}

		// MiningAnalytics (X-Ray behaviour hint — alert only, never auto-kick).
		// The old ratio divided by rare + stone, so every extra ore raised both
		// halves and the fraction climbed on its own (14/100 = 0.14 became
		// 20/106 = 0.189). It also kept a fixed window and re-alerted every
		// minute while the counter stood still. See XRayRatioPolicy.
		long now = System.currentTimeMillis();
		if (d.miningWindowStartMs == 0 || now - d.miningWindowStartMs > XRayRatioPolicy.WINDOW_MS) {
			d.miningWindowStartMs = now;
			d.rareOresMined = 0;
			d.stoneMined = 0;
		}
		Block b = state.getBlock();
		if (rareOres().contains(b)) {
			// Only count buried/tunnel-mined ores (>= 4 solid neighbors); ignore exposed cave ores
			int solidNeighbors = 0;
			if (level.getBlockState(pos.above()).isSolidRender()) solidNeighbors++;
			if (level.getBlockState(pos.below()).isSolidRender()) solidNeighbors++;
			if (level.getBlockState(pos.north()).isSolidRender()) solidNeighbors++;
			if (level.getBlockState(pos.south()).isSolidRender()) solidNeighbors++;
			if (level.getBlockState(pos.east()).isSolidRender()) solidNeighbors++;
			if (level.getBlockState(pos.west()).isSolidRender()) solidNeighbors++;
			if (solidNeighbors >= 4) d.rareOresMined++;
		} else if (baseStones().contains(b)) {
			d.stoneMined++;
		}

		if (XRayRatioPolicy.suspicious(d.rareOresMined, d.stoneMined)
				&& XRayRatioPolicy.mayAlert(now, d.lastMiningAlertMs)) {
			d.lastMiningAlertMs = now;
			double ratio = XRayRatioPolicy.ratio(d.rareOresMined, d.stoneMined);
			alert(player, "XRayRatio", String.format("rare=%d stone=%d (%.1f%%)",
					d.rareOresMined, d.stoneMined, ratio * 100));
			// Slide the window instead of letting the same counts re-alert.
			d.miningWindowStartMs = now;
			d.rareOresMined = 0;
			d.stoneMined = 0;
		}
	}

	// ---- Freecam detection ---------------------------------------------------
	// The camera and the body are one entity on the wire, so a detached camera
	// is only visible as an impossible body: it hangs unsupported in the air,
	// never moves, yet the client keeps answering with fresh look packets.
	// View-only freecam with the body standing on the ground cannot be told
	// apart from a player looking around; that case is only logged.

	/** A look packet counts as "the client is alive" for this long (ms). */
	public static final long ROTATION_ALIVE_MS = 3_000L;
	/** Movement below this many blocks counts as standing still. */
	static final double FROZEN_MOVE_SQR = 0.05 * 0.05;
	/** Minimum gap between two FreecamHover flags (ms). */
	private static final long FREECAM_FLAG_COOLDOWN_MS = 10_000L;
	/** Minimum gap between two FrozenLook flags (ms): this one is low weight. */
	private static final long FROZEN_LOOK_COOLDOWN_MS = 120_000L;

	/**
	 * Pure freecam-hover decision (unit-tested): a body that has hung
	 * motionless and unsupported in the air for {@code hoverSeconds} while its
	 * client still answers with rotation is a detached camera. A real player
	 * cannot stay there, and a dead or stalled connection stops rotating too,
	 * so neither case flags.
	 */
	public static boolean isFreecamHover(boolean supported, boolean blocked, boolean inGrace,
			long frozenSeconds, long rotationAgeMs, int hoverSeconds) {
		if (supported || blocked || inGrace) return false;
		if (frozenSeconds < hoverSeconds) return false;
		return rotationAgeMs <= ROTATION_ALIVE_MS;
	}

	/**
	 * Pure idle-look decision (unit-tested): motionless for the whole idle
	 * window while the view keeps turning. Never adds VL — log only, because
	 * an honest player chatting while looking around looks the same.
	 */
	public static boolean isFreecamIdleLook(long frozenSeconds, long rotationAgeMs, int idleLogSeconds) {
		return idleLogSeconds > 0 && frozenSeconds >= idleLogSeconds
				&& rotationAgeMs <= ROTATION_ALIVE_MS;
	}
	/**
	 * Pure support lookup (unit-tested): does any solid block sit in the
	 * single block layer directly under the feet? The layer is
	 * {@code floor(y - 0.001)}, so a body resting exactly on a block top
	 * (feet at the top face) checks that block, while a body floating even
	 * half a block higher lands on the empty layer at foot level and finds
	 * nothing. The 1 mm margin absorbs float error in exact top-face poses.
	 */
	public static boolean anySupport(double x, double y, double z, java.util.function.Predicate<BlockPos> solid) {
		// A wider footprint than the body. A player standing on the very edge of
		// a block, a stair or a fence post has their centre over the next block
		// over, so a footprint equal to the body reads "onGround with no support"
		// on every step along a ledge.
		int yb = (int) Math.floor(y - 0.001);
		int x0 = (int) Math.floor(x - SUPPORT_RADIUS);
		int x1 = (int) Math.floor(x + SUPPORT_RADIUS);
		int z0 = (int) Math.floor(z - SUPPORT_RADIUS);
		int z1 = (int) Math.floor(z + SUPPORT_RADIUS);
		for (int xx = x0; xx <= x1; xx++) {
			for (int zz = z0; zz <= z1; zz++) {
				if (solid.test(new BlockPos(xx, yb, zz))) return true;
			}
		}
		return false;
	}

	/** Footprint radius used by {@link #anySupport}: covers a body on a ledge. */
	static final double SUPPORT_RADIUS = 0.35;
	/** How deep the body centre must sit inside a collision box (standing). */
	static final double STAND_CENTER_DEPTH = 0.08;
	/** Sneaking: the shorter box hugs ledges it ducks under, so demand more. */
	static final double CROUCH_CENTER_DEPTH = 0.18;

	private void freecamTick(ServerPlayer p, long now) {
		if (!config.antiCheatFreecamEnabled || isExempt(p)) return;
		PlayerACData d = data(p.getUUID());

		// Track the server-side body position (it only moves when the client
		// sends a position packet, so a freecam that suppresses them freezes it).
		double x = p.getX(), y = p.getY(), z = p.getZ();
		String dim = p.level().dimension().toString();
		if (d.frozenDimension == null || !d.frozenDimension.equals(dim)) {
			d.frozenDimension = dim;
			d.frozenX = x; d.frozenY = y; d.frozenZ = z;
			d.frozenSinceMs = 0;
			d.hoverSinceMs = 0;
			d.ticksInsideBlock = 0;
			d.ticksFalseGround = 0;
			return;
		}
		// The hover bubble: leaving it restarts the clock, drifting inside it
		// does not. A freecam nudges the body a centimetre per tick to defeat a
		// "did not move at all" test; that stays inside the bubble.
		if (d.hoverSinceMs == 0) {
			d.hoverX = x; d.hoverY = y; d.hoverZ = z;
			d.hoverSinceMs = now;
		}
		double hx = x - d.hoverX, hy = y - d.hoverY, hz = z - d.hoverZ;
		double drift = hx * hx + hy * hy + hz * hz;
		if (drift > FreecamPolicy.HOVER_RADIUS * FreecamPolicy.HOVER_RADIUS) {
			d.hoverX = x; d.hoverY = y; d.hoverZ = z;
			d.hoverSinceMs = now;
			drift = 0.0;
		}
		double dx = x - d.frozenX, dy = y - d.frozenY, dz = z - d.frozenZ;
		if (dx * dx + dy * dy + dz * dz > FROZEN_MOVE_SQR) {
			d.frozenX = x; d.frozenY = y; d.frozenZ = z;
			d.frozenSinceMs = 0;
		}
		if (d.frozenSinceMs == 0) d.frozenSinceMs = now;
		long frozenSeconds = (now - d.frozenSinceMs) / 1000L;
		int hoverSeconds = config.antiCheatFreecamHoverSeconds;
		int idleLogSeconds = config.antiCheatFreecamIdleLogSeconds;
		long rotationAge = d.lastMoveMs == 0 ? Long.MAX_VALUE : now - d.lastMoveMs;
		// Legitimate reasons a body may hang motionless: riding, swimming,
		// sleeping or gliding all keep the camera attached anyway.
		boolean blocked = p.isPassenger() || p.isInWater() || p.isInLava()
				|| p.isSleeping() || p.isFallFlying() || p.isDeadOrDying()
				|| p.isInPowderSnow || p.onClimbable() || p.getAbilities().mayfly
				// A body that is not standing (sitting on a seat/cushion, or
				// crawling) is 1.4 blocks tall at most and often rides an
				// entity the server models with a different offset; its shape
				// against the surrounding blocks is not the standing shape the
				// collision test below was written for.
				|| !p.getPose().equals(net.minecraft.world.entity.Pose.STANDING);
		// The body must be somewhere the server actually simulates. The server
		// skips chunk simulation outside the loaded region, so a vanilla client
		// can never park there: the real player falls, and the position snaps
		// back when the chunk's neighbours load. A freecam that flies past the
		// load distance leaves the body exactly here — the case that used to
		// make this whole check return early and detect nothing.
		boolean chunkLoaded = p.level().hasChunkAt(p.blockPosition());
		if (!chunkLoaded) {
			d.ticksUnloaded++;
			// A single tick outside is a chunk border / teleport edge; only a
			// body that stays outside the world the server knows is impossible.
			if (FreecamPolicy.isUnloadedPos(false, d.ticksUnloaded)
					&& !blocked
					&& FreecamPolicy.clientAlive(rotationAge)
					&& now - d.freecamLastFlagMs >= FREECAM_FLAG_COOLDOWN_MS) {
				d.freecamLastFlagMs = now;
				flag(p, "FreecamUnloaded", config.antiCheatFreecamUnloadedVl,
						String.format("body in unloaded chunk for %d ticks", d.ticksUnloaded), false);
			}
			// Nothing below can be measured without the chunk: support and
			// collision lookups would both return "empty" and invent a flag.
			return;
		}
		d.ticksUnloaded = 0;

		var supportContext = net.minecraft.world.phys.shapes.CollisionContext.of(p);
		boolean supported = anySupport(x, y, z, pos -> {
			var level = p.level();
			var state = level.getBlockState(pos);
			if (state.isAir()) return false;
			// Context-sensitive shapes (scaffolding, trapdoors) answer for the
			// entity asking: without the context they report collision for a body
			// that is really resting on top, which read as "no support".
			return !state.getCollisionShape(level, pos, supportContext).isEmpty();
		});

			// ---- 1. The body is inside a full collision block -------------------
		// Vanilla pushes a body out on the tick it enters one, so a body that
		// stays is not where its camera is (or is being pushed in by a hack).
		if (!blocked && !d.inPhysicsGrace(now) && insideCollisionBlock(p)) {
			d.ticksInsideBlock++;
			if (FreecamPolicy.isInsideBlock(d.ticksInsideBlock)
					&& now - d.freecamLastFlagMs >= FREECAM_FLAG_COOLDOWN_MS) {
				d.freecamLastFlagMs = now;
				flag(p, "FreecamInside", config.antiCheatFreecamInsideVl,
						String.format("inside for %d ticks", d.ticksInsideBlock), false);
			}
		} else {
			d.ticksInsideBlock = 0;
		}

		// ---- 2. The client claims the ground but there is none --------------
		// NoFall and a hovering freecam both report `onGround` on nothing.
		if (!blocked && !d.inPhysicsGrace(now)) {
			if (p.onGround() && !supported) {
				d.ticksFalseGround++;
				if (FreecamPolicy.isFalseGround(d.ticksFalseGround, supported)
						&& now - d.freecamLastFlagMs >= FREECAM_FLAG_COOLDOWN_MS) {
					d.freecamLastFlagMs = now;
					flag(p, "FreecamFalseGround", config.antiCheatFreecamFalseGroundVl,
							"onGround with no support for " + d.ticksFalseGround + " ticks", false);
				}
			} else {
				d.ticksFalseGround = 0;
			}
		} else {
			d.ticksFalseGround = 0;
		}

		// ---- 3. Hovering inside the bubble with the camera still alive ------
		// Cheap path: nothing can fire before the shorter of the two windows.
		if (!isFreecamIdleLook(frozenSeconds, rotationAge, idleLogSeconds)
				&& frozenSeconds < hoverSeconds) {
			return;
		}

		// Idle-look monitor (log only): motionless while the view keeps turning.
		if (isFreecamIdleLook(frozenSeconds, rotationAge, idleLogSeconds)
				&& now - d.freecamLastIdleLogMs >= idleLogSeconds * 1000L) {
			d.freecamLastIdleLogMs = now;
			ClaimMap.LOGGER.info("[anticheat] {} idle-look {}s (packets without movement, VL untouched)",
					p.getScoreboardName(), frozenSeconds);
		}

		// ---- 4. Frozen body, live client (freecam that hides its movement) --
		// A body that has not moved for minutes while look packets still arrive
		// is the state a movement-suppressing freecam leaves behind. Weighted
		// low and kept off the hover check's own cooldown, because an AFK player
		// next to a farm produces the same body state.
		if (FreecamPolicy.isFrozenWithLivePackets(supported, blocked, d.inPhysicsGrace(now),
				frozenSeconds, rotationAge, config.antiCheatFreecamFrozenLookSeconds)
				&& now - d.freecamLastIdleLogMs >= FROZEN_LOOK_COOLDOWN_MS) {
			d.freecamLastIdleLogMs = now;
			flag(p, "FreecamFrozenLook", config.antiCheatFreecamFrozenLookVl,
					String.format("frozen=%ds rot=%dms", frozenSeconds, rotationAge), false);
		}

		if (now - d.freecamLastFlagMs < FREECAM_FLAG_COOLDOWN_MS) return;
		long hoverSecondsHeld = d.hoverSinceMs == 0 ? 0 : (now - d.hoverSinceMs) / 1000L;
		if (!FreecamPolicy.isHovering(supported, blocked, d.inPhysicsGrace(now),
				drift, hoverSecondsHeld, rotationAge, hoverSeconds)) {
			return;
		}
		d.freecamLastFlagMs = now;
		flag(p, "FreecamHover", 7,
				String.format("frozen=%ds drift=%.2f rot=%dms", hoverSecondsHeld, Math.sqrt(drift), rotationAge), false);
	}

	/**
	 * True when the body's own box overlaps the <em>solid interior</em> of a
	 * block, using the collision shape the server would report for <em>this
	 * player</em>.
	 *
	 * <p>Two things used to make this fire on innocent players — the log is full
	 * of "FreecamInside ... inside for 4 ticks ping=20ms" for four different
	 * people:
	 * <ul>
	 *   <li>{@code getCollisionShape(level, pos)} was called without a
	 *   {@link CollisionContext}, so shapes that depend on where the entity is
	 *   (scaffolding!) returned the wrong one. Scaffolding's default branch
	 *   returns a 2/16-wide centre column; a player standing on it, climbing it
	 *   or hugging it overlapped that sliver, and the 0.08 deflate was smaller
	 *   than the sliver's own width. Asking for the shape "as this entity sees
	 *   it" makes scaffolding return nothing for a body on top of it.</li>
	 *   <li>An intersection test is satisfied by a single corner touching a
	 *   fence post, stair, slab, chest lid or gate. Only a body whose
	 *   <em>centre</em> sits inside solid geometry is a state vanilla physics
	 *   never leaves alone.</li>
	 * </ul>
	 *
	 * <p>A crouching player is skipped as well: sneaking under a ledge pushes
	 * the eye box into blocks legitimately on a laggy link.
	 */
	private static boolean insideCollisionBlock(ServerPlayer p) {
		// Only a standing body is measured. Every other pose legitimately puts
		// the centre inside a collision box: a crouching box is 1.4 blocks tall
		// and sits under ledges and shop counters, a sitting player rides a seat
		// entity with its own offset, and crawling/swimming bodies are inside
		// their own hitbox by design. Measuring those shapes produced repeated
		// `inside for 12 ticks` flags on players who had only sat down — the
		// state this rule exists to catch is a standing body inside a block,
		// which vanilla physics never leaves alone.
		if (!p.getPose().equals(net.minecraft.world.entity.Pose.STANDING)) return false;
		double depth = STAND_CENTER_DEPTH;
		var level = p.level();
		var context = net.minecraft.world.phys.shapes.CollisionContext.of(p);
		AABB box = p.getBoundingBox();
		double cx = box.getCenter().x;
		double cy = box.minY + box.getYsize() * 0.5;
		double cz = box.getCenter().z;
		int x0 = Mth.floor(box.minX), x1 = Mth.floor(box.maxX - 1.0E-4);
		int y0 = Mth.floor(box.minY), y1 = Mth.floor(box.maxY - 1.0E-4);
		int z0 = Mth.floor(box.minZ), z1 = Mth.floor(box.maxZ - 1.0E-4);
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int xx = x0; xx <= x1; xx++) {
			for (int yy = y0; yy <= y1; yy++) {
				for (int zz = z0; zz <= z1; zz++) {
					pos.set(xx, yy, zz);
					var state = level.getBlockState(pos);
					if (state.isAir()) continue;
					// Ask how <em>this</em> entity collides: scaffolding, trapdoors
					// and similar context-sensitive shapes must answer for a body
					// standing on them, not for an abstract one.
					var shape = state.getEntityInsideCollisionShape(level, pos, p);
					if (shape.isEmpty()) shape = state.getCollisionShape(level, pos, context);
					if (shape.isEmpty()) continue;
					for (AABB part : shape.toAabbs()) {
						AABB moved = part.move(xx, yy, zz);
						if (!moved.contains(cx, cy, cz)) continue;
						// Touching an edge is not being inside: only a centre that
						// stays inside the shrunk box is a state vanilla physics
						// never leaves a body in.
						if (moved.deflate(depth).contains(cx, cy, cz)) return true;
					}
				}
			}
		}
		return false;
	}

	/**
	 * Record an observation that must never punish anyone: no VL, no cancel, no
	 * kick. Used by the behaviour hints that need an operator to decide (X-Ray
	 * ratio, far interaction, vehicle speed, aim, auto-totem).
	 */
	private void alert(ServerPlayer player, String check, String detail) {
		long now = System.currentTimeMillis();
		PlayerACData d = data(player.getUUID());
		String full = detail + " ping=" + pingOf(player) + "ms";
		store.append(new ViolationStore.Record(now, player.getUUID().toString(),
				player.getScoreboardName(), check, d.vl, "monitor", full));
		var ev = ClaimMap.events();
		if (ev != null) {
			ev.log("anticheat", "SUSPECT", player.getScoreboardName(), player.getUUID().toString(),
					player.level().dimension().toString(), player.getBlockX(), player.getBlockY(),
					player.getBlockZ(), check + " " + full);
		}
		ClaimMap.LOGGER.warn("[anticheat] {} suspect {} (monitor only): {}",
				player.getScoreboardName(), check, full);
		DiscordBridge dc = this.discord;
		if (dc != null) {
			dc.sendAnticheat("👁 **[" + check + "?]** `" + player.getScoreboardName()
					+ "` " + full + " — เฝ้าดูเท่านั้น ไม่ได้ลงโทษ");
		}
	}

	// ---- Vehicle movement (ServerboundMoveVehiclePacket) --------------------

	/**
	 * A move packet from a mount the player controls. While riding, the client
	 * owns the vehicle's position and no other check sees it, so this is the
	 * only place a boat, minecart or horse can be measured.
	 *
	 * @return true when the packet was refused (the server sent the real
	 *         position back); false to let vanilla apply it.
	 */
	public boolean onVehicleMove(ServerPlayer player, net.minecraft.core.PositionAndRotation to,
			boolean onGround) {
		if (isExempt(player) || !config.antiCheatVehicleEnabled) return false;
		Entity vehicle = player.getRootVehicle();
		if (vehicle == null || vehicle == player) return false;
		if (player.isFallFlying()) return false;
		net.minecraft.world.phys.Vec3 pos = to.position();
		if (!Double.isFinite(pos.x) || !Double.isFinite(pos.y) || !Double.isFinite(pos.z)) {
			flag(player, "BadPackets", 10, "vehicle invalid coords", true);
			return true;
		}
		long now = System.currentTimeMillis();
		PlayerACData d = data(player.getUUID());
		int ping = pingOf(player);

		double step = Math.hypot(vehicle.getX() - pos.x, vehicle.getZ() - pos.z);
		if (step > config.antiCheatVehicleMaxStep) {
			alert(player, "VehicleTeleport", String.format("step=%.2f", step));
			return rubberbandVehicle(player, vehicle);
		}

		if (d.vehicleWindowStartMs == 0) {
			d.vehicleWindowStartMs = now;
			d.vehicleWindowDistance = 0.0;
		}
		d.vehicleWindowDistance += step;
		long elapsed = now - d.vehicleWindowStartMs;
		if (elapsed >= VehiclePolicy.WINDOW_MS) {
			double rate = VehiclePolicy.rate(d.vehicleWindowDistance, elapsed);
			double limit = vehicleLimit(vehicle) + speedAllowance(ping);
			if (rate > limit) {
				d.vehicleOverWindows++;
				if (d.vehicleOverWindows >= VehiclePolicy.OVER_WINDOWS_TO_ALERT) {
					d.vehicleOverWindows = 0;
					alert(player, "VehicleSpeed",
							String.format("%.1f b/s > %.1f", rate, limit));
					return config.antiCheatVehicleEnforce
							? rubberbandVehicle(player, vehicle) : false;
				}
			} else {
				d.vehicleOverWindows = 0;
			}
			d.vehicleWindowStartMs = now;
			d.vehicleWindowDistance = 0.0;
		}
		return false;
	}

	private double vehicleLimit(Entity vehicle) {
		boolean boat = vehicle instanceof net.minecraft.world.entity.vehicle.boat.AbstractBoat;
		boolean minecart = vehicle instanceof net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
		double attr = 0.0;
		if (vehicle instanceof net.minecraft.world.entity.LivingEntity mount) {
			attr = mount.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED);
		}
		return VehiclePolicy.limitFor(boat, minecart, attr);
	}

	private boolean rubberbandVehicle(ServerPlayer player, Entity vehicle) {
		if (!isEnforce() || !config.antiCheatVehicleEnforce) return false;
		player.connection.send(new net.minecraft.network.protocol.game.ClientboundMoveVehiclePacket(
				net.minecraft.core.PositionAndRotation.of(vehicle.position(),
						vehicle.getYRot(), vehicle.getXRot())));
		return true;
	}

	// ---- Placement rate / scaffold ------------------------------------------

	/** Called from BlockPlaceCountMixin after a block really was placed. */
	public void onBlockPlaced(ServerPlayer player, BlockPos pos) {
		if (isExempt(player) || pos == null || !config.antiCheatFastPlaceEnabled) return;
		long now = System.currentTimeMillis();
		PlayerACData d = data(player.getUUID());
		int ping = pingOf(player);

		if (d.placeWindowStartMs == 0 || now - d.placeWindowStartMs >= PlacementPolicy.RATE_WINDOW_MS) {
			d.placeWindowStartMs = now;
			d.placesInWindow = 1;
		} else {
			d.placesInWindow++;
		}

		BlockPos feet = player.blockPosition();
		boolean underFeet = PlacementPolicy.isUnderFeet(pos.getX(), pos.getY(), pos.getZ(),
				feet.getX(), feet.getY() - 1, feet.getZ());
		d.underFeetStreak = PlacementPolicy.nextStreak(d.underFeetStreak, underFeet);

		double rise = d.lastPlaceY == 0.0 ? 0.0 : player.getY() - d.lastPlaceY;
		d.lastPlaceY = player.getY();

		if (d.towerWindowStartMs == 0 || rise <= 0 || now - d.towerWindowStartMs > 5_000L) {
			d.towerWindowStartMs = now;
			d.towerStartY = player.getY();
		}
		double towerRise = player.getY() - d.towerStartY;

		if (PlacementPolicy.tooFast(d.placesInWindow, ping)) {
			tellOnce(player, d, now, "FastPlace", d.placesInWindow + "/s");
		} else if (PlacementPolicy.isScaffold(d.underFeetStreak, rise)) {
			tellOnce(player, d, now, "Scaffold",
					String.format("under-feet=%d rise=%.2f", d.underFeetStreak, rise));
		} else if (PlacementPolicy.isTower(towerRise, now - d.towerWindowStartMs)) {
			tellOnce(player, d, now, "Tower",
					String.format("rise=%.1f in %dms", towerRise, now - d.towerWindowStartMs));
			d.towerWindowStartMs = now;
			d.towerStartY = player.getY();
		}
	}

	/** One alert per 5s per player so one burst does not fill the log. */
	private void tellOnce(ServerPlayer player, PlayerACData d, long now, String check, String detail) {
		if (now - d.lastPlaceAlertMs < 5_000L) return;
		d.lastPlaceAlertMs = now;
		alert(player, check, detail);
	}

	// ---- Aim analysis -------------------------------------------------------

	/** Keeps rotation history for the aim rules; called for every look packet. */
	private void recordRotation(PlayerACData d, float yaw, float pitch) {
		if (!config.antiCheatAimEnabled) return;
		long tick = d.rotSamples.size() + 1; // ordinal only, ordering is all we need
		d.rotSamples.addLast(new double[]{tick, yaw, pitch});
		while (d.rotSamples.size() > AimPolicy.SAMPLES) d.rotSamples.removeFirst();
		if (d.hasLastRot) {
			double delta = AimPolicy.wrapDegrees(yaw - d.lastYaw);
			if (Math.abs(delta) >= AimPolicy.GCD_MIN_STEP) {
				d.yawDeltas.addLast(delta);
				while (d.yawDeltas.size() > AimPolicy.GCD_SAMPLES * 2) d.yawDeltas.removeFirst();
			}
		}
		d.lastYaw = yaw;
		d.lastPitch = pitch;
		d.hasLastRot = true;
	}

	private void aimCheck(ServerPlayer player, PlayerACData d, long now) {
		if (!config.antiCheatAimEnabled) return;
		if (d.rotSamples.size() >= 2) {
			double[] last = d.rotSamples.peekLast();
			double[] prev = null;
			int i = 0;
			for (double[] sample : d.rotSamples) {
				if (i++ == d.rotSamples.size() - 2) {
					prev = sample;
					break;
				}
			}
			double dyaw = prev == null ? 0.0
					: Math.abs(AimPolicy.wrapDegrees(last[1] - prev[1]));
			if (config.antiCheatAimSnapEnabled && AimPolicy.isSnap(dyaw, 1)
					&& now - d.lastAimAlertMs >= 10_000L) {
				d.lastAimAlertMs = now;
				alert(player, "AimSnap", String.format("yaw=%.1f in 1 tick", dyaw));
				return;
			}
		}
		if (config.antiCheatAimGcdEnabled && d.yawDeltas.size() >= AimPolicy.GCD_SAMPLES) {
			double[] deltas = new double[d.yawDeltas.size()];
			int i = 0;
			for (double v : d.yawDeltas) deltas[i++] = v;
			double g = AimPolicy.quantum(deltas);
			if (AimPolicy.isQuantized(g) && now - d.lastAimAlertMs >= 10_000L) {
				d.lastAimAlertMs = now;
				alert(player, "AimGcd", String.format("step=%.6f over %d deltas", g, deltas.length));
			}
		}
	}

	// ---- Auto-totem / auto-armor (monitor only) -----------------------------

	/**
	 * A container click. Returns {@code false} always: nothing here cancels a
	 * player's inventory, it only records that a swap landed faster than the
	 * player could have reacted to the damage that motivated it.
	 */
	public boolean onContainerClick(ServerPlayer player,
			net.minecraft.network.protocol.game.ServerboundContainerClickPacket packet) {
		if (isExempt(player) || !config.antiCheatSwapEnabled) return false;
		PlayerACData d = data(player.getUUID());
		long now = System.currentTimeMillis();
		int ping = pingOf(player);
		int slot = packet.slotNum();

		if (slot >= net.minecraft.world.inventory.InventoryMenu.ARMOR_SLOT_START
				&& slot < net.minecraft.world.inventory.InventoryMenu.ARMOR_SLOT_START
						+ net.minecraft.world.inventory.InventoryMenu.ARMOR_SLOT_COUNT) {
			long since = now - d.lastArmorBreakMs;
			if (d.lastArmorBreakMs != 0 && SwapPolicy.isAutoArmor(since, ping)) {
				if (SwapPolicy.shouldAlert(++d.autoArmorStreak) && now - d.lastSwapAlertMs >= 10_000L) {
					d.autoArmorStreak = 0;
					d.lastSwapAlertMs = now;
					alert(player, "AutoArmor", "armor refilled in " + since + "ms");
				}
			} else {
				d.autoArmorStreak = 0;
			}
		}

		if (slot == net.minecraft.world.inventory.InventoryMenu.SHIELD_SLOT
				&& d.lastHealthDropMs != 0) {
			long since = now - d.lastHealthDropMs;
			if (SwapPolicy.isAutoTotem(d.lastHealthDrop, since, ping)) {
				if (SwapPolicy.shouldAlert(++d.autoTotemStreak) && now - d.lastSwapAlertMs >= 10_000L) {
					d.autoTotemStreak = 0;
					d.lastSwapAlertMs = now;
					alert(player, "AutoTotem", String.format("hp-%.1f then offhand in %dms",
							d.lastHealthDrop, since));
				}
			}
		}
		return false;
	}

	/** A hotbar slot change. Same rules as a container click, nothing cancelled. */
	public boolean onSlotChange(ServerPlayer player, int slot) {
		if (isExempt(player)) return false;
		countNonMovePacket(player);
		return false;
	}

	// ---- Connection-level packet ceiling ------------------------------------

	/**
	 * Counts one non-movement play packet. Over the ceiling for three windows in
	 * a row the connection is dropped: this is a flood, not a cheat, so it gets
	 * a plain kick and no VL.
	 */
	public void countNonMovePacket(ServerPlayer player) {
		if (player == null || !config.antiCheatFloodEnabled) return;
		long now = System.currentTimeMillis();
		PlayerACData d = data(player.getUUID());
		if (now - d.floodWindowStartMs >= FloodPolicy.WINDOW_MS) {
			d.floodWindowStartMs = now;
			d.floodPacketsInWindow = 0;
		}
		d.floodPacketsInWindow++;
		if (!FloodPolicy.overLimit(d.floodPacketsInWindow)) return;
		d.floodStrikes++;
		d.floodWindowStartMs = now;
		d.floodPacketsInWindow = 0;
		if (!FloodPolicy.shouldKick(d.floodStrikes)) return;
		d.floodStrikes = 0;
		int max = FloodPolicy.MAX_PER_SECOND;
		store.append(new ViolationStore.Record(now, player.getUUID().toString(),
				player.getScoreboardName(), "PacketFlood", 0, "kick", "> " + max + "/s"));
		ClaimMap.LOGGER.warn("[anticheat] {} kicked for PacketFlood (> {}/s)",
				player.getScoreboardName(), max);
		player.connection.disconnect(Component.literal(
				"§c[TimeSMP Anti-Cheat]\n§fส่งข้อมูลผิดปกติ กรุณาตรวจสอบโปรแกรมเสริมหรือลองใหม่ภายหลัง"));
	}

	/**
	 * Records an interaction made from past the desync ceiling. Not a cancel:
	 * one stale packet produces the same reading, so only a run of them means
	 * anything, and even then an operator decides.
	 */
	private boolean recordFarInteraction(ServerPlayer player, PlayerACData d, double dist,
			String kind, long now) {
		d.lastFarDistPrev = d.lastFarDist;
		d.farInteractCount++;
		d.lastFarDist = dist;
		if (d.farInteractCount < 3) return true;
		boolean staticCamera = Math.abs(dist - d.lastFarDistPrev) < 0.5;
		if (now - d.farAlertWindowMs >= 5_000L) {
			d.farAlertWindowMs = now;
			alert(player, staticCamera ? "FreecamFarStatic" : "FreecamFarReach",
					String.format("%s dist=%.1f streak=%d", kind, dist, d.farInteractCount));
		}
		return true;
	}

	// ---- VL & Enforcement ---------------------------------------------------

	private boolean isEnforce() {
		return "enforce".equalsIgnoreCase(config.antiCheatMode);
	}

	/**
	 * Pure VL budgeting (unit-tested): the first flag in a one-second window
	 * adds its full weight, every further flag in the same window adds at most
	 * 2. A cheat that keeps tripping the check for seconds still climbs to
	 * kickVL; a single desync burst that trips four checks in 50 ms no longer
	 * jumps 6 -> 24 and kicks instantly.
	 */
	public static int vlGain(int weight, int alreadyGainedThisSecond) {
		int w = Math.max(1, weight);
		return alreadyGainedThisSecond > 0 ? Math.min(w, 2) : w;
	}

	private boolean flag(ServerPlayer player, String check, int weight, String detail, boolean canCancel) {
		long now = System.currentTimeMillis();
		PlayerACData d = data(player.getUUID());
		// Re-open the budget window on the first flag of each second.
		if (now - d.vlWindowStartMs >= 1_000L) {
			d.vlWindowStartMs = now;
			d.vlGainInWindow = 0;
		}
		d.vl += vlGain(weight, d.vlGainInWindow);
		d.vlGainInWindow += Math.max(1, weight);
		d.lastViolationMs = now;
		// Record the player's latency alongside the violation so ops can tell a
		// genuine cheat from a lag spike at a glance.
		detail = detail + " ping=" + pingOf(player) + "ms";

		boolean enforce = isEnforce();
		boolean shouldKick = enforce && d.vl >= Math.max(10, config.antiCheatKickVl);
		String action = shouldKick ? "kick" : (enforce && canCancel ? "cancel" : "monitor");

		store.append(new ViolationStore.Record(now, player.getUUID().toString(),
				player.getScoreboardName(), check, d.vl, action, detail));
		var ev = ClaimMap.events();
		if (ev != null) {
			ev.log("anticheat", shouldKick ? "KICK" : "VIOLATION", player.getScoreboardName(),
					player.getUUID().toString(), player.level().dimension().toString(),
					player.getBlockX(), player.getBlockY(), player.getBlockZ(),
					check + " VL=" + d.vl + " " + detail);
		}
		ClaimMap.LOGGER.warn("[anticheat] {} failed {} (VL={}, action={}): {}",
				player.getScoreboardName(), check, d.vl, action, detail);

		if (shouldKick) {
			notifyAlerts(player.getScoreboardName(), check, d.vl, detail, true);
			d.vl = 0;
			player.connection.disconnect(Component.literal(
					"§c[TimeSMP Anti-Cheat]\n§fตรวจพบพฤติกรรมผิดปกติ: §e" + check
							+ "\n§7(" + detail + ")"));
			return true;
		}

		if (d.vl >= 8 && now - d.lastAlertMs >= 30_000L) {
			d.lastAlertMs = now;
			notifyAlerts(player.getScoreboardName(), check, d.vl, detail, false);
		}
		return enforce && canCancel;
	}

	private void notifyAlerts(String playerName, String check, int vl, String detail, boolean kicked) {
		// Discord only: anti-cheat notices go to their own channel (falling back
		// to the main chat channel), never to in-game chat.
		DiscordBridge dc = this.discord;
		if (dc != null) {
			String dcMsg = kicked
					? "🚨 **[Anti-Cheat KICK]** `" + playerName + "` ถูกเตะออก (`" + check + "`, VL " + vl + " — " + detail + ")"
					: "⚠️ **[Anti-Cheat]** `" + playerName + "` น่าสงสัย `" + check + "` (VL " + vl + " — " + detail + ")";
			dc.sendAnticheat(dcMsg);
		}
	}

	/** Pure distance from point to AABB (unit-tested). */
	public static double distanceToBox(Vec3 p, AABB box) {
		double dx = Math.max(box.minX - p.x, Math.max(0.0, p.x - box.maxX));
		double dy = Math.max(box.minY - p.y, Math.max(0.0, p.y - box.maxY));
		double dz = Math.max(box.minZ - p.z, Math.max(0.0, p.z - box.maxZ));
		return Math.sqrt(dx * dx + dy * dy + dz * dz);
	}
}
