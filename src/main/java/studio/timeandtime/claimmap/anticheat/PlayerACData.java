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
	public long graceUntilMs;

	// Timer check (rolling window, judged as a rate: see TimerPolicy)
	public long moveWindowStartMs;
	public int movePacketsInWindow;
	public int timerOverWindows;
	public int speedStreak;
	public int hoverStreak;
	// Speed dedup: one flag per window so a single desync burst cannot stack
	// 6+6+6+6 VL inside one second and kick an honest player.
	public long speedFlagWindowStartMs;
	public boolean speedFlaggedThisWindow;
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
		long until = nowMs + durationMs;
		if (until > graceUntilMs) graceUntilMs = until;
		airTicks = 0;
	}

	public boolean inGrace(long nowMs) {
		return nowMs < graceUntilMs;
	}
}
