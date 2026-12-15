package studio.timeandtime.claimmap.anticheat;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Fly check must never accuse a player who is held up by something that is
 * not a block collision (water surface, bubble column, powder snow, a boat) or
 * who is still inside a launch/riptide arc.
 */
class AirSupportPolicyTest {
	private static final double NONE = Double.NEGATIVE_INFINITY;

	@Test
	void waterSurfaceJustBelowTheFeetCounts() {
		// Treading water: the surface sits a few centimetres under the feet.
		assertTrue(AirSupportPolicy.fluidUnderFeet(64.02, 64.0));
	}

	@Test
	void shallowWaterJustOverTheFeetCounts() {
		// Ankle-deep water: surface a hair above the feet, just outside the
		// swimming threshold, so it must count via the fluid probe.
		assertTrue(AirSupportPolicy.fluidUnderFeet(63.98, 64.0));
	}

	@Test
	void deepSubmersionIsLeftToTheSwimmingFlag() {
		// Half a block under the surface is unambiguous swimming and is skipped
		// by skipPhysics (isInWater) long before the fluid probe runs.
		assertFalse(AirSupportPolicy.fluidUnderFeet(63.5, 64.0));
	}

	@Test
	void deepDropIsNotSupport() {
		// Three blocks above a lake is a real fall, not support.
		assertFalse(AirSupportPolicy.fluidUnderFeet(67.0, 64.0));
	}

	@Test
	void dryColumnsAreNotSupport() {
		assertFalse(AirSupportPolicy.fluidUnderFeet(64.0, NONE, NONE, NONE, NONE));
	}

	@Test
	void oneWetCornerIsEnough() {
		assertTrue(AirSupportPolicy.fluidUnderFeet(64.0, NONE, NONE, 63.9, NONE));
	}

	@Test
	void netRiseDecidesFlight() {
		assertFalse(AirSupportPolicy.hasRisen(64.0, 64.1));
		assertFalse(AirSupportPolicy.hasRisen(64.0, 65.9));
		assertTrue(AirSupportPolicy.hasRisen(64.0, 66.0));
		assertFalse(AirSupportPolicy.hasRisen(Double.NaN, 66.0));
	}

	@Test
	void buoyantDriftIsNotFlight() {
		// The reported false positive: 27 air ticks, dy=+0.05, no real altitude.
		assertFalse(AirSupportPolicy.isFlying(true, false, true, 64.0, 64.15, 27));
	}

	@Test
	void supportedPlayerIsNeverFlying() {
		assertFalse(AirSupportPolicy.isFlying(true, true, true, 64.0, 80.0, 200));
	}

	@Test
	void climbingCheatIsFlight() {
		assertTrue(AirSupportPolicy.isFlying(true, false, true, 64.0, 70.0, 30));
	}

	@Test
	void longStationaryHoverIsFlight() {
		assertTrue(AirSupportPolicy.isFlying(true, false, true, 64.0, 64.05, AirSupportPolicy.LONG_HOVER_TICKS));
		assertFalse(AirSupportPolicy.isFlying(true, false, true, 64.0, 64.05,
				AirSupportPolicy.LONG_HOVER_TICKS - 1));
	}

	@Test
	void shortStreakIsNeverFlight() {
		assertFalse(AirSupportPolicy.isFlying(false, false, true, 64.0, 90.0, 25));
	}
}
