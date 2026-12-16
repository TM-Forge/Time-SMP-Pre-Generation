package studio.timeandtime.claimmap.anticheat;

/**
 * Pure rules for the vehicle speed check.
 *
 * <p>While a player is riding, the client is authoritative over the mount's
 * position: neither {@code onMovePacket} nor any other check ever sees it, and
 * {@code skipPhysics} turned the movement checks off entirely, so a player in a
 * boat could send any position at all. The boat was the strongest remaining
 * hole because it needs no cheat client — boarding is enough.</p>
 *
 * <p>Two independent measurements are used because they catch different things:
 * a single impossible step (teleport, one packet) and a sustained rate over two
 * seconds (a speed multiplier, many packets). Neither is enforced in the first
 * release; both only record an alert for ops.</p>
 */
public final class VehiclePolicy {
	private VehiclePolicy() {
	}

	/** Boat / raft ceiling: vanilla tops out around 8 b/s on still water. */
	public static final double BOAT_BPS = 9.5;
	/** Minecart ceiling: 8 b/s on powered rail, less everywhere else. */
	public static final double MINECART_BPS = 8.5;
	/** Horse / pig / strider ceiling before attributes are considered. */
	public static final double MOUNT_BPS = 14.5;
	/** Any other rideable: generous, it is only here to catch teleports. */
	public static final double OTHER_BPS = 12.0;
	/** One packet may not move a vehicle further than this (blocks). */
	public static final double MAX_STEP = 4.0;
	/** Rate window, matching {@link SpeedPolicy#WINDOW_MS}. */
	public static final long WINDOW_MS = 2_000L;
	/** Consecutive over-limit windows before an alert. */
	public static final int OVER_WINDOWS_TO_ALERT = 3;

	/** Rate in blocks per second, or {@code -1} when the window is too short. */
	public static double rate(double distance, long elapsedMs) {
		if (elapsedMs < SpeedPolicy.MIN_WINDOW_MS) return -1.0;
		return distance * 1000.0 / elapsedMs;
	}

	/** One step that no survival vehicle can make in a single tick. */
	public static boolean isTeleport(double step) {
		return step > MAX_STEP;
	}

	/**
	 * Speed ceiling for the vehicle kind, before the ping allowance is added.
	 * A living mount uses its own movement speed attribute when that is higher
	 * than the baseline, because a horse with Speed II legitimately outruns a
	 * boat and the server can read the attribute directly.
	 */
	public static double limitFor(boolean boat, boolean minecart, double movementSpeedAttribute) {
		if (boat) return BOAT_BPS;
		if (minecart) return MINECART_BPS;
		if (movementSpeedAttribute > 0.0) {
			// Vanilla walking speed is 0.1; scale the mount ceiling with it so a
			// fast horse raises its own limit instead of being flagged.
			return Math.max(OTHER_BPS, MOUNT_BPS * (movementSpeedAttribute / 0.1));
		}
		return OTHER_BPS;
	}
}
