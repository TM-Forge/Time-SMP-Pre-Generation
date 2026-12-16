package studio.timeandtime.claimmap.anticheat;

/**
 * Fullbright suspicion, derived from the server-visible consequence of it:
 * a player walking through unlit deep ground while seeing everything.
 *
 * <p>This is a <strong>monitor only</strong> check. It never adds VL and can
 * never kick — a dark cave is a place a player is allowed to stand in, and the
 * evidence is a player <em>not</em> lighting it, which is legitimate for anyone
 * holding a torch or wearing a helmet with a light. The check exists so an op
 * can look at a suspicious name, not so the server punishes anyone.
 *
 * <p>What it observes: for a full window the body's feet are in block light
 * below {@link #DARK_LIGHT}, below {@link #DEEP_Y}, in survival, with no
 * night-vision or glowing effect, and holding no light source in either hand.
 * The inputs are the numbers the caller read from the level, so all of the
 * decision logic is testable without a world.
 */
public final class FullbrightPolicy {

	/** Block light at the feet this low means the player cannot see the floor. */
	public static final int DARK_LIGHT = 2;
	/** Deep enough that there is no sky light to fall back on. */
	public static final int DEEP_Y = 40;
	/** Suspicions needed inside one window before an op is told. */
	public static final int SUSPICIONS_TO_ALERT = 8;
	/** The window those suspicions must fall inside: 3 minutes. */
	public static final long WINDOW_MS = 180_000L;
	/** Minimum gap between two alerts for the same player. */
	public static final long ALERT_COOLDOWN_MS = 180_000L;
	/**
	 * Samples are taken once per second by the caller, so a player who stands
	 * still in the dark cannot accumulate 8 "suspicions" in 8 seconds and look
	 * like a cheater for doing nothing at all.
	 */
	public static final long SAMPLE_INTERVAL_MS = 1_000L;

	private FullbrightPolicy() {
	}

	/**
	 * Whether this sample is the situation fullbright would be indistinguishable
	 * from: no light, deep underground, no light source.
	 *
	 * @param blockLight  block light level at the feet (0-15)
	 * @param feetY       feet Y in the world
	 * @param survival    survival or adventure, not creative/spectator
	 * @param nightVision NIGHT_VISION is active
	 * @param glowing     GLOWING is active
	 * @param holdingLight a block or item that emits light is in either hand
	 */
	public static boolean isDarkDeepSample(int blockLight, int feetY, boolean survival,
			boolean nightVision, boolean glowing, boolean holdingLight) {
		if (!survival) return false;
		if (blockLight >= DARK_LIGHT) return false;
		if (feetY >= DEEP_Y) return false;
		if (nightVision || glowing) return false;
		if (holdingLight) return false;
		return true;
	}

	/**
	 * Where a suspicion counter stands after a dark sample.
	 *
	 * <p>The window slides: samples older than {@link #WINDOW_MS} are dropped,
	 * so a player who spends a minute in a dark mine and then lights it is not
	 * punished by the time they spent in it before.
	 */
	public static final class Track {
		private long windowStartMs;
		private int count;

		/** Records one sample; returns the count inside the window. */
		public int record(boolean darkSample, long nowMs) {
			if (windowStartMs == 0 || nowMs - windowStartMs >= WINDOW_MS) {
				windowStartMs = nowMs;
				count = darkSample ? 1 : 0;
				return count;
			}
			if (darkSample) count++;
			return count;
		}

		/** Drops the window; called after an alert so the next one needs 8 more. */
		public void reset() {
			windowStartMs = 0;
			count = 0;
		}

		public int count() {
			return count;
		}
	}

	/** Whether an accumulated count inside the window deserves an op alert. */
	public static boolean shouldAlert(int count, long sinceLastAlertMs) {
		if (count < SUSPICIONS_TO_ALERT) return false;
		return sinceLastAlertMs >= ALERT_COOLDOWN_MS;
	}
}
