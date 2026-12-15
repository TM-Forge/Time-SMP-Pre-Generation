package studio.timeandtime.claimmap.anticheat;

/**
 * Pure rules for the freecam checks.
 *
 * <p>Freecam keeps the player's body where it stands while the camera flies
 * somewhere else. The wire only ever carries the body, so nothing the client
 * <em>sends</em> says "my camera is out there". What the body does say is a set
 * of states a vanilla client can never hold for more than a tick:</p>
 *
 * <ul>
 *   <li>it hangs in the air with nothing under it, never falls, and the client
 *       still answers with fresh look packets ({@link #isHovering});</li>
 *   <li>it is <em>inside</em> a block that has collision — vanilla physics
 *       pushes a body out on the next tick ({@link #isInsideBlock});</li>
 *   <li>it reports it is standing on the ground while there is nothing within
 *       reach of its feet ({@link #isFalseGround}).</li>
 * </ul>
 *
 * <p>Each rule needs the state to persist for a while so lag, a knockback burst
 * or a chunk that has not loaded yet never reaches a flag.</p>
 */
public final class FreecamPolicy {
	private FreecamPolicy() {
	}

	/** How far above the take-off point a hover may wander and still count (blocks). */
	public static final double HOVER_RADIUS = 0.6;
	/** Milliseconds a look packet keeps the client counted as "alive". */
	public static final long ROTATION_ALIVE_MS = 3_000L;
	/** Consecutive ticks inside a solid block before that state is impossible. */
	public static final int INSIDE_BLOCK_TICKS = 4;
	/** Consecutive ticks of `onGround` with no ground before it is impossible. */
	public static final int FALSE_GROUND_TICKS = 8;

	/**
	 * A detached camera hovering: the body has not left a small bubble for
	 * {@code hoverSeconds}, has no block, fluid or entity holding it up, and
	 * the client still sends rotation (a stalled or dead connection stops).
	 *
	 * <p>`hoverSeconds` is measured from the moment the body froze instead of
	 * the whole streak being motionless: a freecam drifts a centimetre per tick
	 * to dodge a "did not move at all" test, and {@link #HOVER_RADIUS} still
	 * counts that as one spot.</p>
	 */
	public static boolean isHovering(boolean supported, boolean blocked, boolean inGrace,
			double drift, long frozenSeconds, long rotationAgeMs, int hoverSeconds) {
		if (supported || blocked || inGrace) return false;
		if (drift > HOVER_RADIUS * HOVER_RADIUS) return false;
		if (frozenSeconds < hoverSeconds) return false;
		return rotationAgeMs <= ROTATION_ALIVE_MS;
	}

	/**
	 * The body is inside a full collision block. Vanilla moves a body out of one
	 * on the tick it enters, so a body that stays is either being pushed by a
	 * hack or its position is not the one the camera has.
	 */
	public static boolean isInsideBlock(int ticksInside) {
		return ticksInside >= INSIDE_BLOCK_TICKS;
	}

	/**
	 * The client claims `onGround` while the server finds no support under it:
	 * the classic NoFall/Fly tell, which a freecam produces while its body hangs.
	 */
	public static boolean isFalseGround(int ticksFalseGround, boolean supported) {
		return !supported && ticksFalseGround >= FALSE_GROUND_TICKS;
	}

	/**
	 * Whether an interaction was made from far outside the body's reach — the
	 * camera was elsewhere. `dist` is eye-to-target, `limit` the check's own
	 * reach (which already carries the ping allowance).
	 */
	public static boolean isDetachedReach(double dist, double limit, boolean inGrace) {
		return !inGrace && dist > limit;
	}
}
