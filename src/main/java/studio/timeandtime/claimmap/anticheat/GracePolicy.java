package studio.timeandtime.claimmap.anticheat;

/**
 * Pure rules for latency grace: how long a player may be excused from a check,
 * and which checks a given excuse actually covers.
 *
 * <p>Two problems are fixed here, both measured from the server log:</p>
 *
 * <ul>
 *   <li><b>Unbounded ping grace.</b> Every packet from a player at 500 ms or
 *       worse asked for a fresh two-second grace, and {@code grantGrace} takes
 *       the maximum, so the window never closed. A lag switch (or simply a
 *       saturated uplink) therefore disabled every movement check for as long
 *       as it lasted. The budget below caps the total excused time inside a
 *       rolling window, so a genuinely bad link still gets its two seconds per
 *       spike, but cannot hold the checks off forever.</li>
 *   <li><b>One grace for everything.</b> Being hit knocks the body around and
 *       puts the client and the server out of step for a moment, which is a
 *       physics problem; it never changes how far the eye is from the block
 *       being mined. Sharing a single deadline meant a player who was being hit
 *       repeatedly could not be reached at all. Grace is now scoped: a hit only
 *       excuses movement, not reach.</li>
 * </ul>
 *
 * <p>Everything here is arithmetic on timestamps so it is unit-testable without
 * a Minecraft server.</p>
 */
public final class GracePolicy {
	private GracePolicy() {
	}

	/** Longest total ping grace granted inside {@link #BUDGET_WINDOW_MS}. */
	public static final long BUDGET_MS = 12_000L;
	/** Rolling window the budget is measured over. */
	public static final long BUDGET_WINDOW_MS = 60_000L;
	/** Grace a lag spike grants (one spike, not one per packet). */
	public static final long PING_GRACE_MS = 2_000L;
	/** Grace after the body is moved by damage, knockback or a riptide. */
	public static final long KNOCKBACK_GRACE_MS = 1_500L;
	/** Grace after the server itself moves the body (/home, /warp, respawn). */
	public static final long TELEPORT_GRACE_MS = 3_000L;

	/**
	 * What one grace excuses. A check asks for its scope and only sees grace
	 * granted in that scope.
	 */
	public enum Scope {
		/** Reach, wall hits, far interactions: distances between two players. */
		GEOMETRY,
		/** Speed, fly, vclip, timer: the body's own motion. */
		PHYSICS,
		/** Click rate and aim samples: what the client says it did. */
		COMBAT
	}

	/** Whether a spike may still be excused given what was already granted. */
	public static boolean withinBudget(long grantedInWindow) {
		return grantedInWindow < BUDGET_MS;
	}

	/** How much of this request the remaining budget can pay for. */
	public static long clampToBudget(long requestedMs, long grantedInWindow) {
		long left = BUDGET_MS - grantedInWindow;
		if (left <= 0) return 0L;
		return Math.min(requestedMs, left);
	}

	/** True when the budget window has rolled over and must be reset. */
	public static boolean windowExpired(long nowMs, long windowStartMs) {
		return nowMs - windowStartMs >= BUDGET_WINDOW_MS;
	}

	/**
	 * True when a player spent so much of a minute in ping grace that the
	 * grace itself is the story. Monitor only: a mobile link on a moving train
	 * produces the same numbers, so this never punishes anyone on its own.
	 */
	public static boolean isAbnormal(long grantedInWindow) {
		return grantedInWindow >= BUDGET_MS * 3;
	}
}
