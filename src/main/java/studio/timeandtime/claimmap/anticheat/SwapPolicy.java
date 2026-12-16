package studio.timeandtime.claimmap.anticheat;

/**
 * Pure rules for auto-totem and auto-armor detection.
 *
 * <p>Container clicks and offhand slot changes were never inspected, so a
 * client could swap a totem into the offhand the instant its health dropped
 * without touching the keyboard. Human players do this too — and quickly — so
 * the rule is not "swapping is fast" but "the swap landed faster than the
 * player could have seen the reason for it".</p>
 *
 * <p>The comparison is always against the ping-scaled window: what the server
 * observes is at least half a round trip later than what the client knew, and
 * a high-ping player must not be flagged for a delay the network caused.</p>
 */
public final class SwapPolicy {
	private SwapPolicy() {
	}

	/** Health drop (half-hearts) that makes a swap worth reacting to. */
	public static final float TOTEM_TRIGGER_DROP = 6.0f;
	/** Base reaction window for a totem swap after damage (ms). */
	public static final long TOTEM_WINDOW_MS = 150L;
	/** Base window for replacing a broken armor piece (ms). */
	public static final long ARMOR_WINDOW_MS = 250L;
	/** Lower bound so a very low ping does not make the window impossible. */
	public static final long MIN_WINDOW_MS = 80L;
	/** How long a health drop stays relevant for the totem rule (ms). */
	public static final long DAMAGE_MEMORY_MS = 500L;
	/** Times the pattern must repeat before ops are told (monitor only). */
	public static final int STREAK_TO_ALERT = 2;

	/** The reaction window widened for latency: half the round trip. */
	public static long window(long baseMs, int pingMs) {
		return Math.max(MIN_WINDOW_MS, baseMs + pingMs / 2L);
	}

	/**
	 * True when a totem reached the offhand sooner than the player could have
	 * reacted to the damage that made it worth doing.
	 */
	public static boolean isAutoTotem(float healthDrop, long sinceDamageMs, int pingMs) {
		if (healthDrop < TOTEM_TRIGGER_DROP) return false;
		if (sinceDamageMs < 0) return false;
		if (sinceDamageMs > DAMAGE_MEMORY_MS) return false;
		return sinceDamageMs < window(TOTEM_WINDOW_MS, pingMs);
	}

	/** True when an emptied armor slot was refilled inside the reaction window. */
	public static boolean isAutoArmor(long sinceArmorLossMs, int pingMs) {
		if (sinceArmorLossMs < 0) return false;
		return sinceArmorLossMs < window(ARMOR_WINDOW_MS, pingMs);
	}

	/** True when enough repeats have accumulated to tell an op. */
	public static boolean shouldAlert(int streak) {
		return streak >= STREAK_TO_ALERT;
	}
}
