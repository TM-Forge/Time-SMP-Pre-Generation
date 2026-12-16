package studio.timeandtime.claimmap.anticheat;

import net.minecraft.core.BlockPos;

/** Per-player runtime state for anti-cheat checks and VL decay. */
public final class PlayerACData {
	public int vl;
	public long lastViolationMs;
	public long lastDecayMs;
	public long lastAlertMs;

	// Movement state
	public String lastDimension;
	public String safeDimension;
	public boolean hasLastPos;
	public double lastX;
	public double lastY;
	public double lastZ;
	public double safeX;
	public double safeY;
	public double safeZ;
	public boolean hasSafePos;
	public int airTicks;
	/** Feet Y when the current air streak began (meaningful only with {@link #hasAirStartY}). */
	public double airStartY;
	public boolean hasAirStartY;
	/**
	 * Grace deadlines, one per {@link GracePolicy.Scope}. A knockback excuses
	 * movement but never reach, so the three are tracked apart instead of all
	 * checks reading one shared deadline.
	 */
	public long geometryGraceUntilMs;
	public long physicsGraceUntilMs;
	public long combatGraceUntilMs;
	/** Total ping grace granted inside the current budget window. */
	public long graceBudgetWindowStartMs;
	public long graceGrantedInWindowMs;
	public long lastGraceAlertMs;

	// Timer check (rolling window, judged as a rate: see TimerPolicy)
	public long moveWindowStartMs;
	public int movePacketsInWindow;
	public int timerOverWindows;
	/** Movement packets per second this client normally sends (0 = not measured yet). */
	public double baselinePps;
	/** True once the baseline was measured at join and must stop learning. */
	public boolean baselineLocked;
	public long baselineWindowStartMs;
	public int baselinePackets;
	public double timerRateOverride;
	public int hoverStreak;
	// Speed is a rate (blocks per second), not a per-packet distance: a client
	// whose packets arrive late batches two ticks into one delta, which a
	// per-packet check reads as double speed. These track a full-second window.
	public long speedWindowStartMs;
	public double speedWindowDistance;
	/** Consecutive full seconds in which the measured rate exceeded the limit. */
	public int speedOverWindows;
	// Global VL budget: total VL a player may gain per second, whatever the
	// check. A real cheat is caught over several seconds; a desync burst is not.
	public long vlWindowStartMs;
	public int vlGainInWindow;

	// Combat state
	public long clickWindowStartMs;
	public int clicksInWindow;
	public long lastAttackTick;
	public int lastTargetEntityId = -1;
	public int attackTargetsThisTick;
	// Dedup windows so one stale/desynced packet cannot pile up VL across
	// several checks in the same second.
	public long attackWindowStartMs;
	public boolean attackFlaggedThisWindow;
	public long breakWindowStartMs;
	public boolean breakFlaggedThisWindow;

	// World / mining state
	public long breakStartMs;
	public BlockPos breakStartPos;
	public long lastBreakTick;
	public int breaksThisTick;
	public long miningWindowStartMs;
	public int rareOresMined;
	public int stoneMined;
	public long lastMiningAlertMs;

	// Interaction reach (block placement / container use)
	public long useWindowStartMs;
	public boolean useFlaggedThisWindow;
	// Far interactions (past the desync ceiling): recorded, never cancelled.
	public int farInteractCount;
	public double lastFarDist;
	public double lastFarDistPrev;
	public long farAlertWindowMs;

	// Vehicle movement (ServerboundMoveVehiclePacket). Before this existed a
	// player in a boat could send any position: skipPhysics turned every
	// movement check off while riding.
	public long vehicleWindowStartMs;
	public double vehicleWindowDistance;
	public int vehicleOverWindows;

	// Placement rate / scaffold / tower (see PlacementPolicy)
	public long placeWindowStartMs;
	public int placesInWindow;
	public int underFeetStreak;
	public double lastPlaceY;
	public long towerWindowStartMs;
	public double towerStartY;
	public long lastPlaceAlertMs;

	// Aim analysis (see AimPolicy). Rotation samples are stored as triples so
	// the snap test can ask "how long ago did the view move this far".
	public final java.util.ArrayDeque<double[]> rotSamples = new java.util.ArrayDeque<>();
	public final java.util.ArrayDeque<Double> yawDeltas = new java.util.ArrayDeque<>();
	public float lastYaw;
	public float lastPitch;
	public boolean hasLastRot;
	public long lastAimAlertMs;
	public int trackTicks;

	// Auto-totem / auto-armor (see SwapPolicy). Monitor only.
	public float lastHealth = 20.0f;
	public float lastHealthDrop;
	public long lastHealthDropMs;
	public long lastArmorBreakMs;
	public boolean hadArmorHead;
	public boolean hadArmorChest;
	public boolean hadArmorLegs;
	public boolean hadArmorFeet;
	public int autoTotemStreak;
	public int autoArmorStreak;
	public long lastSwapAlertMs;

	// Connection-level packet ceiling (see FloodPolicy)
	public long floodWindowStartMs;
	public int floodPacketsInWindow;
	public int floodStrikes;

