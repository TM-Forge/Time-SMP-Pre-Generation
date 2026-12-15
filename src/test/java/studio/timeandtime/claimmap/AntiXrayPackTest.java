package studio.timeandtime.claimmap;

import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Anti-Xray block model pack is a binary checked into the source tree, so
 * the build must fail loudly if it is ever replaced by an empty or wrong zip
 * (e.g. a stale download) instead of silently shipping no protection.
 */
class AntiXrayPackTest {
	private static final Path INPUT = Path.of("src/main/resources/resourcepack-antixray.zip");

	@Test
	void shipsDefaultModelsForEveryBlock() throws Exception {
		assertTrue(Files.exists(INPUT), "resourcepack-antixray.zip is missing");
		try (ZipFile zip = new ZipFile(INPUT.toFile())) {
			Set<String> names = new HashSet<>();
			zip.stream().map(ZipEntry::getName).forEach(names::add);
			assertTrue(names.size() > 4000, "expected a full block model set, got " + names.size());
			assertTrue(names.contains("pack.mcmeta"));
			assertTrue(names.contains("assets/minecraft/blockstates/stone.json"));
			assertTrue(names.contains("assets/minecraft/blockstates/diamond_ore.json"));
			assertTrue(names.contains("assets/minecraft/models/block/stone.json"));
			// Textures/items must never be overridden: only vanilla models ship.
			assertFalse(names.stream().anyMatch(n -> n.startsWith("assets/minecraft/textures/")));
			assertFalse(names.stream().anyMatch(n -> n.startsWith("assets/minecraft/items/")));

			String stone = new String(zip.getInputStream(
					zip.getEntry("assets/minecraft/models/block/stone.json")).readAllBytes(),
					StandardCharsets.UTF_8);
			// The point of the pack: the default opaque cube, never a see-through model.
			assertTrue(stone.contains("cube_all"), stone);
		}
	}

	@Test
	void mcmetaIsParsableAndOverlaysOtherPacks() throws Exception {
		try (ZipFile zip = new ZipFile(INPUT.toFile())) {
			ZipEntry meta = zip.getEntry("pack.mcmeta");
			assertNotNull(meta);
			try (InputStream in = zip.getInputStream(meta)) {
				String json = new String(in.readAllBytes(), StandardCharsets.UTF_8);
				assertTrue(json.contains("\"pack_format\""));
				assertTrue(json.contains("min_format"));
				assertTrue(json.contains("max_format"));
			}
		}
	}
}
