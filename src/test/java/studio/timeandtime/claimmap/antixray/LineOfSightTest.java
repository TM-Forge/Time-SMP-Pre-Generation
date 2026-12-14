package studio.timeandtime.claimmap.antixray;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Pure voxel ray-march used by the freecam guard's visibility test. */
class LineOfSightTest {

	private static AntiXrayEngine.VoxelOpaque blocker(Set<String> cells) {
		return (x, y, z) -> cells.contains(x + "," + y + "," + z);
	}

	private static Set<String> blocks(String... cells) {
		return new HashSet<>(Set.of(cells));
	}

	@Test
	void openAirIsVisible() {
		assertTrue(AntiXrayEngine.lineOfSight(0.5, 0.5, 0.5, 5, 0, 0, blocker(blocks())));
	}

	@Test
	void solidWallBlocksTheRay() {
		assertFalse(AntiXrayEngine.lineOfSight(0.5, 0.5, 0.5, 5, 0, 0, blocker(blocks("3,0,0"))));
	}

	@Test
	void targetCellIsNotTested() {
		// An opaque target (an exposed ore) is still visible; only the path matters.
		assertTrue(AntiXrayEngine.lineOfSight(0.5, 0.5, 0.5, 5, 0, 0, blocker(blocks("5,0,0"))));
	}

	@Test
	void diagonalStepIsBlockedOnTheDiagonal() {
		assertFalse(AntiXrayEngine.lineOfSight(0.5, 0.5, 0.5, 3, 3, 3, blocker(blocks("1,1,1"))));
		assertTrue(AntiXrayEngine.lineOfSight(0.5, 0.5, 0.5, 3, 3, 3, blocker(blocks("0,1,1"))));
	}

	@Test
	void sameCellIsAlwaysVisible() {
		assertTrue(AntiXrayEngine.lineOfSight(2.5, 3.5, 4.5, 2, 3, 4, blocker(blocks("2,3,4"))));
	}

	@Test
	void neighbourIsVisibleUnlessItItselfBlocks() {
		// Target is the neighbour; the target cell is never tested, so it is visible.
		assertTrue(AntiXrayEngine.lineOfSight(0.5, 0.5, 0.5, 1, 0, 0, blocker(blocks("1,0,0"))));
	}
}
