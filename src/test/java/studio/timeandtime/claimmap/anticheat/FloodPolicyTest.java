package studio.timeandtime.claimmap.anticheat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Guards the connection-level ceiling: a flood is kicked, never given VL. */
class FloodPolicyTest {

	@Test
	void aNormalClickRateIsUnderTheCeiling() {
		assertFalse(FloodPolicy.overLimit(60));
	}

	@Test
	void aFloodIsOverTheCeiling() {
		assertTrue(FloodPolicy.overLimit(FloodPolicy.MAX_PER_SECOND + 10));
	}

	@Test
	void oneStrikeIsNotEnoughToKick() {
		assertFalse(FloodPolicy.shouldKick(1));
		assertFalse(FloodPolicy.shouldKick(FloodPolicy.STRIKES_TO_KICK - 1));
	}

	@Test
	void threeStrikesKick() {
		assertTrue(FloodPolicy.shouldKick(FloodPolicy.STRIKES_TO_KICK));
	}

	@Test
	void theWindowIsOneSecond() {
		assertEquals(1_000L, FloodPolicy.WINDOW_MS);
	}
}
