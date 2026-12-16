package studio.timeandtime.claimmap.anticheat;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Guards the placement rules: a held place button is normal, a wall behind a
 * player every tick is not, and bridging (which places ahead, not below) must
 * never read as scaffold.
 */
class PlacementPolicyTest {

	@Test
	void twelvePerSecondIsAllowed() {
		assertFalse(PlacementPolicy.tooFast(12, 0));
	}

	@Test
	void twentyPerSecondIsFastPlace() {
		assertTrue(PlacementPolicy.tooFast(20, 0));
	}

	@Test
	void aStalledLinkGetsSomeRoom() {
		assertFalse(PlacementPolicy.tooFast(14, 400));
		assertTrue(PlacementPolicy.tooFast(20, 400));
	}

	@Test
	void placingDirectlyUnderTheFeetIsUnderFeet() {
		// Args: placed x/y/z, then feet x, feet y - 1, feet z.
		assertTrue(PlacementPolicy.isUnderFeet(10, 63, 10, 10, 63, 10));
		assertFalse(PlacementPolicy.isUnderFeet(10, 63, 11, 10, 63, 10));
	}

	@Test
	void sixUnderFeetPlacementsWithRiseIsScaffold() {
		assertTrue(PlacementPolicy.isScaffold(6, 1.0));
	}

	@Test
	void sixUnderFeetPlacementsWithoutRiseIsJustPaving() {
		assertFalse(PlacementPolicy.isScaffold(6, 0.0));
		assertFalse(PlacementPolicy.isScaffold(3, 1.0));
	}

	@Test
	void aTowerIsFastRise() {
		assertTrue(PlacementPolicy.isTower(3.0, 1_200L));
		assertFalse(PlacementPolicy.isTower(3.0, 5_000L));
		assertFalse(PlacementPolicy.isTower(1.0, 500L));
	}

	@Test
	void anyPlacementNotUnderTheFeetBreaksTheStreak() {
		assertTrue(PlacementPolicy.nextStreak(4, true) == 5);
		assertTrue(PlacementPolicy.nextStreak(4, false) == 0);
	}
}
