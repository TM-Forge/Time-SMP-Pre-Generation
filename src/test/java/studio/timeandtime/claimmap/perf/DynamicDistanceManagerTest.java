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

	@Test
	void neverClimbsPastTheConfiguredViewDistance() {
		// server.properties says 7; the old manager walked this to 12.
		int view = 7;
		int tick = 0;
		for (int i = 0; i < 200; i++) {
			tick += 200;
			var step = manager.step(tick, 1.0, 7, view, 4, 0);
			view = step.view();
			assertTrue(step.view() <= 7, "climbed to " + step.view());
		}
		assertEquals(7, view);
	}

	@Test
	void aConfiguredMaxViewIsAHardCeiling() {
		manager.reset();
		var step = manager.step(200, 1.0, 12, 12, 4, 6);
		assertEquals(6, step.view());
	}

	@Test
	void overloadLowersSimulationDistanceBeforeViewDistance() {
		int sim = manager.step(200, 100.0, 7, 7, 4, 0).sim();
		assertEquals(3, sim);
		var next = manager.step(400, 100.0, 7, 7, 3, 0);
		assertEquals(6, next.view());
		assertEquals(3, next.sim());
	}

	@Test
	void aRunawayTickDropsTheCeilingAndDoesNotClimbBack() {
		// 300 ms/tick is far past the panic threshold.
		var panic = manager.step(200, 300.0, 12, 12, 4, 0);
		assertTrue(panic.panicked());
		assertEquals(DynamicDistanceManager.MIN_VIEW, panic.view());
		assertEquals(DynamicDistanceManager.MIN_SIM, panic.sim());
		assertEquals(DynamicDistanceManager.MIN_VIEW, manager.ceiling());

		// Even after a long calm stretch the ceiling stays at the minimum.
		int view = panic.view();
		int sim = panic.sim();
		int tick = 200;
		for (int i = 0; i < 100; i++) {
			tick += 200;
			var step = manager.step(tick, 1.0, 12, view, sim, 0);
			view = step.view();
			sim = step.sim();
			assertTrue(view <= DynamicDistanceManager.MIN_VIEW, "climbed to " + view);
		}
	}

	@Test
	void aDropStartsACoolDownBeforeClimbingAgain() {
		manager.step(200, 100.0, 7, 7, 3, 0); // drop, cool-down starts at 200
		// One check interval later it must still hold the lower value.
		var held = manager.step(400, 1.0, 7, 6, 3, 0);
		assertEquals(6, held.view());
		assertFalse(held.dropped());

		// After the cool-down it climbs, one step per check.
		int tick = 400;
		int view = 6;
		while (view < 7 && tick < 10_000) {
			tick += 200;
			view = manager.step(tick, 1.0, 7, view, 3, 0).view();
		}
		assertEquals(7, view);
	}

	@Test
	void speedInTheMiddleKeepsTheDistanceSteady() {
		// Not overloaded, not comfortably fast: raise nothing, lower nothing.
		var step = manager.step(200, 30.0, 7, 7, 4, 0);
		assertEquals(7, step.view());
		assertEquals(4, step.sim());
		assertFalse(step.dropped());
	}

	@Test
	void simulationDistanceCannotPassTheViewCeiling() {
		// view 4 is the floor, so sim has nowhere to grow past 4.
		int sim = 4;
		int tick = 0;
		for (int i = 0; i < 10; i++) {
			tick += 200;
			var step = manager.step(tick, 1.0, 4, 4, sim, 0);
			sim = step.sim();
			assertTrue(sim <= 4, "sim climbed to " + sim);
			assertEquals(4, step.view());
		}
	}
}
