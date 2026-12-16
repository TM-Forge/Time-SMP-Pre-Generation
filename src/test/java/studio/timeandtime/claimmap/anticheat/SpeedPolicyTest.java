package studio.timeandtime.claimmap.anticheat;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Speed is judged as a rate over a full second (see {@link SpeedPolicy}), which
 * is what keeps a batching client from being read as a cheater: two ticks of
 * walking in one packet doubles the distance AND the elapsed time, so the rate
 * stays flat.
 */
class SpeedPolicyTest {

	@Test
	void batchingDoesNotInflateTheRate() {
		// 1.56 blocks reported in one packet after ~280 ms of batching is 5.57 b/s,
		// well under the cap for a 53 ms client — the old per-packet check read the
		// same 1.56 against 1.21 and flagged it.
		double rate = SpeedPolicy.rate(1.56, 280L);
		assertTrue(rate > 5.0 && rate < 6.0, "batched delta is still normal speed");
		assertFalse(SpeedPolicy.overLimit(rate, SpeedPolicy.maxBlocksPerSecond(53, -1, false)));
	}

	@Test
	void aFullisecondOfSprintingIsAllowed() {
		double max = SpeedPolicy.maxBlocksPerSecond(0, -1, false);
		assertFalse(SpeedPolicy.overLimit(SpeedPolicy.rate(5.6, 1_000L), max), "vanilla sprint");
		assertFalse(SpeedPolicy.overLimit(SpeedPolicy.rate(7.0, 1_000L), max), "sprint-jumping");
	}

	/**
	 * The kick that started this: 7.6 b/s above a 7.3 cap. A phone that stalled
	 * and then dumped its packets lands inside these few tens of percent, so it
	 * must not count as cheating.
	 */
	@Test
	void aStalledPhoneBurstIsNotACheat() {
		double max = SpeedPolicy.maxBlocksPerSecond(66, -1, false);
		assertFalse(SpeedPolicy.overLimit(7.6, max), "the 7.6 / 7.3 kick");
		assertFalse(SpeedPolicy.overLimit(8.8, SpeedPolicy.maxBlocksPerSecond(471, -1, false)),
				"the 8.8 / 7.8 kick at 471 ms");
	}

	/**
	 * A burst big enough to cross the tolerance is still only one window; the
	 * flag needs {@link SpeedPolicy#OVER_WINDOWS_TO_FLAG} of them in a row, so a
	 * single dump after a stall is cancelled from the count, not kicked for.
	 */
	@Test
	void oneLoudWindowIsNotEnoughToKick() {
		double max = SpeedPolicy.maxBlocksPerSecond(147, -1, false);
		assertTrue(SpeedPolicy.overLimit(12.5, max), "12.5 b/s over 2s does cross");
		assertTrue(SpeedPolicy.OVER_WINDOWS_TO_FLAG >= 3, "…but it takes three windows");
	}

	@Test
	void sustainedCheatSpeedIsCaught() {
		double max = SpeedPolicy.maxBlocksPerSecond(53, -1, false);
		assertTrue(SpeedPolicy.overLimit(SpeedPolicy.rate(31.0, 1_000L), max), "31 b/s is obviously not survival");
		assertTrue(SpeedPolicy.overLimit(SpeedPolicy.rate(12.0, 1_000L), max), "a 2x speed hack is caught");
	}

	@Test
	void shortWindowsAreNotJudged() {
		assertEquals(-1.0, SpeedPolicy.rate(0.5, 50L), 1e-9);
		assertEquals(-1.0, SpeedPolicy.rate(0.5, SpeedPolicy.MIN_WINDOW_MS - 1), 1e-9);
		assertTrue(SpeedPolicy.rate(0.5, SpeedPolicy.MIN_WINDOW_MS) >= 0.0);
	}

	@Test
	void pingAndPotionRaiseTheCapButStayBounded() {
		double base = SpeedPolicy.maxBlocksPerSecond(0, -1, false);
		assertTrue(SpeedPolicy.maxBlocksPerSecond(400, -1, false) > base, "ping allowance");
		assertTrue(SpeedPolicy.maxBlocksPerSecond(0, 1, false) > base, "Speed II");
		assertTrue(SpeedPolicy.maxBlocksPerSecond(0, -1, true) > base, "ice/soul sand");
		// A 2x speed hack must still be flagged at the widest legitimate cap.
		double widest = SpeedPolicy.maxBlocksPerSecond(1_000, 2, true);
		assertTrue(SpeedPolicy.overLimit(SpeedPolicy.rate(31.0, 1_000L), widest));
	}

	/**
	 * One bad window is a burst; four in a row is a cheat. Four, not three:
	 * a player chaining sprint-jumps trips two or three windows while they land
	 * and re-jump, and that must not add up to a flag.
	 */
	@Test
	void onlySustainedExcessFlags() {
		assertEquals(4, SpeedPolicy.OVER_WINDOWS_TO_FLAG);
	}
}
