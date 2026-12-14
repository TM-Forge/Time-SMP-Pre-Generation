package studio.timeandtime.claimmap.antixray;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Pure geometry of the freecam guard's "which chunks are near the eye" test. */
class FreecamGeometryTest {
	private static final Vec3 EYE = new Vec3(0.5, 64.0, 0.5);

	@Test
	void chunkUnderTheEyeIsAlwaysNear() {
		assertTrue(AntiXrayEngine.chunkWithinRadius(EYE, 1, 0, 0));
		assertTrue(AntiXrayEngine.chunkWithinRadius(EYE, 1, -16, -16));
	}

	@Test
	void usesDistanceToChunkBoxNotCentre() {
		// Eye sits at x=0.5; the chunk starting at x=64 is 63.5 blocks away.
		assertTrue(AntiXrayEngine.chunkWithinRadius(EYE, 64, 64, 0));
		assertFalse(AntiXrayEngine.chunkWithinRadius(EYE, 63, 64, 0));
	}

	@Test
	void diagonalGapCountsBothAxes() {
		// Nearest corner of the (64,64) chunk is sqrt(63.5^2 + 63.5^2) ~= 89.8.
		assertFalse(AntiXrayEngine.chunkWithinRadius(EYE, 64, 64, 64));
		assertTrue(AntiXrayEngine.chunkWithinRadius(EYE, 90, 64, 64));
	}
}
