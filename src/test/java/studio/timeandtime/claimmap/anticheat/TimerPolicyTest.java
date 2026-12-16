package studio.timeandtime.claimmap.anticheat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Guards the timer ceiling. The old rule sat one packet under normal behaviour
 * (every flag in the server log read exactly 76 pkt/2s), so the tests below
 * pin the honest split-packet client at 40 pkt/s well below every ceiling.
 */
class TimerPolicyTest {

	@Test
	void aSplitPacketClientIsNeverOverTheCeiling() {
		assertFalse(TimerPolicy.rateOverCeiling(40.0, 20, 0.0));
		assertFalse(TimerPolicy.rateOverCeiling(55.0, 20, 0.0));
	}

	@Test
	void aTwoTimesTimerIsOverTheCeiling() {
		assertTrue(TimerPolicy.rateOverCeiling(80.0, 20, 40.0));
	}

	@Test
	void aMeasuredBaselineCanRaiseTheCeiling() {
		// A client that honestly sends 45 pkt/s is not a timer: 45 * 1.5 > 60.
		assertEquals(67.5, TimerPolicy.ceiling(45.0), 1e-9);
		assertFalse(TimerPolicy.rateOverCeiling(65.0, 20, 45.0));
	}

	@Test
	void theBaselineCannotLiftTheCeilingPastTheConstant() {
		// Learned baselines are capped at the fixed ceiling, so a client that is
		// fast from the first minute cannot raise its own limit.
		assertEquals(TimerPolicy.MAX_LEARNED_CEILING, TimerPolicy.ceiling(200.0), 1e-9);
	}

	@Test
	void theCeilingNeverDropsBelowTheConstant() {
		assertEquals(TimerPolicy.MAX_PACKETS_PER_SECOND, TimerPolicy.ceiling(0.0), 1e-9);
		assertEquals(TimerPolicy.MAX_PACKETS_PER_SECOND, TimerPolicy.ceiling(10.0), 1e-9);
	}

	@Test
	void aShortWindowIsNotARateYet() {
		assertEquals(-1.0, TimerPolicy.rate(30, 1_000L), 1e-9);
		assertEquals(40.0, TimerPolicy.rate(200, 5_000L), 1e-9);
	}

	@Test
	void learningStopsOnceLocked() {
		double learned = TimerPolicy.learnBaseline(40.0, 60.0, false);
		assertTrue(learned >= 40.0);
		assertEquals(40.0, TimerPolicy.learnBaseline(40.0, 200.0, true), 1e-9);
	}

	@Test
	void aSlowWindowCannotDragTheBaselineDown() {
		double learned = TimerPolicy.learnBaseline(40.0, 5.0, false);
		assertTrue(learned >= 40.0);
	}
}
