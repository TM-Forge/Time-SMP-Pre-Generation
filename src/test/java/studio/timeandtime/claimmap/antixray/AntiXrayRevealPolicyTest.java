package studio.timeandtime.claimmap.antixray;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * "กล่องด้านหน้ากลายเป็นหิน" และ "ขุดแล้วเป็นหินสลับกัน".
 *
 * <p>Strict anti-xray hid <em>every</em> ore and container, including the chest
 * the player was standing in front of, so a box turned into stone in front of
 * them. Containers are only worth hiding when they are sealed inside rock; a
 * chest with open space in front of it is visible to anybody and hides nothing.
 */
class AntiXrayRevealPolicyTest {

	@Test
	void aChestInTheOpenIsNeverTurnedIntoStone() {
		assertFalse(AntiXrayRevealPolicy.shouldHide(true, false, true, false, true, false),
				"strict mode must not hide a visible chest");
		assertFalse(AntiXrayRevealPolicy.shouldHide(false, false, true, false, true, false));
	}

	@Test
	void aChestSealedInRockIsStillHidden() {
		assertTrue(AntiXrayRevealPolicy.shouldHide(true, false, true, true, true, false));
		assertTrue(AntiXrayRevealPolicy.shouldHide(false, false, true, true, true, false));
	}

	@Test
	void hidingChestsCanBeTurnedOffEntirely() {
		assertFalse(AntiXrayRevealPolicy.shouldHide(true, false, true, true, false, false));
	}

	@Test
	void strictHidesExposedOresButSealedModeDoesNot() {
		assertTrue(AntiXrayRevealPolicy.shouldHide(true, true, false, false, true, false),
				"strict: a vein on a cave wall is hidden too");
		assertFalse(AntiXrayRevealPolicy.shouldHide(false, true, false, false, true, false),
				"sealed mode: an exposed vein stays visible");
		assertTrue(AntiXrayRevealPolicy.shouldHide(false, true, false, true, true, false));
	}

	@Test
	void aMinedBlockStaysRevealedForTheTtl() {
		long now = 1_000_000L;
		assertTrue(AntiXrayRevealPolicy.stillRevealed(now, now - 1_000L, 90_000L));
		assertTrue(AntiXrayRevealPolicy.stillRevealed(now, now - 89_999L, 90_000L));
		assertFalse(AntiXrayRevealPolicy.stillRevealed(now, now - 90_000L, 90_000L));
		assertFalse(AntiXrayRevealPolicy.stillRevealed(now, 0L, 90_000L), "never revealed");
	}

	@Test
	void aClockJumpDoesNotHideADugBlockAgain() {
		assertTrue(AntiXrayRevealPolicy.stillRevealed(1_000L, 9_000L, 90_000L));
	}

	@Test
	void theRevealIsNotBroadcastToOtherPlayers() {
		// Broadcasting the true state around a mined block gave every player in
		// range a free x-ray of the ore they did not mine.
		assertFalse(AntiXrayRevealPolicy.broadcastRevealToOthers());
		assertTrue(AntiXrayRevealPolicy.revealRadius() >= 1);
	}
}
