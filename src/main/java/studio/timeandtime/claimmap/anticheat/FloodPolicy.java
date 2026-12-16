package studio.timeandtime.claimmap.anticheat;

/**
 * Pure rules for the connection-level packet ceiling.
 *
 * <p>The Timer check only sees {@code handleMovePlayer}. Every other play
 * packet — interact, use-item, container clicks, slot changes — had no ceiling
 * at all, so a client could keep the server thread busy with clicks it never
 * had to earn. That is a denial-of-service shape rather than a cheat, so the
 * verdict below leads to a plain kick and never to VL: a kick says "stop
 * sending this", VL says "you are cheating".</p>
 */
public final class FloodPolicy {
	private FloodPolicy() {
	}

	/** Non-movement packets allowed inside {@link #WINDOW_MS}. */
	public static final int MAX_PER_SECOND = 120;
	public static final long WINDOW_MS = 1_000L;
	/** Windows that must be over the ceiling before the kick. */
	public static final int STRIKES_TO_KICK = 3;

	/** True when one window went over the ceiling. */
	public static boolean overLimit(int packetsInWindow) {
		return packetsInWindow > MAX_PER_SECOND;
	}

	/** True when enough consecutive over-limit windows have been seen. */
	public static boolean shouldKick(int strikes) {
		return strikes >= STRIKES_TO_KICK;
	}
}
