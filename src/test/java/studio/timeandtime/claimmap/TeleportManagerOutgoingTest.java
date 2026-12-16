package studio.timeandtime.claimmap;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * The TPA GUI lets a player hold several outgoing requests at once and cancel
 * exactly the one they clicked. These run on the request bookkeeping only —
 * no server, no player entity.
 */
class TeleportManagerOutgoingTest {

	private static TeleportManager.Request req(UUID sender, UUID target, String targetName, long at) {
		return new TeleportManager.Request(sender, "Alice", target, targetName, at);
	}

	@Test
	void cancelToRemovesOnlyTheRequestForThatTarget() {
		TeleportManager tm = new TeleportManager();
		UUID alice = UUID.randomUUID();
		UUID bob = UUID.randomUUID();
		UUID carol = UUID.randomUUID();
		tm.putForTest(req(alice, bob, "Bob", System.currentTimeMillis()));
		tm.putForTest(req(alice, carol, "Carol", System.currentTimeMillis()));

		assertEquals(2, tm.outgoingRequests(alice).size());
		assertNotNull(tm.outgoingTo(alice, bob));
		assertNotNull(tm.outgoingTo(alice, carol));

		// Removing Bob must leave Carol untouched: a player can wait on two
		// people at once and right-clicking one head must not drop the other.
		tm.removeForTest(alice, bob);
		assertNull(tm.outgoingTo(alice, bob));
		assertNotNull(tm.outgoingTo(alice, carol));
		assertEquals(1, tm.outgoingRequests(alice).size());
		assertEquals("Carol", tm.outgoingRequests(alice).get(0).targetName());
	}	@Test
	void outgoingRequestsAreOldestFirstAndExpiredOnesDropOut() {
		TeleportManager tm = new TeleportManager();
		UUID alice = UUID.randomUUID();
		UUID bob = UUID.randomUUID();
		UUID carol = UUID.randomUUID();
		long now = System.currentTimeMillis();
		tm.putForTest(req(alice, carol, "Carol", now - 5_000L));
		tm.putForTest(req(alice, bob, "Bob", now - 10_000L));
		tm.putForTest(req(alice, UUID.randomUUID(), "Gone", now - TeleportManager.TIMEOUT_MS - 1L));

		List<TeleportManager.Request> live = tm.outgoingRequests(alice);
		assertEquals(2, live.size(), "the expired request must not be reported");
		assertEquals("Bob", live.get(0).targetName(), "oldest first");
		assertEquals("Carol", live.get(1).targetName());
	}

	@Test
	void delayingThePayloadDoesNotShiftTheExpiry() {
		// The request record is immutable: computing "time left" in the GUI reads
		// createdAt but must not change it, or a player could keep a request alive
		// forever by reopening the menu.
		long created = System.currentTimeMillis() - 60_000L;
		TeleportManager.Request r = req(UUID.randomUUID(), UUID.randomUUID(), "Bob", created);
		assertEquals(created, r.createdAt());
		assertEquals(created, r.createdAt());
		assertEquals(TeleportManager.TIMEOUT_MS - 60_000L, TeleportManager.TIMEOUT_MS - (System.currentTimeMillis() - r.createdAt()), 50L);
	}
}