	// Freecam detection
	/** Last rotation-bearing movement packet (0 = none since join). */
	public long lastRotMs;
	/** Last movement packet of any kind (0 = none since join): proves the client is alive even when it never rotates. */
	public long lastMoveMs;
	/** When the server-side body position last changed (0 = not frozen). */
	public long frozenSinceMs;
	public String frozenDimension;
	public double frozenX;
	public double frozenY;
	public double frozenZ;
	/** The spot a hover is measured from, and when it was last left (drift radius). */
	public double hoverX;
	public double hoverY;
	public double hoverZ;
	public long hoverSinceMs;
	/** Consecutive ticks whose body sat inside a collision block. */
	public int ticksInsideBlock;
	/** Consecutive ticks claiming `onGround` with no support under the feet. */
	public int ticksFalseGround;
	/** Consecutive ticks the body sat in a chunk the server never sent. */
	public int ticksUnloaded;
	public long freecamLastFlagMs;
	public long freecamLastIdleLogMs;
	// Camera-distance rule (FreecamReach): an interaction made from past the
	// body's reach plus a block. Shared by break/place/attack and deduped so one
	// stale burst cannot stack VL into a kick.
	public long freecamReachWindowStartMs;
	public boolean freecamReachFlaggedThisWindow;

	// Fullbright suspicion (monitor only: this counter is never added to `vl`
	// and can never kick). One sample per second of "standing in the dark with
	// no light source"; an op is told after 8 inside a 3-minute window.
	public final FullbrightPolicy.Track fullbright = new FullbrightPolicy.Track();
	public long fullbrightNextSampleMs;
	public long fullbrightLastAlertMs;

	// Sign translation probe (volatile/queue: written from the network thread
	// when replies arrive, consumed on the server thread in tick)
	public long signJoinMs;
	public long signNextAtMs;
	/** Probe signs in flight; the network thread removes the answered ones. */
	public final java.util.concurrent.ConcurrentLinkedQueue<SignProbe.Pending> signPending =
			new java.util.concurrent.ConcurrentLinkedQueue<>();
	/** Keys of a sign hit: set by the network thread, consumed on the server thread. */
	public volatile java.util.List<String> signHitKeys;
	/** Probe cycles whose signs the client never answered (blocked on purpose). */
	public int signSilentCycles;
	/**
	 * Last dimension seen by the probe driver. A freecam user usually switches
	 * it on right after a portal or a /wo warp, so a new dimension triggers an
	 * immediate re-probe instead of waiting for the next 5-minute cycle.
	 */
	public String signLastDimension;

	public void grantGrace(long nowMs, long durationMs) {
		grant(nowMs, durationMs, GracePolicy.Scope.PHYSICS, GracePolicy.Scope.GEOMETRY,
				GracePolicy.Scope.COMBAT);
	}

	/**
	 * Grant grace in one scope only. Being hit moves the body, which the
	 * movement checks must forgive; it never changes how far the eye is from a
	 * block, so reach must stay armed.
	 */
	public void grant(long nowMs, long durationMs, GracePolicy.Scope... scopes) {
		long until = nowMs + durationMs;
		if (until > physicsGraceUntilMs && has(scopes, GracePolicy.Scope.PHYSICS)) {
			physicsGraceUntilMs = until;
		}
		if (until > geometryGraceUntilMs && has(scopes, GracePolicy.Scope.GEOMETRY)) {
			geometryGraceUntilMs = until;
		}
		if (until > combatGraceUntilMs && has(scopes, GracePolicy.Scope.COMBAT)) {
			combatGraceUntilMs = until;
		}
		if (has(scopes, GracePolicy.Scope.PHYSICS)) airTicks = 0;
	}

	private static boolean has(GracePolicy.Scope[] scopes, GracePolicy.Scope scope) {
		for (GracePolicy.Scope s : scopes) if (s == scope) return true;
		return false;
	}

	/**
	 * Grant ping grace, capped by a rolling budget so a lag switch (or a
	 * saturated uplink) cannot hold every check off indefinitely: each spike
	 * still earns its two seconds, but only until the minute's budget is spent.
	 */
	public void grantPingGrace(long nowMs, long durationMs) {
		if (GracePolicy.windowExpired(nowMs, graceBudgetWindowStartMs)) {
			graceBudgetWindowStartMs = nowMs;
			graceGrantedInWindowMs = 0;
		}
		long allowed = GracePolicy.clampToBudget(durationMs, graceGrantedInWindowMs);
		if (allowed <= 0) return;
		graceGrantedInWindowMs += allowed;
		grant(nowMs, allowed, GracePolicy.Scope.GEOMETRY, GracePolicy.Scope.COMBAT);
	}

	/** Physics grace without a budget: knockback and teleports, not latency. */
	public void grantPhysicsGrace(long nowMs, long durationMs) {
		grant(nowMs, durationMs, GracePolicy.Scope.PHYSICS);
	}

	public boolean inGrace(long nowMs) {
		return nowMs < physicsGraceUntilMs || nowMs < geometryGraceUntilMs
				|| nowMs < combatGraceUntilMs;
	}

	public boolean inPhysicsGrace(long nowMs) {
		return nowMs < physicsGraceUntilMs;
	}

	public boolean inGeometryGrace(long nowMs) {
		return nowMs < geometryGraceUntilMs;
	}

	public boolean inCombatGrace(long nowMs) {
		return nowMs < combatGraceUntilMs;
	}
}
