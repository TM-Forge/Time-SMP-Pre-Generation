package studio.timeandtime.claimmap.world;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The tab list prints the dimension first and the world second, so the columns
 * line up and a world's own Nether/End cannot be mistaken for the shared one.
 */
class WorldLabelsTest {

	@Test
	void aPlainOverworldHasOneBracket() {
		assertEquals("§a[main] §f", WorldLabels.prefixFor("main"));
		assertEquals("§b[find] §f", WorldLabels.prefixFor("find"));
		assertArrayEquals(new String[] {"find", "find"}, WorldLabels.parts("find"));
	}

	@Test
	void theSharedNetherAndEndCarryMainAsTheirWorld() {
		assertEquals("§c[nether]§a[main] §f", WorldLabels.prefixFor("nether"));
		assertEquals("§5[the end]§a[main] §f", WorldLabels.prefixFor("end"));
	}

	@Test
	void aManagedWorldsNetherAndEndCarryThatWorld() {
		assertEquals("§c[nether]§b[find] §f", WorldLabels.prefixFor("find:nether"));
		assertEquals("§5[the end]§b[find] §f", WorldLabels.prefixFor("find:end"));
	}

	@Test
	void theLobbyIsItsOwnPlace() {
		assertEquals("§e[lobby] §f", WorldLabels.prefixFor("lobby"));
	}

	@Test
	void aUsedTabNameReadsDimensionWorldThenName() {
		// What a player actually gets: prefix + scoreboard name.
		assertEquals("§a[main] §fKOPEKUP", WorldLabels.prefixFor("main") + "KOPEKUP");
		assertEquals("§c[nether]§a[main] §fKOPEKUP", WorldLabels.prefixFor("nether") + "KOPEKUP");
		assertEquals("§5[the end]§b[find] §fKOPEKUP", WorldLabels.prefixFor("find:end") + "KOPEKUP");
	}

	@Test
	void missingInputDoesNotCrash() {
		assertEquals("§7[unknown] §f", WorldLabels.prefixFor(null));
		assertEquals("§7[unknown] §f", WorldLabels.prefixFor(""));
	}
}
