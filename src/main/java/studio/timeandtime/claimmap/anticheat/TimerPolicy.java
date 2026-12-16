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
 * behaviour, which is why the check fired on honest players and only them.
 *
 * <p>A timer hack does not add one packet — it multiplies the tick rate. The
 * rate is therefore judged over a long window (5 s), against a ceiling far
 * above a 2-packet client (60 pkt/s), and only after several windows agree.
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
}
