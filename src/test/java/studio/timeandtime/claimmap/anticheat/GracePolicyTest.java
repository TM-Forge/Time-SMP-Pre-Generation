package studio.timeandtime.claimmap.anticheat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Guards the grace budget and scoping: a lag spike still earns its two seconds,
 * but cannot hold the checks off forever, and a knockback never excuses reach.
 */
class GracePolicyTest {

	@Test
	void theBudgetPaysARequestInFullWhileItLasts() {
		assertEquals(2_000L, GracePolicy.clampToBudget(2_000L, 0L));
		assertEquals(2_000L, GracePolicy.clampToBudget(2_000L, 10_000L));
	}

	@Test
	void theBudgetStopsPayingOnceSpent() {
		assertEquals(0L, GracePolicy.clampToBudget(2_000L, GracePolicy.BUDGET_MS));
		assertEquals(500L, GracePolicy.clampToBudget(2_000L, GracePolicy.BUDGET_MS - 500L));
		assertFalse(GracePolicy.withinBudget(GracePolicy.BUDGET_MS));
	}

	@Test
	void theWindowRollsOver() {
		assertFalse(GracePolicy.windowExpired(1_000L, 0L));
		assertTrue(GracePolicy.windowExpired(GracePolicy.BUDGET_WINDOW_MS + 1L, 0L));
	}

	@Test
	void aPlayerWhoSpentMostOfAMinuteInGraceIsReported() {
		assertFalse(GracePolicy.isAbnormal(GracePolicy.BUDGET_MS));
		assertTrue(GracePolicy.isAbnormal(GracePolicy.BUDGET_MS * 3));
	}

	@Test
	void knockbackExcusesPhysicsButNotReach() {
		PlayerACData d = new PlayerACData();
		long now = 1_000_000L;
		d.grantPhysicsGrace(now, GracePolicy.KNOCKBACK_GRACE_MS);
		assertTrue(d.inPhysicsGrace(now + 100L));
		assertFalse(d.inGeometryGrace(now + 100L));
	}

	@Test
	void aTeleportExcusesBoth() {
		PlayerACData d = new PlayerACData();
		long now = 1_000_000L;
		d.grant(now, GracePolicy.TELEPORT_GRACE_MS,
				GracePolicy.Scope.PHYSICS, GracePolicy.Scope.GEOMETRY);
		assertTrue(d.inPhysicsGrace(now + 100L));
		assertTrue(d.inGeometryGrace(now + 100L));
	}

	@Test
	void pingGraceStopsWhenTheBudgetIsSpent() {
		PlayerACData d = new PlayerACData();
		long now = 1_000_000L;
		// Ten spikes of two seconds each are exactly the budget.
		for (int i = 0; i < 6; i++) d.grantPingGrace(now + i * 100L, GracePolicy.PING_GRACE_MS);
		assertTrue(d.graceGrantedInWindowMs <= GracePolicy.BUDGET_MS);
		assertFalse(d.inPhysicsGrace(now + 100L));
		assertTrue(d.inGeometryGrace(now + 100L));
	}

	@Test
	void pingGraceIsRestoredAfterTheWindowRollsOver() {
		PlayerACData d = new PlayerACData();
		long now = 1_000_000L;
		for (int i = 0; i < 20; i++) d.grantPingGrace(now, GracePolicy.PING_GRACE_MS);
		assertEquals(GracePolicy.BUDGET_MS, d.graceGrantedInWindowMs);
		long later = now + GracePolicy.BUDGET_WINDOW_MS + 1L;
		d.grantPingGrace(later, GracePolicy.PING_GRACE_MS);
		assertTrue(d.graceGrantedInWindowMs > 0L);
		assertTrue(d.inGeometryGrace(later + 100L));
	}
}
