package studio.timeandtime.claimmap;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Decisions behind the boat/mount claim guard (see {@link ClaimRideGuard}). */
class ClaimRidePolicyTest {

	@Test
	void guardsVehiclesOwnedOrSaddledMounts() {
		assertTrue(ClaimRidePolicy.isGuarded(true, false, false), "boat/minecart");
		assertTrue(ClaimRidePolicy.isGuarded(false, true, false), "tamed mount");
		assertTrue(ClaimRidePolicy.isGuarded(false, false, true), "saddled mount");
		assertFalse(ClaimRidePolicy.isGuarded(false, false, false), "plain entity");
	}

	@Test
	void ejectsRiderOnlyInsideAForeignClaim() {
		assertTrue(ClaimRidePolicy.shouldEjectRidden(true, true, false), "foreign claim, no access");
		assertFalse(ClaimRidePolicy.shouldEjectRidden(true, true, true), "own/member claim");
		assertFalse(ClaimRidePolicy.shouldEjectRidden(true, false, false), "wilderness");
		assertFalse(ClaimRidePolicy.shouldEjectRidden(false, true, false), "non-claimable world");
	}

	@Test
	void sweepLeavesUnknownOwnersAlone() {
		assertTrue(ClaimRidePolicy.shouldSweepEject(true, true, true, false), "known owner without access");
		assertFalse(ClaimRidePolicy.shouldSweepEject(true, true, true, true), "known owner with access");
		assertFalse(ClaimRidePolicy.shouldSweepEject(true, true, false, false), "unknown owner is kept");
		assertFalse(ClaimRidePolicy.shouldSweepEject(true, false, true, false), "wilderness");
		assertFalse(ClaimRidePolicy.shouldSweepEject(false, true, true, false), "non-claimable world");
	}
}
