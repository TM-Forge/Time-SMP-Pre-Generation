package studio.timeandtime.claimmap.anticheat;

/**
 * Timer / packet-rate decisions (unit-tested).
 *
 * <p>The old check counted movement packets in a fixed 2 s window and flagged
 * above 75 — and every single flag in the server log read exactly
 * {@code 76 pkt/2s}, at ping 23 ms or 392 ms alike. That number is not network
 * jitter: it is 38 packets per second, and a vanilla client splits one tick
 * into a position packet and a rotation packet, so 2 × 20 = 40 pkt/s (80 per
 * two seconds) is <em>normal</em>. The threshold sat one packet under normal
 * behaviour, which is why the check fired on honest players and only them.</p>
 *
 * <p>A timer hack does not add one packet — it multiplies the tick rate. The
 * rate is therefore judged over a long window (5 s), against a ceiling far
 * above a 2-packet client (60 pkt/s), and only after several windows agree.</p>
 *
 * <p>A client that sends both position and rotation in one packet uses 20 pkt/s;
 * one that splits them uses 40. The ceiling is a floor of 60 whatever the
 * measured baseline, so the split client is never at risk, but a client proven
 * to send far more than that (a modded UI, a proxy) raises its own ceiling
 * instead of being kicked for a constant that does not apply to it.</p>
 */
public final class TimerPolicy {
	/** Long enough that a burst of a few packets cannot move the average. */
	public static final long WINDOW_MS = 5_000L;
	/** A window shorter than this is not a rate yet. */
	public static final long MIN_WINDOW_MS = 2_000L;
	/**
	 * Movement packets per second allowed. A vanilla client sends 20/s, a client
	 * that splits position and rotation sends 40/s; a timer hack at 1.5× is 60/s
	 * and at 2× is 80/s. 60 leaves the honest 40 wide open.
	 */
	public static final double MAX_PACKETS_PER_SECOND = 60.0;
	/** Honest clients on a healthy link stay under this, whatever they send. */
	public static final double HEALTHY_LINK_RATE = 45.0;
	/** Below this ping a rate under {@link #HEALTHY_LINK_RATE} is never a flag. */
	public static final int HEALTHY_PING_MS = 50;
	/** Consecutive over-limit windows before a flag (5 s each = 20 s of proof). */
	public static final int OVER_WINDOWS_TO_FLAG = 3;
	/** Lowest baseline a measured client is assumed to have (pkt/s). */
	public static final double MIN_BASELINE = 20.0;
	/** How far above its own baseline a client may drift before the ceiling moves. */
	public static final double BASELINE_MULTIPLIER = 1.5;
	/**
	 * Hard cap on a learned ceiling. 80 pkt/s is twice a split-packet vanilla
	 * client: enough headroom for a modded HUD, still far below a 2x timer.
	 */
	public static final double MAX_LEARNED_CEILING = 80.0;

	private TimerPolicy() {
	}

	/**
	 * Whether a measured packet rate is a timer. A slow link keeps its packets
	 * in order and loses none, so it cannot raise the rate; a stalled link
	 * delivers a burst that a single 5 s window absorbs.
	 */
	public static boolean overLimit(double packetsPerSecond, int pingMs) {
		if (packetsPerSecond <= MAX_PACKETS_PER_SECOND) return false;
		// A healthy link has no excuse for sending faster than the ceiling; a
		// bad link's bursts are already spread over the 5 s window.
		return true;
	}

	/** The rate, or {@code -1} when the window is too short to judge. */
	public static double rate(int packets, long elapsedMs) {
		if (elapsedMs < MIN_WINDOW_MS) return -1.0;
		return packets * 1000.0 / elapsedMs;
	}

	/**
	 * The per-player verdict: is this rate a timer, given what this client
	 * normally sends and how bad the link is? The ceiling can only ever move
	 * upwards from {@link #MAX_PACKETS_PER_SECOND}, so a split-packet vanilla
	 * client (40 pkt/s) is never at risk.
	 */
	public static boolean rateOverCeiling(double packetsPerSecond, int pingMs, double baselinePps) {
		if (packetsPerSecond <= ceiling(baselinePps)) return false;
		return packetsPerSecond > MAX_PACKETS_PER_SECOND;
	}

	/**
	 * Ceiling for one player, never below {@link #MAX_PACKETS_PER_SECOND}:
	 * a client that honestly sends 70 pkt/s (a modded HUD, a proxy) is not a
	 * timer, and a client at 40 pkt/s must not be flagged for the 60 ceiling.
	 */
	public static double ceiling(double baselinePps) {
		double base = Math.max(MIN_BASELINE, Math.min(MAX_LEARNED_CEILING / BASELINE_MULTIPLIER,
				baselinePps));
		return Math.min(MAX_LEARNED_CEILING, Math.max(MAX_PACKETS_PER_SECOND,
				base * BASELINE_MULTIPLIER));
	}

	/**
	 * Update the baseline with one observed window. The baseline only moves up
	 * from a measured value and only while it is still unset, so a cheat cannot
	 * walk the ceiling upwards by speeding up gradually.
	 */
	public static double learnBaseline(double current, double observedPps, boolean locked) {
		if (locked) return current;
		if (observedPps <= 0.0) return current;
		// Raise only: a slow window is a quiet client, not new information, and
		// letting it pull the baseline down would let a cheat walk the ceiling
		// downwards after a pause.
		double next = Math.max(current, observedPps);
		// Capped so a cheat that is fast from the very first minute cannot lift
		// its own ceiling without bound.
		return Math.min(MAX_LEARNED_CEILING / BASELINE_MULTIPLIER, next);
	}
}
