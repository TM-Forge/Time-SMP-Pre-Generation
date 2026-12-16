package studio.timeandtime.claimmap.anticheat;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Timer check is a rate, not a count.
 *
 * <p>Every Timer flag in the server log read the exact same {@code 76 pkt/2s} —
 * at ping 23 ms and at ping 392 ms. That is 38 packets per second, which is a
 * vanilla client splitting one tick into a position and a rotation packet
 * (2 × 20). The old threshold of 75 per two seconds sat one packet under normal
 * behaviour, so it only ever fired on honest players.
 */
class TimerPolicyTest {

	/** A vanilla client: one movement packet per tick. */
	private static final int VANILLA_PPS = 20;
	/** A client that splits position and rotation: two packets per tick. */
	private static final int SPLIT_PPS = 40;

	@Test
	void aVanillaClientIsNeverFlagged() {
		assertFalse(TimerPolicy.overLimit(VANILLA_PPS, 20));
		assertFalse(TimerPolicy.overLimit(VANILLA_PPS, 400));
	}

	/**
	 * The exact case that kicked four different players: 38 pkt/s at 20 ms.
	 * This used to compare 76 against a 75 ceiling.
	 */
	@Test
	void aSplitTickClientIsNotATimer() {
		double rate = TimerPolicy.rate(76, 2_000L);
		assertEquals(38.0, rate, 0.01);
		assertFalse(TimerPolicy.overLimit(rate, 20), "38 pkt/s is two packets per tick, not a timer");
		assertFalse(TimerPolicy.overLimit(rate, 392), "a slow link is no more a timer");
	}

	@Test
	void aClientSendingThreePacketsPerTickIsNotJudgedOnOneSecond() {
		// Position + rotation + the periodic sprint/onGround packet can peak at
		// ~60/s for a moment. Asking for three whole windows (15 s) means such a
		// peak has to be sustained to matter, so one second never decides.
		assertTrue(TimerPolicy.OVER_WINDOWS_TO_FLAG >= 3);
	}

	@Test
	void aGenuineTimerIsCaught() {
		// 1.5x tick rate = 60/s at the ceiling, 2x = 80/s and clearly over.
		assertTrue(TimerPolicy.overLimit(80, 20));
		assertTrue(TimerPolicy.overLimit(120, 150));
	}

	@Test
	void theCeilingLeavesRoomAboveAFullSplitClient() {
		assertTrue(TimerPolicy.MAX_PACKETS_PER_SECOND > SPLIT_PPS * 1.3,
				"a 2-packet client must be far below the ceiling, not next to it");
	}

	@Test
	void aShotWindowIsNotARate() {
		assertEquals(-1.0, TimerPolicy.rate(50, 500L), "half a second is not measurable");
		assertTrue(TimerPolicy.rate(50, TimerPolicy.MIN_WINDOW_MS) > 0);
	}

	@Test
	void oneWindowIsNotEnoughButThreeAre() {
		assertTrue(TimerPolicy.OVER_WINDOWS_TO_FLAG >= 3, "a burst must not flag on its own");
		// Three 5 s windows of 80/s is 20 s of sustained cheating.
		assertTrue(TimerPolicy.OVER_WINDOWS_TO_FLAG * TimerPolicy.WINDOW_MS >= 15_000L);
	}
}
