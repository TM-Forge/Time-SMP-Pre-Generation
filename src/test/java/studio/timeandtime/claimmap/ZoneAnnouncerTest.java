package studio.timeandtime.claimmap;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * The claim overlay tells a player three things apart: their own land (green),
 * land they are a member of (blue) and land that belongs to someone else (red).
 * Getting the last two swapped would either hide trespassing or accuse the
 * player of it, so the rule is pinned here.
 */
class ZoneAnnouncerTest {
	private static final String ME = "uuid-me";
	private static final String FRIEND = "uuid-friend";

	private static RegionManager.CellData claim(String owner, String... members) {
		RegionManager.CellData c = new RegionManager.CellData();
		c.id = "0,0";
		c.ownerUuid = owner;
		c.ownerName = owner.equals(ME) ? "Me" : "Owner";
		c.members = new java.util.ArrayList<>(List.of(members));
		return c;
	}

	@Test
	void ownCellIsGreen() {
		var c = claim(ME);
		assertEquals(ZoneAnnouncer.Standing.OWNER, ZoneAnnouncer.standing(c, ME));
		assertEquals("§a[เขต] เข้าเขตของคุณ", ZoneAnnouncer.line(ZoneAnnouncer.Standing.OWNER, "Me"));
	}

	@Test
	void membershipIsBlueNotRed() {
		var c = claim(FRIEND, ME);
		assertEquals(ZoneAnnouncer.Standing.MEMBER, ZoneAnnouncer.standing(c, ME));
		assertEquals("§b[เขต] เข้าเขตที่คุณเป็นสมาชิก",
				ZoneAnnouncer.line(ZoneAnnouncer.Standing.MEMBER, "Owner"));
	}

	@Test
	void someoneElsesCellIsRedAndNamesTheOwner() {
		var c = claim(FRIEND);
		assertEquals(ZoneAnnouncer.Standing.OTHER, ZoneAnnouncer.standing(c, ME));
		assertEquals("§c[เขต] เข้าเขตของ Owner",
				ZoneAnnouncer.line(ZoneAnnouncer.Standing.OTHER, "Owner"));
		// A claim whose owner name was never filled in still reads as a claim.
		assertEquals("§c[เขต] เข้าเขตของ ผู้เล่นอื่น",
				ZoneAnnouncer.line(ZoneAnnouncer.Standing.OTHER, ""));
	}

	@Test
	void unclaimedLandHasNoColourLine() {
		assertEquals(ZoneAnnouncer.Standing.UNCLAIMED, ZoneAnnouncer.standing(null, ME));
		assertNull(ZoneAnnouncer.line(ZoneAnnouncer.Standing.UNCLAIMED, null));

		// A cell object with no owner is not a claim either.
		RegionManager.CellData empty = new RegionManager.CellData();
		assertEquals(ZoneAnnouncer.Standing.UNCLAIMED, ZoneAnnouncer.standing(empty, ME));
	}
}
