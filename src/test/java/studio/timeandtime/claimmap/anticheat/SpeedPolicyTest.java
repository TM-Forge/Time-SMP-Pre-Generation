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
		assertFalse(rate > SpeedPolicy.maxBlocksPerSecond(53, -1, false));
	}

	@Test
	void aFullisecondOfSprintingIsAllowed() {
		double max = SpeedPolicy.maxBlocksPerSecond(0, -1, false);
		assertFalse(SpeedPolicy.rate(5.6, 1_000L) > max, "vanilla sprint");
		assertFalse(SpeedPolicy.rate(7.0, 1_000L) > max, "sprint-jumping");
	}

	@Test
	void sustainedCheatSpeedIsCaught() {
		double max = SpeedPolicy.maxBlocksPerSecond(53, -1, false);
		assertTrue(SpeedPolicy.rate(31.0, 1_000L) > max, "31 b/s is obviously not survival");
		assertTrue(SpeedPolicy.rate(12.0, 1_000L) > max, "a 2x speed hack is caught");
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
		assertTrue(SpeedPolicy.rate(31.0, 1_000L) > widest);
	}
}
