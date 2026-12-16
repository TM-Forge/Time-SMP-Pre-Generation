package studio.timeandtime.claimmap.perf;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The MSPT-driven distance manager, without a running server. */
class DynamicDistanceManagerTest {
	private DynamicDistanceManager manager;

	@BeforeEach
	void setUp() {
		manager = new DynamicDistanceManager();
		manager.reset();
	}

	/** server.properties: simulation-distance=4; the target view is 12. */
	private DynamicDistanceManager.Step step(int tick, double mspt, int view, int sim) {
		return manager.step(tick, mspt, 4, view, sim, DynamicDistanceManager.DEFAULT_MAX_VIEW);
	}

	@Test
	void opensAtTheTargetDistanceInsteadOfThePropertiesValue() {
		// The server opens at 12 and steps down, not the other way round.
		var first = step(200, 1.0, 7, 4);
		assertEquals(12, first.view());
		assertFalse(first.dropped());
	}

	@Test
	void opensAtTwelveEvenWhileTheTickIsBusy() {
		// A conservative "start low" would be 7; the wanted shape is 12.
		assertEquals(12, step(200, 30.0, 7, 4).view());
	}

	@Test
	void stepsDownOneDistanceWhenOverloaded() {
		step(200, 1.0, 12, 4); // open at 12
		var next = step(400, 50.0, 12, 4);
		assertTrue(next.dropped());
		assertEquals(11, next.view());
	}

	@Test
	void stepsDownTwoWhenBadlyOverloaded() {
		step(200, 1.0, 12, 4);
		assertEquals(10, step(400, 100.0, 12, 4).view());
	}

	@Test
	void simulationDistanceNeverClimbsPastItsConfiguredValue() {
		// view 12 with simulation-distance 4 must not grow sim: simulating a
		// 12-chunk radius is what turns a busy world into a lag spike.
		int sim = 4;
		int tick = 0;
		for (int i = 0; i < 200; i++) {
			tick += 200;
			var step = step(tick, 1.0, 12, sim);
			sim = step.sim();
			assertTrue(step.sim() <= 4, "sim climbed to " + step.sim());
		}
		assertEquals(4, sim);
	}

	@Test
	void aRunawayTickJumpsToTheMinimum() {
		step(200, 1.0, 12, 4);
		var panic = step(400, 300.0, 12, 4);
		assertTrue(panic.panicked());
		assertEquals(DynamicDistanceManager.MIN_VIEW, panic.view());
		assertEquals(DynamicDistanceManager.MIN_SIM, panic.sim());
	}

	@Test
	void aDropStartsACoolDownBeforeClimbingAgain() {
		step(200, 1.0, 12, 4);          // open at 12
		assertEquals(11, step(400, 50.0, 12, 4).view()); // drop, cool-down at 400

		// One check interval later it must still hold the lower value.
		var held = step(600, 1.0, 11, 4);
		assertEquals(11, held.view());
		assertFalse(held.dropped());

		// After the cool-down it climbs back one step per check, up to 12.
		int tick = 600;
		int view = 11;
		while (view < 12 && tick < 10_000) {
			tick += 200;
			view = step(tick, 1.0, view, 4).view();
		}
		assertEquals(12, view);
	}

	@Test
	void speedInTheMiddleKeepsTheDistanceSteady() {
		step(200, 1.0, 12, 4);
		// Not overloaded, not comfortably fast: raise nothing, lower nothing.
		var step = step(400, 30.0, 12, 4);
		assertEquals(12, step.view());
		assertEquals(4, step.sim());
		assertFalse(step.dropped());
	}

	@Test
	void viewCeilingShrinksWithPlayerCount() {
		assertEquals(12, DynamicDistanceManager.capForPlayers(1));
		assertEquals(12, DynamicDistanceManager.capForPlayers(5));
		assertEquals(10, DynamicDistanceManager.capForPlayers(6));
		assertEquals(10, DynamicDistanceManager.capForPlayers(12));
		assertEquals(8, DynamicDistanceManager.capForPlayers(13));
		assertEquals(8, DynamicDistanceManager.capForPlayers(24));
		assertEquals(6, DynamicDistanceManager.capForPlayers(25));
		assertEquals(6, DynamicDistanceManager.capForPlayers(80));
	}
}
