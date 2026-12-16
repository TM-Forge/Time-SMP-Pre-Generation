package studio.timeandtime.claimmap.anticheat;

/**
 * Pure rules for the X-Ray behaviour ratio.
 *
 * <p>The old calculation divided mined rare ore by {@code rare + stone}, so
 * every extra ore raised both halves of the fraction and the ratio climbed on
 * its own: 14/100 = 0.14 became 20/106 = 0.189 without the player's behaviour
 * changing at all. It also kept a fixed 15-minute window that never slid, and
 * re-alerted every minute while the counter stood still.</p>
 *
 * <p>Here the denominator is stone only, so the number means "ores per block of
 * stone", and a minimum sample is required before it says anything: a new
 * player with fourteen diamonds and forty stone is luck, not a client.</p>
 *
 * <p>This check only ever produces an alert. It is a hint for an operator, and
 * a wrong number makes an operator accuse the wrong player — which is why it is
 * worth fixing even though it cannot punish anyone.</p>
 */
public final class XRayRatioPolicy {
	private XRayRatioPolicy() {
	}

	/** Stone mined before the ratio is allowed to mean anything. */
	public static final int MIN_STONE = 40;
	/** Rare ore mined before an alert is even considered. */
	public static final int MIN_RARE = 14;
	/**
	 * Rare ore per stone above which the mining pattern is not explained by
	 * vanilla distribution. Normal tunnelling lands around 0.005-0.02, a lucky
	 * cave-rich area around 0.10, a targeting client 0.20-0.60.
	 */
	public static final double MAX_RATIO = 0.16;
	/** Sliding window the counts are measured over. */
	public static final long WINDOW_MS = 15 * 60_000L;
	/** Minimum gap between two alerts for the same player. */
	public static final long ALERT_COOLDOWN_MS = 5 * 60_000L;

	/** Ores per stone, or {@code 0} when there is not enough stone to divide by. */
	public static double ratio(int rare, int stone) {
		if (stone <= 0) return 0.0;
		return (double) rare / stone;
	}

	/** Whether the counts over the window are worth an operator's attention. */
	public static boolean suspicious(int rare, int stone) {
		if (rare < MIN_RARE) return false;
		if (stone < MIN_STONE) return false;
		return ratio(rare, stone) > MAX_RATIO;
	}

	/** Whether an alert may be sent again for a player who is still suspicious. */
	public static boolean mayAlert(long nowMs, long lastAlertMs) {
		return nowMs - lastAlertMs >= ALERT_COOLDOWN_MS;
	}
}
