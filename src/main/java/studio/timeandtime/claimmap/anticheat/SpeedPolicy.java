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
	/** The window over which the rate is measured, in milliseconds. */
	public static final long WINDOW_MS = 1_000L;
	/** A window shorter than this has too little data to judge. */
	public static final long MIN_WINDOW_MS = 250L;
	/** Vanilla sprinting is 5.6 b/s; the cap below is generous on purpose. */
	public static final double SPRINT_BLOCKS_PER_SECOND = 5.6;

	/** Blocks per second a survival player may reach at this ping. */
	public static double maxBlocksPerSecond(int pingMs, int speedAmplifier, boolean slickFloor) {
		// Sprint 5.6 b/s, jumping while sprinting peaks higher, plus a ping
		// allowance that covers batching without ever letting a cheater through:
		// 6 b/s above vanilla would already be a visible teleport.
		double max = SPRINT_BLOCKS_PER_SECOND + 1.6 + speedAllowance(pingMs);
		if (speedAmplifier >= 0) {
			max += 1.4 * (speedAmplifier + 1);
		}
		if (slickFloor) {
			max += 2.6;
		}
		return max;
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
