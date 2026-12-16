package studio.timeandtime.claimmap;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class HomeManagerTest {

	private static final String SECOND_WORLD = "timesmp:main";

	@Test
	void homesAreSeparatePerWorld(@TempDir Path tmp) {
		HomeManager homes = new HomeManager(tmp.resolve("homes.json"));
		UUID id = UUID.randomUUID();
		assertTrue(homes.setHome(id, HomeManager.DIM_OVERWORLD, "base", null, new Vec3(1, 2, 3), 0f, 0f));
		assertTrue(homes.setHome(id, SECOND_WORLD, "base", null, new Vec3(4, 5, 6), 0f, 0f));

		assertEquals(1, homes.homeCount(id, HomeManager.DIM_OVERWORLD));
		assertEquals(1, homes.homeCount(id, SECOND_WORLD));

		assertEquals(1.0, homes.getHome(id, HomeManager.DIM_OVERWORLD, "base").x);
		assertEquals(4.0, homes.getHome(id, SECOND_WORLD, "base").x);

		// Deleting one world must not touch another.
		assertTrue(homes.deleteHome(id, SECOND_WORLD, "base"));
		assertEquals(0, homes.homeCount(id, SECOND_WORLD));
		assertEquals(1, homes.homeCount(id, HomeManager.DIM_OVERWORLD));
	}

	@Test
	void everyWorldSharesOneCostLadder() {
		assertArrayEquals(new long[]{0L, 1000L, 4000L, 8000L, 10000L},
				HomeManager.costsFor(HomeManager.DIM_OVERWORLD));
		assertArrayEquals(new long[]{0L, 1000L, 4000L, 8000L, 10000L},
				HomeManager.costsFor(SECOND_WORLD));
		assertArrayEquals(HomeManager.HOME_COSTS_OVERWORLD, HomeManager.HOME_COSTS);
	}

	@Test
	void nextHomeCostUsesSharedLadder(@TempDir Path tmp) {
		HomeManager homes = new HomeManager(tmp.resolve("homes.json"));
		UUID id = UUID.randomUUID();
		assertEquals(0L, homes.nextHomeCost(id, HomeManager.DIM_OVERWORLD, null));
		assertEquals(0L, homes.nextHomeCost(id, SECOND_WORLD, null));

		homes.setHome(id, HomeManager.DIM_OVERWORLD, "a", null, new Vec3(1, 2, 3), 0f, 0f);
		assertEquals(1000L, homes.nextHomeCost(id, HomeManager.DIM_OVERWORLD, null));
		assertEquals(0L, homes.nextHomeCost(id, SECOND_WORLD, null));
	}

	@Test
	void migratesLegacyFlatHomesByWorld(@TempDir Path tmp) throws Exception {
		Path file = tmp.resolve("homes.json");
		UUID id = UUID.randomUUID();
		String legacy = "{\"" + id + "\":{\"base\":{\"name\":\"base\","
				+ "\"world\":\"minecraft:the_nether\",\"x\":1,\"y\":2,\"z\":3,"
				+ "\"yaw\":0,\"pitch\":0,\"createdAt\":1}}}";
		Files.writeString(file, legacy);

		HomeManager homes = new HomeManager(file);
		homes.load();
		assertEquals(1, homes.homeCount(id, "minecraft:the_nether"));
		assertEquals(0, homes.homeCount(id, HomeManager.DIM_OVERWORLD));
		assertNotNull(homes.getHome(id, "minecraft:the_nether", "base"));
	}
}