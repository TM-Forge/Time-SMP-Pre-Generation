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
 *   <li>it hangs in the air with nothing under it and never falls
 *       ({@link #isHovering}); a detached camera keeps the body parked while
 *       the player flies, and the client may not rotate at all — a keyboard or
 *       gamepad user flies with the sticks, not the mouse ({@link #isHovering});</li>
 *   <li>it is <em>inside</em> a block that has collision — vanilla physics
 *       pushes a body out on the next tick ({@link #isInsideBlock});</li>
 *   <li>it reports it is standing on the ground while there is nothing within
 *       reach of its feet ({@link #isFalseGround});</li>
 *   <li>it sits in a chunk the server never sent — a freecam flying past the
 *       loaded chunks parks the body where vanilla clients never stay
 *       ({@link #isUnloadedPos}).</li>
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
	/**
	 * Consecutive ticks inside a solid block before that state is impossible.
	 *
	 * <p>Twelve ticks (0.6 s), not four. In a server log every player on the
	 * server tripped this within minutes — "inside for 4 ticks ping=20ms" —
	 * because a body clipping the narrow part of a shape while climbing
	 * scaffolding, stepping onto a fence or squeezing past a fence gate really
	 * is inside a collision box for a few ticks and vanilla pushes it out.
	 * A freecam parked in rock stays for whole seconds, so the longer window
	 * loses nothing that matters.
	 */
	public static final int INSIDE_BLOCK_TICKS = 12;
	/** Consecutive ticks of `onGround` with no ground before it is impossible. */
	public static final int FALSE_GROUND_TICKS = 12;
	/**
	 * Consecutive ticks a body may stay in a chunk the server never sent before
	 * the position is impossible. Vanilla physics needs a loaded chunk, so a
	 * body that stays there is a camera the client moved instead.
	 */
	public static final int UNLOADED_TICKS = 10;

	/**
	 * A detached camera hovering: the body has not left a small bubble for
	 * {@code hoverSeconds}, has no block, fluid or entity holding it up, and
	 * the client has not gone silent (a stalled or dead connection stops
	 * answering).
	 *
	 * <p>{@code hoverSeconds} is measured from the moment the body froze instead
	 * of the whole streak being motionless: a freecam drifts a centimetre per
	 * tick to dodge a "did not move at all" test, and {@link #HOVER_RADIUS}
	 * still counts that as one spot.</p>
	 *
	 * <p>The client does <em>not</em> have to rotate while hovering. A freecam
	 * moved with WASD or a controller never sends a new look packet, so a
	 * rotation requirement let every keyboard flyer through; the fall-off-the-
	 * world test below is what keeps a dead connection from being flagged.</p>
	 */
	public static boolean isHovering(boolean supported, boolean blocked, boolean inGrace,
			double drift, long frozenSeconds, long rotationAgeMs, int hoverSeconds) {
		if (supported || blocked || inGrace) return false;
		if (drift > HOVER_RADIUS * HOVER_RADIUS) return false;
		if (frozenSeconds < hoverSeconds) return false;
		return clientAlive(rotationAgeMs);
	}

	/**
	 * A body that keeps sending packets but never changes position is still a
	 * live client; only a connection that has gone quiet for longer than
	 * {@link #ROTATION_ALIVE_MS} counts as dead.
	 */
	public static boolean clientAlive(long rotationAgeMs) {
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
	 * The body sits in a chunk the server never sent. The server only simulates
	 * loaded chunks, so a vanilla client cannot end up there and stay: the real
	 * player would fall and the position would snap back. A camera that flies
	 * past the load distance leaves the body exactly there, which is what this
	 * catches — the case the old `hasChunkAt` early-return used to skip.
	 */
	public static boolean isUnloadedPos(boolean chunkLoaded, int ticksUnloaded) {
		return !chunkLoaded && ticksUnloaded >= UNLOADED_TICKS;
	}

	/**
	 * Whether an interaction was made from far outside the body's reach — the
	 * camera was elsewhere. `dist` is eye-to-target, `limit` the check's own
	 * reach (which already carries the ping allowance).
	 */
	public static boolean isDetachedReach(double dist, double limit, boolean inGrace) {
		return !inGrace && dist > limit;
	}

	/**
	 * The stronger form used for the freecam verdict: the target sits a whole
	 * block past even the generous, ping-aware reach. A vanilla client standing
	 * on the block it mined is at 4-5 blocks with lag; a camera parked elsewhere
	 * is one or more blocks further, which no ordinary desync produces inside
	 * the desync ceiling. This is what separates "my aim was stale" (ignored)
	 * from "the camera is not where the body is" (flagged).
	 */
	public static boolean isCameraDetached(double dist, double limit, boolean inGrace) {
		return !inGrace && dist > limit + CAMERA_MARGIN_BLOCKS;
	}

	/** How far past the reach limit counts as "the camera is elsewhere". */
	public static final double CAMERA_MARGIN_BLOCKS = 1.0;

	/**
	 * A body that has not moved for a long time but whose client is still
	 * sending look packets.
	 *
	 * <p>This is the fingerprint of a freecam that suppresses movement: the
	 * camera flies, but the body is pinned where it took off. Vanilla play
	 * never leaves the body at one coordinate for minutes while the view keeps
	 * turning — walking, mining, swimming and even standing still to look
	 * around all move the body (breathing, water, an ice slide, knockback).
	 *
	 * <p>Deliberately slower than the hover window and never used on its own to
	 * kick: it is one more low-weight signal, because a player who parks their
	 * camera while a farm runs legitimately produces the same body state.
	 */
	public static boolean isFrozenWithLivePackets(boolean supported, boolean blocked, boolean inGrace,
			long frozenSeconds, long rotationAgeMs, int frozenLookSeconds) {
		if (supported || blocked || inGrace) return false;
		if (frozenLookSeconds < 30) return false;
		if (frozenSeconds < frozenLookSeconds) return false;
		return clientAlive(rotationAgeMs);
	}
}
