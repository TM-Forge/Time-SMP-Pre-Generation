package studio.timeandtime.claimmap.anticheat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Guards the aim hints and, more importantly, their wrap and sample floors. */
class AimPolicyTest {

	@Test
	void aSixtyDegreeSnapWithAnImmediateHitIsSnapAim() {
		assertTrue(AimPolicy.isSnap(90.0, 1));
		assertTrue(AimPolicy.isSnap(-90.0, 2));
	}

	@Test
	void aSlowTurnIsNotSnapAim() {
		assertFalse(AimPolicy.isSnap(30.0, 1));
		assertFalse(AimPolicy.isSnap(90.0, 5));
	}

	@Test
	void turningThroughNorthIsATwoDegreeChange() {
		// 179 -> -179 is two degrees, not 358: without the wrap every quick turn
		// across north reads as an aimbot.
		assertEquals(2.0, AimPolicy.wrapDegrees(-179.0 - 179.0), 1e-9);
		assertEquals(-2.0, AimPolicy.wrapDegrees(179.0 - (-179.0)), 1e-9);
	}

	@Test
	void aRegularStepIsDetectedAsAQuantum() {
		double[] deltas = new double[40];
		for (int i = 0; i < deltas.length; i++) deltas[i] = 0.0079 * (i % 5 + 1);
		double g = AimPolicy.quantum(deltas);
		assertTrue(AimPolicy.isQuantized(g), "expected a quantum, got " + g);
	}

	@Test
	void noisyMouseDeltasHaveNoQuantum() {
		double[] deltas = {0.317, 1.902, 0.044, 2.731, 0.884, 1.117, 3.402, 0.611,
				0.229, 1.55, 2.003, 0.748, 0.091, 3.111, 1.376, 0.462, 2.288, 0.933,
				1.804, 0.015, 2.617, 0.486, 1.199, 3.077, 0.702, 1.638, 0.354, 2.905,
				0.867, 1.421, 0.108, 2.24, 0.579, 1.983, 0.311, 2.702, 0.936, 1.55,
				0.227, 2.088};
		assertFalse(AimPolicy.isQuantized(AimPolicy.quantum(deltas)));
	}

	@Test
	void tooFewSamplesNeverProduceAQuantum() {
		double[] deltas = {0.0079, 0.0158, 0.0237};
		assertEquals(0.0, AimPolicy.quantum(deltas), 1e-12);
	}

	@Test
	void trackingOnlyCountsAgainstAMovingTarget() {
		assertTrue(AimPolicy.isTracking(30, 0.5, 0.4));
		assertFalse(AimPolicy.isTracking(30, 0.01, 0.4));
		assertFalse(AimPolicy.isTracking(30, 0.5, 2.0));
		assertFalse(AimPolicy.isTracking(10, 0.5, 0.4));
	}
}
