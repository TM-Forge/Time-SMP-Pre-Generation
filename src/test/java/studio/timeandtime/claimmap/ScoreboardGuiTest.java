package studio.timeandtime.claimmap;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ScoreboardGuiTest {

	private static ScoreboardGui.Entry entry(long value) {
		return new ScoreboardGui.Entry(UUID.randomUUID(), "Tester", value, 0L);
	}

	@Test
	void pageConstantsAreDistinctAndWalkedAliasesTravel() {
		assertEquals(ScoreboardGui.PAGE_TRAVEL, ScoreboardGui.PAGE_WALKED);
		assertEquals(12, ScoreboardGui.PAGE_TRADED);
		assertEquals(13, ScoreboardGui.PAGE_PLACED);
	}

	@Test
	void normalizePageFallsBackToDeaths() {
		assertEquals(ScoreboardGui.PAGE_DEATHS, ScoreboardGui.normalizePage(-1));
		assertEquals(ScoreboardGui.PAGE_DEATHS, ScoreboardGui.normalizePage(99));
		assertEquals(ScoreboardGui.PAGE_MINING, ScoreboardGui.normalizePage(ScoreboardGui.PAGE_MINING));
	}

	@Test
	void pageNamesCoverEveryTab() {
		assertEquals("จำนวนการตาย", ScoreboardGui.pageName(ScoreboardGui.PAGE_DEATHS));
		assertEquals("การเดินทาง (ไม่รวมวาป)", ScoreboardGui.pageName(ScoreboardGui.PAGE_TRAVEL));
		assertEquals("การขุด/ทำลาย", ScoreboardGui.pageName(ScoreboardGui.PAGE_MINING));
		assertEquals("วางบล็อก", ScoreboardGui.pageName(ScoreboardGui.PAGE_PLACED));
		assertEquals("ค้าขายกับชาวบ้าน", ScoreboardGui.pageName(ScoreboardGui.PAGE_TRADED));
	}

	@Test
	void valueTextUsesTheRightUnitPerPage() {
		assertTrue(ScoreboardGui.valueText(ScoreboardGui.PAGE_MINING, entry(50), "Eria").contains("50"));
		assertTrue(ScoreboardGui.valueText(ScoreboardGui.PAGE_MOBS, entry(7), "Eria").contains("7"));
		assertTrue(ScoreboardGui.valueText(ScoreboardGui.PAGE_FISH, entry(3), "Eria").contains("3"));
	}

	@Test
	void formatWalkedSwitchesToKilometres() {
		assertEquals("0.0 บล็อก", ScoreboardGui.formatWalked(0L));
		assertEquals("1.5 บล็อก", ScoreboardGui.formatWalked(150L));
		assertEquals("1.2 กม.", ScoreboardGui.formatWalked(123_456L));
	}
}
