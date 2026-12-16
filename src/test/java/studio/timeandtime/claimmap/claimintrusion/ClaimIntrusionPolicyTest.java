package studio.timeandtime.claimmap.claimintrusion;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * "ในเขตคนอื่นแมงมุมตีคนที่มาไม่เข้า" — the 30s join protection used to cancel
 * every hit everywhere, including inside a claim the player had no access to,
 * so the monsters guarding that claim could not defend it.
 */
class ClaimIntrusionPolicyTest {

	@Test
	void theWildIsUnchanged() {
		assertTrue(ClaimIntrusionPolicy.protectionStillApplies(true, false, false, true, false));
		assertTrue(ClaimIntrusionPolicy.protectionStillApplies(false, true, false, true, false));
	}

	@Test
	void theOwnerKeepsFullProtectionInTheirOwnClaim() {
		assertTrue(ClaimIntrusionPolicy.protectionStillApplies(true, true, true, true, false));
		assertTrue(ClaimIntrusionPolicy.protectionStillApplies(true, true, true, false, true));
	}

	@Test
	void aMonsterMayHitAnIntruder() {
		assertFalse(ClaimIntrusionPolicy.protectionStillApplies(true, true, false, true, false),
				"the claim's spider must be able to defend it");
	}

	@Test
	void anotherPlayerMayHitAnIntruder() {
		assertFalse(ClaimIntrusionPolicy.protectionStillApplies(true, true, false, false, true));
	}

	@Test
	void environmentalDamageIsNotTheClaimsBusiness() {
		assertTrue(ClaimIntrusionPolicy.protectionStillApplies(true, true, false, false, false),
				"fall damage is not an invasion penalty");
	}
}
