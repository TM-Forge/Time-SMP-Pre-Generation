package studio.timeandtime.claimmap.world;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorldConfigTest {

	@Test
	void mainWorldDefaultsToSurvival(@TempDir Path tmp) {
		WorldConfig cfg = WorldConfig.load(tmp, "main");
		assertEquals(net.minecraft.world.level.GameType.SURVIVAL, cfg.gameMode());
		assertFalse(cfg.randomSpawn());
	}

	@Test
	void lobbyDefaultsToAdventure(@TempDir Path tmp) {
		WorldConfig cfg = WorldConfig.load(tmp, "lobby");
		assertEquals(net.minecraft.world.level.GameType.ADVENTURE, cfg.gameMode());
	}

	@Test
	void worldJsonOverridesTheGameMode(@TempDir Path tmp) throws Exception {
		Files.writeString(tmp.resolve("world.json"), "{ \"gamemode\": \"creative\" }");
		WorldConfig cfg = WorldConfig.load(tmp, "main");
		assertEquals(net.minecraft.world.level.GameType.CREATIVE, cfg.gameMode());
	}

	@Test
	void missingConfigKeepsSpawnDefaults(@TempDir Path tmp) {
		WorldConfig cfg = WorldConfig.load(tmp, "resource");
		assertTrue(cfg.randomSpawn());
	}
}
