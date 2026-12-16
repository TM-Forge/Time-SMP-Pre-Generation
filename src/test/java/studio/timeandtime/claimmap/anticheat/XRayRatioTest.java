package studio.timeandtime.claimmap.anticheat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Guards the X-Ray ratio: the denominator is stone only, so the number stops
 * climbing on its own, and a young sample never accuses anyone.
 */
class XRayRatioTest {

	@Test
	void fourteenOresInFortyStoneIsSuspicious() {
		assertTrue(XRayRatioPolicy.suspicious(14, 40));
	}

	@Test
	void addingOresDoesNotInflateTheRatioByItself() {
		// The old formula: 14/100 = 0.14, then 20/106 = 0.189 for free.
		assertEquals(0.14, XRayRatioPolicy.ratio(14, 100), 1e-9);
		assertEquals(0.20, XRayRatioPolicy.ratio(20, 100), 1e-9);
	}

	@Test
	void normalTunnellingIsNotSuspicious() {
		assertFalse(XRayRatioPolicy.suspicious(5, 100));
		assertFalse(XRayRatioPolicy.suspicious(13, 100));
	}

	@Test
	void tooLittleStoneIsLuckNotAClient() {
		assertFalse(XRayRatioPolicy.suspicious(30, 20));
	}

	@Test
	void zeroStoneNeverDivides() {
		assertEquals(0.0, XRayRatioPolicy.ratio(0, 0), 1e-9);
		assertFalse(XRayRatioPolicy.suspicious(0, 0));
	}

	@Test
	void theAlertCoolsDown() {
		assertFalse(XRayRatioPolicy.mayAlert(1_000L, 0L));
		assertTrue(XRayRatioPolicy.mayAlert(XRayRatioPolicy.ALERT_COOLDOWN_MS + 1L, 0L));
	}
}
