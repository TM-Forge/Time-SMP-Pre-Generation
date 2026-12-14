package studio.timeandtime.claimmap.world;

/**
 * One place that turns a world's raw clock ticks into the short clock shown in
 * the tab list and on the dashboard.
 *
 * <p>The in-game clock is quantised to <b>10-minute</b> steps so it only changes
 * every ten in-game minutes instead of every tick — the tab list re-sends a
 * header/footer whenever the text changes, so a coarser clock is markedly
 * lighter on the server and the clients.
 */
public final class GameClock {
	private GameClock() {
	}

	/** In-game clock with 10-minute precision, for example {@code "06:30"}. */
	public static String format(long dayTime) {
		long t = Math.floorMod(dayTime + 6000L, 24_000L);
		int hours = (int) (t / 1_000L);
		int mins = (int) ((t % 1_000L) * 60L / 1_000L);
		mins = (mins / 10) * 10;
		return String.format("%02d:%02d", hours, mins);
	}

	/** Absolute in-game day number (0-based). */
	public static long day(long dayTime) {
		return Math.floorDiv(dayTime, 24_000L);
	}

	/** True during the bright half of the day (06:00–18:00). */
	public static boolean isDay(long dayTime) {
		// dayTime itself is already 0 = 06:00 (sunrise) and 12000 = 18:00
		// (sunset), so the bright half is the first 12000 ticks. Do NOT apply
		// the +6000 display shift here: doing so labelled 12:00–18:00 as night
		// (e.g. 16:30 showed the moon icon in the tab list and dashboard).
		return Math.floorMod(dayTime, 24_000L) < 12_000L;
	}

	/** A sun/moon prefix in section-sign colour codes. */
	public static String icon(long dayTime) {
		return isDay(dayTime) ? "§e☀ " : "§9🌙 ";
	}
}
