package studio.timeandtime.claimmap.world;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The tab list has to separate the Nether and the End from the overworld, and
 * each managed world's own pair from the shared one. These are the ids the
 * server actually produces.
 */
class DimensionLabelTest {

	@Test
	void theSharedDimensionsGetTheirOwnLabels() {
		assertEquals("lobby", DimensionLabel.of("timesmp:lobby", true));
		assertEquals("main", DimensionLabel.of("minecraft:overworld", false));
		assertEquals("nether", DimensionLabel.of("minecraft:the_nether", false));
		assertEquals("end", DimensionLabel.of("minecraft:the_end", false));
	}

	@Test
	void aManagedWorldKeepsItsOwnName() {
		assertEquals("find", DimensionLabel.of("timesmp:find", false));
		assertEquals("find:nether", DimensionLabel.of("timesmp:find_nether", false));
		assertEquals("find:end", DimensionLabel.of("timesmp:find_end", false));
	}

	@Test
	void aWorldNamedLikeADimensionIsNotConfused() {
		// The old code skipped any label containing "nether"/"end", which hid a
		// managed world called "endless" or "netherite" from the tab list.
		assertEquals("endless", DimensionLabel.of("timesmp:endless", false));
		assertEquals("netherite", DimensionLabel.of("timesmp:netherite", false));
		assertFalse(DimensionLabel.isEnd("endless"));
		assertFalse(DimensionLabel.isNether("netherite"));
	}

	@Test
	void theNetherAndTheEndAreRecognisedForManagedWorldsToo() {
		assertTrue(DimensionLabel.isNether("nether"));
		assertTrue(DimensionLabel.isNether("find:nether"));
		assertFalse(DimensionLabel.isNether("find"));
		assertTrue(DimensionLabel.isEnd("end"));
		assertTrue(DimensionLabel.isEnd("find:end"));
		assertFalse(DimensionLabel.isEnd("find"));
	}

	@Test
	void datapackDimensionsKeepTheirNamespace() {
		assertEquals("other:sky", DimensionLabel.of("other:sky", false));
		assertNotEquals(DimensionLabel.of("other:sky", false), DimensionLabel.of("another:sky", false));
	}

	@Test
	void ordersRunLobbyMainNetherEndThenWorlds() {
		assertTrue(DimensionLabel.order("lobby") < DimensionLabel.order("main"));
		assertTrue(DimensionLabel.order("main") < DimensionLabel.order("nether"));
		assertTrue(DimensionLabel.order("nether") < DimensionLabel.order("end"));
		assertTrue(DimensionLabel.order("end") < DimensionLabel.order("alpha"));
		assertEquals(DimensionLabel.order("alpha"), DimensionLabel.order("alpha"));
	}

	@Test
	void everyGroupHasAVisibleColour() {
		for (String label : new String[]{"lobby", "main", "nether", "end", "alpha", "alpha:nether"}) {
			String color = DimensionLabel.color(label);
			assertTrue(color.startsWith("§") && color.length() == 2, "colour for " + label);
		}
		assertEquals("§c", DimensionLabel.color("alpha:nether"));
		assertEquals("§5", DimensionLabel.color("alpha:end"));
	}

	@Test
	void emptyOrMissingIdsDoNotCrashTheTabList() {
		assertEquals("unknown", DimensionLabel.of(null, false));
		assertEquals("unknown", DimensionLabel.of("", false));
		assertEquals("unknowndim", DimensionLabel.of("unknowndim", false));
	}
}
