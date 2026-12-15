package studio.timeandtime.claimmap.anticheat;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Guards the freecam rules: a hovering body whose client is still alive is a
 * detached camera, while the same picture with a stalled connection, a support
 * under the feet or inside a lag grace is not.
 */
class FreecamPolicyTest {

	@Test
	void aStillSupportedBodyNeverFlags() {
		// Standing on a floor while looking around is every player, all the time.
		assertFalse(FreecamPolicy.isHovering(true, false, false, 0.0, 600, 100, 10));
	}

	@Test
	void hoveringWithoutSupportAndWithALiveClientFlags() {
		assertTrue(FreecamPolicy.isHovering(false, false, false, 0.0, 12, 120, 10));
	}

	@Test
	void aStalledConnectionNeverFlags() {
		// A dead or frozen link stops answering with rotation packets, which is
		// also why it stops moving: not a camera.
		assertFalse(FreecamPolicy.isHovering(false, false, false, 0.0, 300, 60_000, 10));
	}

	@Test
	void flyingWithAKeyboardNeverSendsLookPacketsAndStillFlags() {
		// WASD / controller freecam keeps the body parked and never rotates the
		// view, so liveness must come from any movement packet, not rotation.
		assertTrue(FreecamPolicy.isHovering(false, false, false, 0.0, 30, 120, 10));
		assertTrue(FreecamPolicy.clientAlive(120));
		assertFalse(FreecamPolicy.clientAlive(FreecamPolicy.ROTATION_ALIVE_MS + 1));
	}

	@Test
	void ridingOrSwimmingIsNeverAHover() {
		assertFalse(FreecamPolicy.isHovering(false, true, false, 0.0, 600, 50, 10));
	}

	@Test
	void aLagGraceSuppressesTheVerdict() {
		assertFalse(FreecamPolicy.isHovering(false, false, true, 0.0, 600, 50, 10));
	}

	@Test
	void smallDriftStaysInsideTheHoverBubble() {
		// A freecam nudging the body to defeat a "did not move" test still
		// drifts less than the radius, squared here (0.6^2 = 0.36).
		assertTrue(FreecamPolicy.isHovering(false, false, false, 0.25, 12, 120, 10));
	}

	@Test
	void leavingTheBubbleIsNotAHover() {
		assertFalse(FreecamPolicy.isHovering(false, false, false, 0.37, 12, 120, 10));
		// A body that walked away and stopped is not a camera sitting still.
		assertFalse(FreecamPolicy.isHovering(false, false, false, 9.0, 600, 100, 10));
	}

	@Test
	void hoveringNeedsTheWholeWindow() {
		assertFalse(FreecamPolicy.isHovering(false, false, false, 0.0, 9, 120, 10));
		assertTrue(FreecamPolicy.isHovering(false, false, false, 0.0, 10, 120, 10));
	}

	@Test
	void aBodyStuckInsideABlockIsImpossible() {
		// Vanilla pushes a body out on the tick it enters, so one tick may be a
		// teleport, but four consecutive cannot be.
		assertFalse(FreecamPolicy.isInsideBlock(FreecamPolicy.INSIDE_BLOCK_TICKS - 1));
		assertTrue(FreecamPolicy.isInsideBlock(FreecamPolicy.INSIDE_BLOCK_TICKS));
	}

	@Test
	void claimingTheGroundWithNoSupportIsImpossible() {
		// NoFall and a hovering freecam both send `onGround` while airborne.
		assertFalse(FreecamPolicy.isFalseGround(FreecamPolicy.FALSE_GROUND_TICKS - 1, false));
		assertTrue(FreecamPolicy.isFalseGround(FreecamPolicy.FALSE_GROUND_TICKS, false));
		// With support under the feet the claim is honest, whatever the count.
		assertFalse(FreecamPolicy.isFalseGround(100, true));
	}

	@Test
	void aBodyParkedInAnUnloadedChunkIsImpossible() {
		// Flying a freecam past the load distance leaves the body there; the
		// server never simulates that chunk, so no vanilla client can stay.
		assertFalse(FreecamPolicy.isUnloadedPos(false, FreecamPolicy.UNLOADED_TICKS - 1));
		assertTrue(FreecamPolicy.isUnloadedPos(false, FreecamPolicy.UNLOADED_TICKS));
		// A loaded chunk clears the streak, whatever the counter says.
		assertFalse(FreecamPolicy.isUnloadedPos(true, 1_000));
	}

	@Test
	void reachBeyondTheLimitIsDetached() {
		assertTrue(FreecamPolicy.isDetachedReach(7.5, 5.6, false));
		assertFalse(FreecamPolicy.isDetachedReach(5.0, 5.6, false));
		// A lag grace means the position is stale, so the distance proves nothing.
		assertFalse(FreecamPolicy.isDetachedReach(7.5, 5.6, true));
	}

	/**
	 * The freecam verdict needs a whole block of margin, so an honest player
	 * standing on the block they mined (4-5 blocks with lag) is never a camera.
	 */
	@Test
	void cameraDistanceNeedsAWholeBlockOfMargin() {
		assertTrue(FreecamPolicy.isCameraDetached(7.5, 5.6, false), "the camera flew away");
		assertFalse(FreecamPolicy.isCameraDetached(6.2, 5.6, false), "stale aim is not a freecam");
		assertFalse(FreecamPolicy.isCameraDetached(5.6 + FreecamPolicy.CAMERA_MARGIN_BLOCKS, 5.6, false),
				"exactly one block past the limit is not past it");
		assertFalse(FreecamPolicy.isCameraDetached(7.5, 5.6, true), "grace is never a verdict");
	}

	/**
	 * A body pinned in one spot for minutes while its client keeps talking is
	 * the state a movement-suppressing freecam leaves behind (easy-freecam
	 * keeps the body parked and never sends a position update).
	 */
	@Test
	void aFrozenBodyWithALiveClientIsSuspicious() {
		assertTrue(FreecamPolicy.isFrozenWithLivePackets(false, false, false, 300, 100, 120));
	}

	@Test
	void aFrozenBodyWhoseClientWentQuietIsJustAlone() {
		// No packets at all: disconnected, paused, or a phone in a pocket.
		assertFalse(FreecamPolicy.isFrozenWithLivePackets(false, false, false, 300,
				FreecamPolicy.ROTATION_ALIVE_MS + 1, 120));
	}

	@Test
	void frozenLookNeverBeatsSupportOrGrace() {
		assertFalse(FreecamPolicy.isFrozenWithLivePackets(true, false, false, 300, 100, 120),
				"standing on a floor is not a freecam");
		assertFalse(FreecamPolicy.isFrozenWithLivePackets(false, true, false, 300, 100, 120),
				"a blocked body is not stalled");
		assertFalse(FreecamPolicy.isFrozenWithLivePackets(false, false, true, 300, 100, 120),
				"lag grace is never a verdict");
	}

	@Test
	void frozenLookRespectsItsOwnWindow() {
		assertFalse(FreecamPolicy.isFrozenWithLivePackets(false, false, false, 119, 100, 120));
		assertTrue(FreecamPolicy.isFrozenWithLivePackets(false, false, false, 120, 100, 120));
	}

	@Test
	void frozenLookCanBeTurnedOff() {
		assertFalse(FreecamPolicy.isFrozenWithLivePackets(false, false, false, 9999, 100, 0));
	}
}
