package studio.timeandtime.claimmap;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import studio.timeandtime.claimmap.status.ModrinthUpdater;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The performance mods live inside timesmp.jar, so {@code mods/} never lists
 * them and Modrinth can never see them. Their versions are frozen at build
 * time; the dashboard reads them back from the jar's own resources, which only
 * works if processResources put them there.
 */
class BundledModsJsonTest {

	@TempDir
	Path tmp;

	@Test
	void dashboardJsonReportsTheBundledModsAndBuildTarget() throws Exception {
		ClaimMapConfig cfg = new ClaimMapConfig(tmp.resolve("timesmp.properties"));
		cfg.statusModrinthEnabled = false;
		Path mods = tmp.resolve("mods");
		java.nio.file.Files.createDirectories(mods);
		ModrinthUpdater updater = new ModrinthUpdater(mods, tmp, cfg, "26.3", "fabric");
		try {
			JsonObject root = JsonParser.parseString(updater.json(false)).getAsJsonObject();
			assertTrue(root.has("bundled"), "dashboard JSON must carry the bundled mod list");

			JsonObject bundled = root.getAsJsonObject("bundled");
			assertTrue(bundled.has("build"), "build-info.json must be packaged in the jar");
			JsonObject builtFor = bundled.getAsJsonObject("build").getAsJsonObject("builtFor");
			assertEquals("26.3", builtFor.get("minecraft").getAsString(),
					"the jar must state the Minecraft it was built for");

			int count = bundled.get("count").getAsInt();
			assertEquals(bundled.getAsJsonArray("mods").size(), count,
					"count must match the manifest it came from");
			if (count > 0) {
				JsonObject first = bundled.getAsJsonArray("mods").get(0).getAsJsonObject();
				assertFalse(first.get("version").getAsString().isBlank(),
						"every bundled mod must report a version");
				assertFalse(first.get("sha256").getAsString().isBlank(),
						"every bundled mod must report a hash");
			}
		} finally {
			updater.shutdown();
		}
	}
}
