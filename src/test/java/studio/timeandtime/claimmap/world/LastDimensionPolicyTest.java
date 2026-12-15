package studio.timeandtime.claimmap.world;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * "ออกเกมใน นรก แล้วออกเข้าใหม่ก็เข้าไปในนรกจุดล่าสุด".
 *
 * <p>Every login lands in the lobby ({@code PlayerListLobbyMixin}), and nothing
 * remembered the dimension the player left from, so a Nether trip had to be
 * re-walked on every reconnect. The restore is opt-out via
 * {@code returnToLastDimension} and must never fire for a world that no longer
 * exists — landing in the lobby is always better than being dropped into
 * nothing.
 */
class LastDimensionPolicyTest {

	@Test
	void aRecordedUsableDimensionIsRestored() {
		assertTrue(LastDimensionPolicy.shouldRestore(true, true, true));
	}

	@Test
	void theSwitchCanTurnRestoringOff() {
		assertFalse(LastDimensionPolicy.shouldRestore(false, true, true));
	}

	@Test
	void aMissingRecordIsNotRestored() {
		assertFalse(LastDimensionPolicy.shouldRestore(true, false, true));
	}

	@Test
	void aDeletedOrDisabledWorldFallsBackToTheLobby() {
		assertFalse(LastDimensionPolicy.shouldRestore(true, true, false),
				"a managed world that no longer exists must not be a restore target");
	}

	@Test
	void theLobbyIsNeverARestoreTarget() {
		assertFalse(LastDimensionPolicy.restorableDimension(true, true),
				"the player is already in the lobby");
		assertTrue(LastDimensionPolicy.restorableDimension(false, true));
		assertFalse(LastDimensionPolicy.restorableDimension(false, false), "unknown world");
	}

	@Test
	void theRestoreWaitsForTheJoinToSettle() {
		// Changing the level in the login tick creates a duplicate entity and
		// desyncs VMP's player-section map, exactly like the lobby teleport.
		assertTrue(LastDimensionPolicy.restoreDelayTicks() >= 10L);
	}
}
