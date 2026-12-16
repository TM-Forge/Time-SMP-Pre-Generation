package studio.timeandtime.claimmap.world;

import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A recorded trip may only return a player from the portal they actually
 * arrived through. Getting this wrong is the bug where a second Nether portal
 * "did not work": every portal reused the first trip's entry and dropped the
 * player back on the portal they had used before.
 */
class PortalReturnTest {
	private static final BlockPos ARRIVAL = new BlockPos(100, 70, -200);

	@Test
	void theSamePortalMatches() {
		assertTrue(PortalReturn.samePortal(ARRIVAL, ARRIVAL));
	}

	@Test
	void theNeighbourBlockOfTheSamePortalMatches() {
		// A nether portal is 2 blocks wide: the feet position recorded on arrival
		// can be the block beside the one whose entityInside fires on the way out.
		assertTrue(PortalReturn.samePortal(ARRIVAL, ARRIVAL.offset(1, 0, 0)));
		assertTrue(PortalReturn.samePortal(ARRIVAL, ARRIVAL.offset(0, 1, 0)));
		assertTrue(PortalReturn.samePortal(ARRIVAL, ARRIVAL.offset(0, 0, -1)));
	}

	@Test
	void aDifferentPortalNeverMatches() {
		assertFalse(PortalReturn.samePortal(ARRIVAL, ARRIVAL.offset(4, 0, 0)),
				"it must not work, not the portal you used last time");
		assertFalse(PortalReturn.samePortal(ARRIVAL, ARRIVAL.offset(0, 0, 4)));
		assertFalse(PortalReturn.samePortal(ARRIVAL, ARRIVAL.offset(1, 0, 1)),
				"the diagonal across a corner is a different portal");
		assertFalse(PortalReturn.samePortal(ARRIVAL, ARRIVAL.offset(0, 2, 0)),
				"a taller portal is a different structure");
		assertFalse(PortalReturn.samePortal(null, ARRIVAL));
		assertFalse(PortalReturn.samePortal(ARRIVAL, null));
	}
}
