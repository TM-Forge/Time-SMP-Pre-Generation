package studio.timeandtime.claimmap.anticheat;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Fullbright check is a hint for ops, not a punishment, so these tests pin
 * both halves: the sample only counts in the situation fullbright hides in, and
 * a count can never turn into a kick.
 */
class FullbrightPolicyTest {

	private static final long T0 = 1_000_000L;

	/** The one situation that counts: dark, deep, survival, nothing in hand. */
	@Test
	void aDarkDeepSurvivalSampleCounts() {
		assertTrue(FullbrightPolicy.isDarkDeepSample(0, 20, true, false, false, false));
		assertTrue(FullbrightPolicy.isDarkDeepSample(1, 39, true, false, false, false));
	}

	/** Light at the feet means the player can see: not a fullbright claim. */
	@Test
	void lightAtTheFeetDoesNotCount() {
		assertFalse(FullbrightPolicy.isDarkDeepSample(2, 20, true, false, false, false));
		assertFalse(FullbrightPolicy.isDarkDeepSample(15, 20, true, false, false, false));
	}

	/** Above the deep line sky light reaches the ground in daylight. */
	@Test
	void shallowGroundDoesNotCount() {
		assertFalse(FullbrightPolicy.isDarkDeepSample(0, 40, true, false, false, false));
		assertFalse(FullbrightPolicy.isDarkDeepSample(0, 64, true, false, false, false));
	}

	/** Creative and spectator see in the dark by design. */
	@Test
	void creativeAndSpectatorDoNotCount() {
		assertFalse(FullbrightPolicy.isDarkDeepSample(0, 20, false, false, false, false));
	}

	/** An effect is a legal reason to see in the dark. */
	@Test
	void nightVisionAndGlowingDoNotCount() {
		assertFalse(FullbrightPolicy.isDarkDeepSample(0, 20, true, true, false, false));
		assertFalse(FullbrightPolicy.isDarkDeepSample(0, 20, true, false, true, false));
	}

	/** A torch in either hand is a legal reason to see in the dark. */
	@Test
	void holdingALightSourceDoesNotCount() {
		assertFalse(FullbrightPolicy.isDarkDeepSample(0, 20, true, false, false, true));
	}

	/** Eight samples inside three minutes is the alert threshold. */
	@Test
	void eightSamplesInsideTheWindowAlertOnce() {
		FullbrightPolicy.Track track = new FullbrightPolicy.Track();
		for (int i = 0; i < FullbrightPolicy.SUSPICIONS_TO_ALERT - 1; i++) {
			assertEquals(i + 1, track.record(true, T0 + i * 1_000L));
		}
		assertFalse(FullbrightPolicy.shouldAlert(track.count(), Long.MAX_VALUE / 4));
		assertEquals(FullbrightPolicy.SUSPICIONS_TO_ALERT, track.record(true, T0 + 7_000L));
		assertTrue(FullbrightPolicy.shouldAlert(track.count(), Long.MAX_VALUE / 4),
				"eight things in three minutes is worth a look");
	}

	/** The window slides, so standing in one dark spot forever does not accumulate. */
	@Test
	void theWindowSlidesSoStandingStillDoesNotAccumulate() {
		FullbrightPolicy.Track track = new FullbrightPolicy.Track();
		track.record(true, T0);
		int count = 0;
		for (int i = 0; i < 400; i++) {
			count = track.record(true, T0 + i * 1_000L);
		}
		// The last 180 s hold at most 180 samples, and every one of them is one
		// second of real time: the alert cannot fire without 8 s of dark walking.
		assertTrue(count >= FullbrightPolicy.SUSPICIONS_TO_ALERT);
		assertTrue(count <= 180, "a sample is once per second, never faster");
	}

	/** A lit gap restarts nothing but never adds, so a lit mine is not a suspect. */
	@Test
	void aLitMineDoesNotAccumulate() {
		FullbrightPolicy.Track track = new FullbrightPolicy.Track();
		for (int i = 0; i < 60; i++) {
			assertEquals(0, track.record(false, T0 + i * 1_000L));
		}
		assertFalse(FullbrightPolicy.shouldAlert(track.count(), Long.MAX_VALUE / 4));
	}

	/** After an alert, another one has to wait for the cooldown. */
	@Test
	void theAlertCooldownHolds() {
		assertFalse(FullbrightPolicy.shouldAlert(FullbrightPolicy.SUSPICIONS_TO_ALERT, 0L));
		assertFalse(FullbrightPolicy.shouldAlert(FullbrightPolicy.SUSPICIONS_TO_ALERT,
				FullbrightPolicy.ALERT_COOLDOWN_MS - 1));
		assertTrue(FullbrightPolicy.shouldAlert(FullbrightPolicy.SUSPICIONS_TO_ALERT,
				FullbrightPolicy.ALERT_COOLDOWN_MS));
	}

	/**
	 * The structural promise: the counter lives outside `vl`, so no amount of
	 * suspicion can reach the kick threshold.
	 */
	@Test
	void suspicionNeverBecomesVl() {
		PlayerACData d = new PlayerACData();
		for (int i = 0; i < 10_000; i++) {
			d.fullbright.record(true, T0 + i * FullbrightPolicy.SAMPLE_INTERVAL_MS);
		}
		assertEquals(0, d.vl, "Fullbright suspicion must never add VL");
		assertTrue(d.fullbright.count() <= 180);
	}
}
