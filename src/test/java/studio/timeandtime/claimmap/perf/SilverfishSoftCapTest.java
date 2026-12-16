package studio.timeandtime.claimmap.perf;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The soft cap is only a few lines of arithmetic, but it decides whether a farm
 * is fun or dead, so every band boundary is pinned here.
 */
class SilverfishSoftCapTest {

	private static final int SOFT = 48;
	private static final int HARD = 64;

	private static double chance(int near) {
		return SilverfishSoftCap.spawnChance(near, 0L, SOFT, HARD, 0);
	}

	@Test
	void belowTheSoftCapEverySpawnIsAllowed() {
		for (int near = 0; near < SOFT; near++) {
			assertEquals(1.0, chance(near), "spawns must be untouched at " + near);
		}
	}

	@Test
	void theThrottleStartsJustAboveTheSoftCap() {
		assertEquals(1.0, chance(SOFT), "the soft cap itself is still full speed");
		assertTrue(chance(SOFT + 1) < 1.0, "one silverfish past the cap must already slow down");
		double previous = chance(SOFT + 1);
		for (int near = SOFT + 2; near < HARD; near++) {
			double current = chance(near);
			assertTrue(current < previous,
					"chance must fall monotonically: " + near + " gave " + current + " after " + previous);
			previous = current;
		}
	}

	@Test
	void atAndAboveTheHardCapNothingSpawns() {
		assertEquals(0.0, chance(HARD));
		assertEquals(0.0, chance(HARD + 50));
	}

	@Test
	void aSlowServerThrottlesEvenAnEmptyFarm() {
		double calm = SilverfishSoftCap.spawnChance(0, 20L, SOFT, HARD, 45);
		double slow = SilverfishSoftCap.spawnChance(0, 60L, SOFT, HARD, 45);
		assertEquals(1.0, calm, "a healthy server leaves spawns alone");
		assertTrue(slow < 1.0 && slow > 0.0, "a slow server slows spawns but never freezes them: " + slow);
	}

	@Test
	void aSlowServerNeverBecomesAStopBeforeTheHardCap() {
		double slow = SilverfishSoftCap.spawnChance(SOFT - 1, 500L, SOFT, HARD, 45);
		assertTrue(slow > 0.0, "server load alone must not stop the farm entirely: " + slow);
	}

	@Test
	void msptLimitZeroDisablesTheServerRule() {
		assertEquals(1.0, SilverfishSoftCap.spawnChance(0, 10_000L, SOFT, HARD, 0));
	}

	@Test
	void aHardCapAtOrBelowTheSoftCapIsPushedUpInsteadOfDisablingTheRule() {
		// Misconfiguration must not open the door: hard <= soft becomes soft + 1,
		// so the farm can still grow to the soft cap but no further.
		assertEquals(1.0, SilverfishSoftCap.spawnChance(10, 0L, 10, 5, 0));
		assertEquals(0.0, SilverfishSoftCap.spawnChance(11, 0L, 10, 5, 0));
	}
}
