package studio.timeandtime.claimmap;

/**
 * Pure rules for undoing a blocked dimension change.
 *
 * <p>On 2026-12-15 the server died with a {@code StackOverflowError}: a blocked
 * Nether portal bounced the player back with {@code teleportTo} from inside
 * {@code AFTER_PLAYER_CHANGE_LEVEL}, its own {@code teleport} fired the event
 * again, and {@code teleportSpectators} recursed until the thread stack ran out
 * (crash report {@code crash-2026-12-15_21.34.14-server.txt}). Nothing in the
 * bounce could stop it because every frame looked identical.
 *
 * <p>The guard is therefore a plain yes/no question with no world state, so it
 * can be unit-tested: <em>is this bounce allowed to start now?</em> A bounce
 * that is already running always wins, and a stale marker (the task never ran,
 * the player left) expires instead of blocking that player for the rest of the
 * session.
 */
public final class PortalBouncePolicy {

	/** How long one bounce may take before the guard is considered stale. */
	public static final long BOUNCE_TTL_MS = 5_000L;

	private PortalBouncePolicy() {
	}

	/**
	 * Whether a bounce may be queued for a player whose previous bounce started
	 * at {@code previousMs} (or {@code null} when there was none).
	 *
	 * @param nowMs       current wall clock in millis
	 * @param previousMs  when the last bounce for this player started, or null
	 * @param ttlMs       how long a bounce is allowed to hold the guard
	 */
	public static boolean mayStartBounce(long nowMs, Long previousMs, long ttlMs) {
		if (previousMs == null) return true;
		// A clock that jumped backwards must not pin the guard forever either.
		long elapsed = nowMs - previousMs;
		return elapsed >= Math.max(1L, ttlMs) || elapsed < 0;
	}

	/**
	 * Where the bounce should send the player: back to the level they came from.
	 *
	 * <p>{@code origin} is null when vanilla could not report a source level
	 * (a login or a command-driven change). Thinking a dimension is closed and
	 * having nowhere to go must never leave the player stranded in it, so the
	 * overworld is the fallback. Returning {@code true} means "use the origin".
	 */
	public static boolean useOrigin(boolean hasOrigin, boolean originDiffersFromDestination) {
		return hasOrigin && originDiffersFromDestination;
	}

	/**
	 * Whether the player is still in the level the bounce would send them to.
	 * A bounce that would not move anybody is pointless and, worse, would
	 * re-enter the teleport path for nothing.
	 */
	public static boolean needsMoving(boolean alreadyInTargetLevel) {
		return !alreadyInTargetLevel;
	}
}
