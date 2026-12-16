package studio.timeandtime.claimmap.anticheat;

/**
 * Pure rules for keeping VL across a disconnect.
 *
 * <p>{@code onPlayerQuit} dropped the whole per-player record, so leaving and
 * rejoining reset the violation level to zero: a cheater only had to log out
 * once to be safe again, and the twenty-VL kick could never be reached by
 * anyone willing to reconnect. Keeping the value in memory was not enough
 * either — a server restart wiped it.</p>
 *
 * <p>The value is therefore rebuilt from the violation log that already exists
 * ({@link ViolationStore}, thirty-day retention), decayed by the time the
 * player was away. The decay matters more than the storage: an operator cannot
 * appeal a kick, so a player flagged by a bad connection last week must not be
 * kicked on sight today. One violation per fifteen minutes offline matches the
 * online decay in {@code AntiCheatManager.tick()}.</p>
 */
public final class VlPersistencePolicy {
	private VlPersistencePolicy() {
	}

	/** Offline time that removes one violation level, matching online decay. */
	public static final long DECAY_MS = 15 * 60_000L;
	/** Nothing survives this long; the log itself prunes at thirty days. */
	public static final long MAX_AGE_MS = 7 * 86_400_000L;

	/** VL to restore after an absence, or {@code 0} when it has aged out. */
	public static int restore(int storedVl, long offlineMs) {
		if (storedVl <= 0) return 0;
		if (offlineMs < 0) return 0;
		if (offlineMs >= MAX_AGE_MS) return 0;
		long decayed = offlineMs / DECAY_MS;
		return (int) Math.max(0, storedVl - decayed);
	}
}
