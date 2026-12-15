package studio.timeandtime.claimmap.anticheat;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/**
 * Guards the false-kick fix: a client desync burst that trips several checks in
 * the same 50 ms must not stack to kickVL, while a sustained cheat still does.
 */
class AntiCheatVlBudgetTest {

	@Test
	void firstFlagInAWindowKeepsFullWeight() {
		assertEquals(6, AntiCheatManager.vlGain(6, 0));
		assertEquals(10, AntiCheatManager.vlGain(10, 0));
	}

	@Test
	void laterFlagsInTheSameSecondAreClamped() {
		assertEquals(2, AntiCheatManager.vlGain(6, 6));
		assertEquals(2, AntiCheatManager.vlGain(10, 6));
		assertEquals(1, AntiCheatManager.vlGain(1, 6));
	}

	@Test
	void desyncBurstNoLongerReachesKickVl() {
		// KOPEKUP 10:31:51: four Speed flags inside one second.
		int vl = 0;
		int gained = 0;
		for (int i = 0; i < 4; i++) {
			vl += AntiCheatManager.vlGain(6, gained);
			gained += 6;
		}
		assertEquals(12, vl); // was 24 -> instant kick
	}

	@Test
	void sustainedCheatStillReachesKickVlWithinSeconds() {
		int vl = 0;
		for (int second = 0; second < 3; second++) {
			vl += AntiCheatManager.vlGain(6, 0); // first flag of each second
			vl += AntiCheatManager.vlGain(6, 6); // one re-flag, clamped
		}
		assertEquals(24, vl);
	}

	@Test
	void zeroWeightNeverBlocksProgress() {
		// A check with weight 0 (informational) must not consume budget.
		assertEquals(1, AntiCheatManager.vlGain(0, 0));
	}
}
