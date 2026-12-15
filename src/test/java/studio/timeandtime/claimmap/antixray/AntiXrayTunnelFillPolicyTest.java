package studio.timeandtime.claimmap.antixray;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * "อุดช่องใต้ดินด้วยสโตนปลอม" — small sealed air pockets are sent as stone so a
 * camera flying through rock cannot read the shape of the caves from the gaps
 * around a mined shaft. The rules must never touch real, walkable space.
 */
class AntiXrayTunnelFillPolicyTest {

	@Test
	void aPocketSealedOnAllSixSidesIsFilled() {
		assertTrue(AntiXrayTunnelFillPolicy.shouldFill(true, true, true, true, false, 1, 2));
		assertTrue(AntiXrayTunnelFillPolicy.shouldFill(true, true, true, true, false, 2, 2));
	}

	@Test
	void anOpenCorridorIsLeftAlone() {
		// One direction had no rock within the depth: it is a tunnel or cave.
		assertFalse(AntiXrayTunnelFillPolicy.shouldFill(true, true, true, true, false, -1, 2));
		assertFalse(AntiXrayTunnelFillPolicy.shouldFill(true, true, true, true, false, 3, 2),
				"sealed further than the cap: treat it as open");
	}

	@Test
	void theSwitchTurnsFillingOff() {
		assertFalse(AntiXrayTunnelFillPolicy.shouldFill(false, true, true, true, false, 1, 2));
	}

	@Test
	void airAboveTheSurfaceIsSkyAndIsNeverFilled() {
		assertFalse(AntiXrayTunnelFillPolicy.shouldFill(true, true, false, true, false, 1, 2));
		assertFalse(AntiXrayTunnelFillPolicy.shouldFill(true, true, true, false, false, 1, 2));
	}

	@Test
	void aBlockThePlayerAlreadySawStaysReal() {
		assertFalse(AntiXrayTunnelFillPolicy.shouldFill(true, true, true, true, true, 1, 2));
	}

	@Test
	void fluidsAndNonAirBlocksAreNotFilled() {
		assertFalse(AntiXrayTunnelFillPolicy.shouldFill(true, false, true, true, false, 1, 2));
		assertFalse(AntiXrayTunnelFillPolicy.shouldFill(true, false, true, true, false, -1, 2));
	}

	@Test
	void aChunkWithAPlayerInItIsNeverFilled() {
		assertFalse(AntiXrayTunnelFillPolicy.mayFillChunk(true, true),
				"the body is really there; stone around it would trap the player");
		assertTrue(AntiXrayTunnelFillPolicy.mayFillChunk(true, false));
		assertFalse(AntiXrayTunnelFillPolicy.mayFillChunk(false, false));
	}

	@Test
	void theRayCapDecidesWhatCountsAsSealed() {
		assertTrue(AntiXrayTunnelFillPolicy.depthOfAxis(2, 1) == 1);
		assertTrue(AntiXrayTunnelFillPolicy.depthOfAxis(2, 2) == 2);
		assertTrue(AntiXrayTunnelFillPolicy.depthOfAxis(2, 3) == -1);
		assertTrue(AntiXrayTunnelFillPolicy.depthOfAxis(2, Integer.MAX_VALUE) == -1);
		assertTrue(AntiXrayTunnelFillPolicy.depthOfAxis(0, 1) == -1);
	}
}
