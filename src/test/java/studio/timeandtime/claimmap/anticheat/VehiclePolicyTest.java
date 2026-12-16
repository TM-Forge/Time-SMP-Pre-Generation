package studio.timeandtime.claimmap.anticheat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Guards the vehicle ceiling: a boat is measured where nothing else looks. */
class VehiclePolicyTest {

	@Test
	void aBoatAtThirtyBlocksPerSecondIsOverTheCeiling() {
		double limit = VehiclePolicy.limitFor(true, false, 0.0);
		assertTrue(VehiclePolicy.rate(60.0, 2_000L) > limit);
	}

	@Test
	void aNormalBoatIsUnderTheCeiling() {
		double limit = VehiclePolicy.limitFor(true, false, 0.0);
		assertFalse(VehiclePolicy.rate(15.0, 2_000L) > limit);
	}

	@Test
	void aMinecartHasItsOwnCeiling() {
		assertTrue(VehiclePolicy.limitFor(false, true, 0.0) < VehiclePolicy.limitFor(true, false, 0.0));
	}

	@Test
	void aFastHorseRaisesItsOwnLimit() {
		double slow = VehiclePolicy.limitFor(false, false, 0.1);
		double fast = VehiclePolicy.limitFor(false, false, 0.2);
		assertTrue(fast > slow);
	}

	@Test
	void aSingleStepPastFourBlocksIsATeleport() {
		assertTrue(VehiclePolicy.isTeleport(5.0));
		assertFalse(VehiclePolicy.isTeleport(3.9));
	}

	@Test
	void aShortWindowIsNotARateYet() {
		assertEquals(-1.0, VehiclePolicy.rate(10.0, 100L), 1e-9);
	}
}
