package studio.timeandtime.claimmap.anticheat;

/**
 * Pure rules for aim analysis.
 *
 * <p>MultiAura only sees several <em>different</em> targets in one tick, so a
 * client that hits one target and aims for it perfectly was invisible. The
 * server already receives yaw and pitch on every look packet, but nothing ever
 * looked at them.</p>
 *
 * <p>Three independent signals are measured, and they are deliberately not
 * merged into one score — each has a different false-positive profile:</p>
 *
 * <ul>
 *   <li>{@code AimGcd} — a client that computes rotations rather than reading
 *       a mouse produces deltas that are all whole multiples of one small
 *       number. A person's mouse deltas are noisy and share no common divisor.
 *       This is the strongest signal because it does not depend on how the
 *       player plays.</li>
 *   <li>{@code AimTrack} — keeping the crosshair inside one degree of a moving
 *       target for thirty ticks is not something hands do; the signal is only
 *       taken while the target is actually moving.</li>
 *   <li>{@code AimSnap} — a large yaw change in one tick immediately followed
 *       by a hit. This is <b>off by default</b>: dragging a finger across a
 *       phone screen turns the view faster than any mouse, so on a mobile
 *       server this rule flags honest players. It exists for PC-only setups and
 *       is configured separately.</li>
 * </ul>
 */
public final class AimPolicy {
	private AimPolicy() {
	}

	/** Yaw change (degrees) in one packet that counts as a snap. */
	public static final double SNAP_DEGREES = 60.0;
	/** A hit this soon after a snap is the aimbot pattern. */
	public static final int HIT_WINDOW_TICKS = 2;
	/** Rotation samples kept per player. */
	public static final int SAMPLES = 60;
	/** Yaw deltas needed before the GCD verdict means anything. */
	public static final int GCD_SAMPLES = 40;
	/** Smallest step that can be a real sensitivity quantum (degrees). */
	public static final double GCD_MIN_STEP = 0.0015;
	/** Relative error allowed when checking that every delta is a multiple. */
	public static final double GCD_EPSILON = 0.0005;
	/** Distance from the target's centre that still counts as "on target". */
	public static final double TRACK_MAX_ERROR_DEGREES = 1.0;
	/** Consecutive on-target ticks that no hand keeps up. */
	public static final int TRACK_TICKS = 30;
	/** The target must be moving at least this fast for tracking to mean anything. */
	public static final double TRACK_MIN_TARGET_SPEED = 0.1;

	/** True when the view jumped further than a hand can turn and a hit followed. */
	public static boolean isSnap(double degrees, int ticksToHit) {
		return Math.abs(degrees) > SNAP_DEGREES && ticksToHit <= HIT_WINDOW_TICKS;
	}

	/**
	 * Greatest common divisor of the non-zero deltas, as a rotation quantum.
	 * Returns {@code 0} while there are too few samples to judge or when a
	 * delta is so small it carries no information.
	 */
	public static double quantum(double[] deltas) {
		if (deltas == null) return 0.0;
		int usable = 0;
		double g = 0.0;
		for (double d : deltas) {
			double a = Math.abs(d);
			if (a < GCD_MIN_STEP) continue;
			usable++;
			g = g == 0.0 ? a : gcd(g, a);
			if (g < GCD_MIN_STEP) return 0.0;
		}
		return usable >= GCD_SAMPLES ? g : 0.0;
	}

	private static double gcd(double a, double b) {
		// Euclid with an epsilon stop: floats never reach exact zero.
		while (b > GCD_EPSILON) {
			double t = a % b;
			a = b;
			b = t;
		}
		return a;
	}

	/** True when the deltas all share a rotation quantum. */
	public static boolean isQuantized(double quantum) {
		return quantum >= GCD_MIN_STEP && quantum <= 1.0;
	}

	/** True when the crosshair stayed on a moving target long enough. */
	public static boolean isTracking(int onTargetTicks, double targetSpeed, double errorDegrees) {
		if (targetSpeed < TRACK_MIN_TARGET_SPEED) return false;
		if (errorDegrees > TRACK_MAX_ERROR_DEGREES) return false;
		return onTargetTicks >= TRACK_TICKS;
	}

	/**
	 * Yaw difference wrapped to [-180, 180]. Without the wrap a route through
	 * north reads as a 358 degree snap and every player who turns quickly is an
	 * aimbot.
	 */
	public static double wrapDegrees(double degrees) {
		double d = degrees % 360.0;
		if (d >= 180.0) d -= 360.0;
		if (d < -180.0) d += 360.0;
		return d;
	}
}
