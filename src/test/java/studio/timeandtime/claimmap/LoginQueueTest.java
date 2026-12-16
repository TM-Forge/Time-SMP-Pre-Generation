package studio.timeandtime.claimmap;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** The FIFO login queue, without a running server. */
class LoginQueueTest {
	private LoginQueue queue;

	@BeforeEach
	void setUp() {
		queue = new LoginQueue();
	}

	private static UUID id(int n) {
		return new UUID(0L, n);
	}

	@Test
	void admitsWhileThereIsRoom() {
		var r = queue.request(id(1), "a", true, 3, 25, 0L);
		assertEquals(LoginQueue.Decision.ADMIT, r.decision());
		assertTrue(queue.isAdmitted(id(1)));
	}

	@Test
	void disabledQueueNeverHoldsAnybody() {
		var r = queue.request(id(1), "a", false, 25, 25, 0L);
		assertEquals(LoginQueue.Decision.DISABLED, r.decision());
		assertEquals(0, queue.size());
	}

	@Test
	void queuesWhenFullAndKeepsArrivalOrder() {
		queue.request(id(1), "a", true, 1, 2, 100L); // last free slot
		var two = queue.request(id(2), "b", true, 2, 2, 200L);
		var three = queue.request(id(3), "c", true, 2, 2, 300L);
		assertEquals(LoginQueue.Decision.QUEUED, two.decision());
		assertEquals(1, two.position());
		assertEquals(2, three.position());
		assertEquals(List.of(id(2), id(3)), queue.waitingOrder());
	}

	@Test
	void drainHandsOutSlotsFreedByLeaving() {
		queue.request(id(1), "a", true, 1, 2, 0L);
		queue.request(id(2), "b", true, 2, 2, 0L);
		queue.remove(id(1)); // player a left; one slot is now free
		assertEquals(List.of(id(2)), queue.drain(1, 2));
		assertTrue(queue.isAdmitted(id(2)));
		// The reservation counts against capacity until the player spawns.
		assertEquals(List.of(), queue.drain(1, 2));
		queue.joined(id(2));
		assertEquals(0, queue.inFlight());
	}

	@Test
	void reservedJoinerCannotBeOvertaken() {
		queue.request(id(1), "a", true, 1, 2, 0L); // reserved, not spawned yet
		var r = queue.request(id(2), "b", true, 2, 2, 0L);
		assertEquals(LoginQueue.Decision.QUEUED, r.decision());
	}

	@Test
	void leavingTheQueueReleasesTheSlot() {
		queue.request(id(1), "a", true, 1, 2, 0L);
		queue.remove(id(1));
		var r = queue.request(id(2), "b", true, 1, 2, 0L);
		assertEquals(LoginQueue.Decision.ADMIT, r.decision());
	}

	@Test
	void repeatedRequestReportsTheSamePosition() {
		queue.request(id(1), "a", true, 0, 1, 0L);
		queue.request(id(2), "b", true, 1, 1, 1_000L);
		var again = queue.request(id(2), "b", true, 1, 1, 9_000L);
		assertEquals(1, again.position());
		assertEquals(8_000L, again.waitMs());
		assertEquals(1, queue.size());
	}

	@Test
	void capFallsBackToTheVanillaMaximum() {
		assertEquals(25, LoginQueue.effectiveCap(0, 25));
		assertEquals(10, LoginQueue.effectiveCap(10, 25));
		assertEquals(1, LoginQueue.effectiveCap(0, 0));
		assertEquals(0, LoginQueue.freeSlots(25, 25));
		assertEquals(0, LoginQueue.freeSlots(30, 25));
		assertEquals(4, LoginQueue.freeSlots(21, 25));
	}

	@Test
	void positionTextAndEstimate() {
		assertEquals("ตำแหน่งที่ 3 จาก 7", LoginQueue.positionText(3, 7));
		assertEquals("-", LoginQueue.positionText(0, 0));
		assertEquals(0, LoginQueue.estimateMinutes(2, 0L));
		assertEquals(1, LoginQueue.estimateMinutes(1, 1_000L));
		assertEquals(4, LoginQueue.estimateMinutes(4, 60_000L));
	}
}
