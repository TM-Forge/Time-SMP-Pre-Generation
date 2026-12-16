package studio.timeandtime.claimmap;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Who may flatten farmland (and therefore break the crops on it). Vanilla lets
 * <em>any</em> entity do it, which is how a wandering mob or another player's
 * pet emptied a claim's field while its owner watched.
 */
class FarmProtectionPolicyTest {

	@Test
	void wildernessKeepsVanillaBehaviour() {
		assertTrue(FarmProtectionPolicy.mayTrample(true, false, false, false), "unclaimed: mobs still trample");
		assertTrue(FarmProtectionPolicy.mayTrample(true, false, true, false), "unclaimed: players still trample");
		assertTrue(FarmProtectionPolicy.mayTrample(false, true, false, false), "non-claimable world is untouched");
	}

	@Test
	void claimsRefuseEveryoneWithoutAccess() {
		assertFalse(FarmProtectionPolicy.mayTrample(true, true, false, false), "a mob cannot flatten a claim");
		assertFalse(FarmProtectionPolicy.mayTrample(true, true, true, false),
				"another player cannot flatten a claim");
	}

	@Test
	void theOwnerAndMembersMayFarm() {
		assertTrue(FarmProtectionPolicy.mayTrample(true, true, true, true), "owner/member keeps vanilla behaviour");
	}
}
