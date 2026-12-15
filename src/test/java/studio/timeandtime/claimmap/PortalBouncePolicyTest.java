package studio.timeandtime.claimmap;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The bounce that used to take the whole server down.
 *
 * <p>A blocked Nether portal called {@code teleportTo} from inside
 * {@code AFTER_PLAYER_CHANGE_LEVEL}; that teleport fired the same event, which
 * bounced again, and {@code teleportSpectators} recursed until the stack
 * overflowed (crash 2026-12-15 21:34:14). These rules are the guard that makes
 * a second bounce impossible while the first one is still running.
 */
class PortalBouncePolicyTest {

	@Test
	void theFirstBounceAlwaysStarts() {
		assertTrue(PortalBouncePolicy.mayStartBounce(1_000L, null, 5_000L));
	}

	@Test
	void aRunningBounceBlocksAnother() {
		long now = 10_000L;
		assertFalse(PortalBouncePolicy.mayStartBounce(now, now - 1L, 5_000L),
				"the nested teleport that caused the stack overflow must be refused");
		assertFalse(PortalBouncePolicy.mayStartBounce(now, now - 4_999L, 5_000L));
	}

	@Test
	void aStaleBounceExpiresInsteadOfLockingThePlayerOut() {
		long now = 10_000L;
		assertTrue(PortalBouncePolicy.mayStartBounce(now, now - 5_000L, 5_000L),
				"the queued task never ran; the player must be able to be bounced later");
		assertTrue(PortalBouncePolicy.mayStartBounce(now, now - 60_000L, 5_000L));
	}

	@Test
	void aClockJumpBackwardsDoesNotPinTheGuard() {
		assertTrue(PortalBouncePolicy.mayStartBounce(1_000L, 9_000L, 5_000L));
	}

	@Test
	void theBounceReturnsToTheOriginWhenThereIsOne() {
		assertTrue(PortalBouncePolicy.useOrigin(true, true));
		assertFalse(PortalBouncePolicy.useOrigin(true, false), "already in the origin: nothing to undo");
		assertFalse(PortalBouncePolicy.useOrigin(false, true), "no origin recorded: fall back to overworld");
	}

	@Test
	void aBounceThatWouldNotMoveAnyoneIsSkipped() {
		assertFalse(PortalBouncePolicy.needsMoving(true));
		assertTrue(PortalBouncePolicy.needsMoving(false));
	}
}
