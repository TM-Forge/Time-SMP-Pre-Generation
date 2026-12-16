package studio.timeandtime.claimmap.anticheat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Guards the auto-totem / auto-armor windows: they must widen with latency and
 * must never fire on a small health change.
 */
class SwapPolicyTest {

	@Test
	void aTotemInTheReactionWindowIsAutomated() {
		assertTrue(SwapPolicy.isAutoTotem(8.0f, 100L, 40));
	}

	@Test
	void aTotemAfterTheWindowIsAPlayer() {
		assertFalse(SwapPolicy.isAutoTotem(8.0f, 400L, 40));
	}

	@Test
	void aHighPingPlayerGetsAWiderWindow() {
		// 150 + 200/2 = 250 ms, so 220 ms still counts.
		assertTrue(SwapPolicy.isAutoTotem(8.0f, 220L, 200));
		// ...and the same 220 ms on a 40 ms link does not.
		assertFalse(SwapPolicy.isAutoTotem(8.0f, 220L, 40));
	}

	@Test
	void aSmallHealthChangeIsNotAWorthReactingTo() {
		assertFalse(SwapPolicy.isAutoTotem(2.0f, 50L, 40));
	}

	@Test
	void aStaleDamageDropIsNotRelevant() {
		assertFalse(SwapPolicy.isAutoTotem(8.0f, SwapPolicy.DAMAGE_MEMORY_MS + 1L, 40));
	}

	@Test
	void theWindowNeverGoesBelowTheFloor() {
		assertEquals(SwapPolicy.MIN_WINDOW_MS, SwapPolicy.window(10L, 0));
		assertEquals(150L + 500L, SwapPolicy.window(SwapPolicy.TOTEM_WINDOW_MS, 1_000));
	}

	@Test
	void armorNeedsThePatternTwice() {
		assertFalse(SwapPolicy.shouldAlert(1));
		assertTrue(SwapPolicy.shouldAlert(2));
	}

	@Test
	void armorRefillUsesItsOwnWindow() {
		assertTrue(SwapPolicy.isAutoArmor(200L, 40));
		assertFalse(SwapPolicy.isAutoArmor(400L, 40));
	}
}
