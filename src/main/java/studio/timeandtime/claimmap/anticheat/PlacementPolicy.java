package studio.timeandtime.claimmap.anticheat;

/**
 * Pure rules for fast-place and scaffold detection.
 *
 * <p>Nothing counted placements before, so a client that places blocks in a
 * vertical wall behind itself (scaffold) or lifts itself a block per jump
 * (tower) was invisible. Vanilla holds a placement to about four or five per
 * second, so the rate alone separates an automation from a person.</p>
 *
 * <p>The tricky part is that the two honest behaviours look like the cheats:
 * bridging places blocks one step ahead at a stable height, and climbing a cliff
 * places blocks under the feet. Both are separated here by the <em>rise</em>
 * between placements — bridging does not go up, a tower gains a block per
 * placement, and a person climbing cannot sustain that rate.</p>
 */
public final class PlacementPolicy {
	private PlacementPolicy() {
	}

	/** Placements per second before the rate is suspicious. */
	public static final int MAX_PER_SECOND = 12;
	/** Window the rate is measured over. */
	public static final long RATE_WINDOW_MS = 1_000L;
	/** Consecutive placements under the player's own feet before it is scaffold. */
	public static final int SCAFFOLD_STREAK = 6;
	/** Feet rise per placement that a person cannot sustain (blocks). */
	public static final double MIN_RISE_PER_PLACE = 0.9;
	/** Blocks gained inside {@link #TOWER_WINDOW_MS} that make it a tower. */
	public static final double TOWER_RISE = 3.0;
	/** Fastest a person climbs by placing blocks under themselves (ms). */
	public static final long TOWER_WINDOW_MS = 1_500L;

	/** Pure rate verdict: placements inside one second. */
	public static boolean tooFast(int placementsInWindow, int pingMs) {
		// A stalled link delivers a batch at once; give high ping some room.
		int allowance = Math.min(4, pingMs / 200);
		return placementsInWindow > MAX_PER_SECOND + allowance;
	}

	/**
	 * True when a placement went under the player's own feet, which is the
	 * shape both a scaffold wall and a tower have in common.
	 */
	public static boolean isUnderFeet(int placedX, int placedY, int placedZ,
			int feetX, int feetYMinus1, int feetZ) {
		return placedX == feetX && placedY == feetYMinus1 && placedZ == feetZ;
	}

	/**
	 * True when a run of under-feet placements also gained height: placing a
	 * floor under yourself on flat ground gains nothing and never counts.
	 */
	public static boolean isScaffold(int underFeetStreak, double rise) {
		return underFeetStreak >= SCAFFOLD_STREAK && rise >= MIN_RISE_PER_PLACE;
	}

	/** True when enough height was gained fast enough to be a tower. */
	public static boolean isTower(double rise, long elapsedMs) {
		return rise >= TOWER_RISE && elapsedMs >= 0 && elapsedMs <= TOWER_WINDOW_MS;
	}

	/**
	 * Update the under-feet streak: any placement that is not directly beneath
	 * the player breaks it, so a real bridge (which places ahead) never builds
	 * a streak.
	 */
	public static int nextStreak(int current, boolean underFeet) {
		return underFeet ? current + 1 : 0;
	}
}
