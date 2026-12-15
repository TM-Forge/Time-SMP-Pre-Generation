package studio.timeandtime.claimmap;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClaimMapConfigTest {

	@Test
	void loadCreatesTheNewKeysForExistingConfigs(@TempDir Path tmp) throws Exception {
		Path file = tmp.resolve("claimmap.properties");
		Files.writeString(file, "maxCellsPerPlayer=9\ncurrencyName=baht\n", StandardCharsets.UTF_8);

		ClaimMapConfig c = new ClaimMapConfig(file);
		c.load();

		// Values already in the owner's file are never overwritten.
		assertEquals(9, c.maxCellsPerPlayer);
		assertEquals("baht", c.currencyName);
		String saved = Files.readString(file, StandardCharsets.UTF_8);
		assertFalse(saved.contains("players="), saved);
		assertFalse(saved.contains("admins="), saved);
		assertTrue(saved.contains("maxCellsPerPlayer=9"), saved);
		assertTrue(saved.contains("notifySoundsEnabled="), saved);
		assertTrue(saved.contains("teleportCountdownSound="), saved);
		// Web server settings are not written any more.
		assertFalse(saved.contains("bindAddress="), saved);
		assertFalse(saved.contains("token="), saved);
		assertFalse(saved.contains("port="), saved);
	}

	@Test
	void firstStartWritesDefaults(@TempDir Path tmp) throws Exception {
		Path file = tmp.resolve("sub/claimmap.properties");
		ClaimMapConfig c = new ClaimMapConfig(file);
		c.load();

		assertEquals(0, c.maxCellsPerPlayer);
		assertTrue(Files.exists(file));
		String saved = Files.readString(file, StandardCharsets.UTF_8);
		assertTrue(saved.contains("maxCellsPerPlayer=0"), saved);
		assertFalse(saved.contains("players="), saved);
		assertFalse(saved.contains("admins="), saved);
	}

	@Test
	void freecamCheckAndSignProbeKeysLoadAndReplaceTheOldGuardKeys(@TempDir Path tmp) throws Exception {
		Path file = tmp.resolve("timesmp.properties");
		// An owner's file still carrying the removed anti-freecam guard keys:
		// they must neither load nor be written back.
		Files.writeString(file, """
				antiFreecamEnabled=true
				antiFreecamRadius=24
				antiCheatFreecamEnabled=false
				antiCheatFreecamHoverSeconds=25
				antiCheatSignProbeSeconds=60
				antiCheatSignProbeKeys=key.freecam.toggle, key.meteor-client.open-gui
				""", StandardCharsets.UTF_8);

		ClaimMapConfig c = new ClaimMapConfig(file);
		c.load();

		assertEquals(false, c.antiCheatFreecamEnabled);
		assertEquals(25, c.antiCheatFreecamHoverSeconds);
		assertEquals(60, c.antiCheatSignProbeSeconds);
		assertEquals("key.freecam.toggle, key.meteor-client.open-gui", c.antiCheatSignProbeKeys);
		// Defaults for the keys the file did not carry.
		assertEquals(60, c.antiCheatFreecamIdleLogSeconds);
		assertEquals(true, c.antiCheatSignProbeEnabled);

		String saved = Files.readString(file, StandardCharsets.UTF_8);
		assertFalse(saved.contains("antiFreecam"), saved);
		assertTrue(saved.contains("antiCheatFreecamHoverSeconds=25"), saved);
		assertTrue(saved.contains("antiCheatSignProbeKeys=key.freecam.toggle"), saved);
	}

	@Test
	void writeRateSettingDefaultsAndRoundTrips(@TempDir Path tmp) throws Exception {
		Path file = tmp.resolve("timesmp.properties");
		ClaimMapConfig c = new ClaimMapConfig(file);
		c.load();
		assertEquals(3, c.statusWebWriteRatePerSec);

		c.statusWebWriteRatePerSec = 5;
		c.save();

		ClaimMapConfig reloaded = new ClaimMapConfig(file);
		reloaded.load();
		assertEquals(5, reloaded.statusWebWriteRatePerSec);
	}

	@Test
	void enchantBonusDefaultsAndRoundTrips(@TempDir Path tmp) throws Exception {
		Path file = tmp.resolve("timesmp.properties");
		ClaimMapConfig c = new ClaimMapConfig(file);
		c.load();
		assertTrue(c.enchantSellBonusEnabled);
		assertEquals(10, c.enchantSellBonusPercentPerLevel);
		assertEquals(200, c.enchantSellBonusMaxPercent);

		c.enchantSellBonusEnabled = false;
		c.enchantSellBonusPercentPerLevel = 25;
		c.enchantSellBonusMaxPercent = 500;
		c.save();

		ClaimMapConfig reloaded = new ClaimMapConfig(file);
		reloaded.load();
		assertFalse(reloaded.enchantSellBonusEnabled);
		assertEquals(25, reloaded.enchantSellBonusPercentPerLevel);
		assertEquals(500, reloaded.enchantSellBonusMaxPercent);
	}

	@Test
	void discordLinksAddReplaceAndRemoveRoundTrip(@TempDir Path tmp) throws Exception {
		Path file = tmp.resolve("timesmp.properties");
		ClaimMapConfig c = new ClaimMapConfig(file);
		c.load();

		c.addDiscordLink("111111111111111111", "Alice");
		c.addDiscordLink("222222222222222222", "Bob");
		assertEquals("Alice", c.discordLinksById().get("111111111111111111"));
		assertEquals("Bob", c.discordLinksById().get("222222222222222222"));

		// Re-linking the same player under a new id drops the old id (one id per name).
		c.addDiscordLink("333333333333333333", "Alice");
		Map<String, String> byId = c.discordLinksById();
		assertFalse(byId.containsKey("111111111111111111"));
		assertEquals("Alice", byId.get("333333333333333333"));

		// Links persist to disk and survive a reload.
		ClaimMapConfig reloaded = new ClaimMapConfig(file);
		reloaded.load();
		assertEquals(2, reloaded.discordLinksById().size());
		assertTrue(reloaded.removeDiscordLink("222222222222222222"));
		assertFalse(reloaded.removeDiscordLink("999999999999999999"));
	}
}
