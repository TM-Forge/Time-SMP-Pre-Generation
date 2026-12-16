package studio.timeandtime.claimmap.anticheat;

/**
 * Speed decisions (unit-tested). Speed is measured as a <em>rate</em>, blocks per
 * second over a fixed window, never as one packet's distance.
 *
 * <p>Why: a movement packet carries "where I am now". If a client's packets arrive
 * late, two ticks of walking are reported in one packet and the per-packet delta
 * doubles — an honest survivor at h=1.56 against a 1.21 cap with 53 ms ping, which
 * used to stack VL to a kick. Real cheating still shows up as a rate, because a
 * cheater sends as fast as an honest player: the window accumulates distance
 * against elapsed time instead of against packet count.
 */
public final class SpeedPolicy {
	/**
	 * The window over which the rate is measured, in milliseconds.
	 *
	 * <p>Two seconds, not one: a phone link stalls and then dumps a second of
	 * movement packets at once. Against a one-second window that burst arrives
	 * inside half the window's wall clock and reads as double speed. A two
	 * second window still catches a real cheater (they exceed the cap every
	 * second) but absorbs the burst.
	 */
	public static final long WINDOW_MS = 2_000L;
	/** A window shorter than this has too little data to judge. */
	public static final long MIN_WINDOW_MS = 250L;
	/**
	 * Vanilla sprinting is 5.6 b/s, but a sprint-jump chain reaches ~8.4 b/s at
	 * the moment of landing, which is where "8.1 b/s > 8.1" came from: honest
	 * players were flagging on every jump. The base is 5.8 to leave that peak
	 * inside the cap instead of on its edge.
	 */
	public static final double SPRINT_BLOCKS_PER_SECOND = 5.8;
	/**
	 * Headroom on the cap for batching: within a window the server may receive
	 * more movement packets than wall-clock ticks if the client stalled first.
	 * A real cheat is a multiple of vanilla speed, a burst is tens of percent.
	 */
	public static final double BATCH_TOLERANCE = 1.15;
	/** Extra room while airborne: a sprint-jump's horizontal peak lands here. */
	public static final double AIRBORNE_ALLOWANCE = 0.9;
	/** Consecutive over-limit windows before a flag, so one burst never counts. */
	public static final int OVER_WINDOWS_TO_FLAG = 4;

	/** Blocks per second a survival player may reach at this ping. */
	public static double maxBlocksPerSecond(int pingMs, int speedAmplifier, boolean slickFloor) {
		return maxBlocksPerSecond(pingMs, speedAmplifier, slickFloor, false);
	}

	/**
	 * Blocks per second a survival player may reach at this ping.
	 *
	 * @param airborne the body was not standing on the ground for the whole
	 *                 window: a sprint-jump or a knockback arc adds
	 *                 {@link #AIRBORNE_ALLOWANCE}
	 */
	public static double maxBlocksPerSecond(int pingMs, int speedAmplifier, boolean slickFloor,
			boolean airborne) {
		// Sprint, plus a ping allowance that covers batching without ever letting
		// a cheater through: any cheat worth having is twice vanilla speed.
		double max = SPRINT_BLOCKS_PER_SECOND + 3.0 + speedAllowance(pingMs);
		if (airborne) {
			max += AIRBORNE_ALLOWANCE;
		}
		if (speedAmplifier >= 0) {
			max += 1.4 * (speedAmplifier + 1);
		}
		if (slickFloor) {
			max += 2.6;
		}
		return max;
	}

	/**
	 * Whether a measured rate is really over the cap. A short batching burst
	 * that lands slightly above the limit is ignored; only a sustained excess
	 * (a cheat, or a link so broken the body teleports) crosses.
	 */
	public static boolean overLimit(double rate, double maxRate) {
		return rate > maxRate * BATCH_TOLERANCE;
	}

	/** Same shape as the per-check ping allowance: 1.2 b/s per second of ping, capped. */
	static double speedAllowance(int pingMs) {
		return Math.min(1.2, Math.max(0, pingMs) / 1000.0 * 1.2);
	}

	/**
	 * The rate over a window, or {@code -1} when the window is too short to judge.
	 */
	public static double rate(double distance, long elapsedMs) {
		if (elapsedMs < MIN_WINDOW_MS) return -1.0;
		return distance * 1000.0 / elapsedMs;
	}
}
