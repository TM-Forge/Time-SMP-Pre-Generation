package studio.timeandtime.claimmap.anticheat;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/**
 * Guards VL persistence across a reconnect. Leaving and rejoining used to reset
 * the violation level to zero, so the kick threshold was never reachable by
 * anyone willing to log out once.
 */
class VlPersistenceTest {

	@Test
	void aQuickReconnectKeepsTheLevel() {
		assertEquals(19, VlPersistencePolicy.restore(19, 60_000L));
	}

	@Test
	void theLevelDecaysWhileAway() {
		// 30 minutes offline is two decay steps.
		assertEquals(17, VlPersistencePolicy.restore(19, 30 * 60_000L));
	}

	@Test
	void aLongAbsenceClearsIt() {
		assertEquals(0, VlPersistencePolicy.restore(19, 5 * 3_600_000L));
	}

	@Test
	void nothingOlderThanAWeekSurvives() {
		assertEquals(0, VlPersistencePolicy.restore(19, 8 * 86_400_000L));
	}

	@Test
	void aCleanPlayerStaysClean() {
		assertEquals(0, VlPersistencePolicy.restore(0, 0L));
	}

	@Test
	void restoresNeverGoNegative() {
		// Two levels and ten minutes away is less than one decay step.
		assertEquals(2, VlPersistencePolicy.restore(2, 10 * 60_000L));
		assertEquals(1, VlPersistencePolicy.restore(2, 20 * 60_000L));
	}
}
