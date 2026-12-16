package studio.timeandtime.claimmap;

import com.google.gson.JsonParser;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The bundled lobby frame manifest is the durable record of what the map hangs
 * in its item frames, so it must parse without a live server and match frames by
 * their exact entity position.
 */
class LobbyFrameManifestTest {
	private static final String JSON = """
			[
			 {"x": 27.5, "y": 66.5, "z": -30.969, "rotation": 0,
			  "item": {"id": "minecraft:potion", "count": 1,
			           "components": {"minecraft:potion_contents":
			                          {"potion": "minecraft:long_fire_resistance"}}}},
			 {"x": 28.5, "y": 69.5, "z": -30.969, "rotation": 0,
			  "item": {"id": "minecraft:totem_of_undying", "count": 1}}
			]
			""";

	@Test
	void parsesBundledShapedEntries() {
		List<LobbyFrameManifest.Entry> entries =
				LobbyFrameManifest.parse(JsonParser.parseString(JSON));
		assertEquals(2, entries.size());
		assertEquals("minecraft:potion", entries.get(0).item().get("id").getAsString());
		assertEquals(66.5, entries.get(0).y(), 1e-9);
	}

	@Test
	void matchesOnlyTheExactPosition() {
		List<LobbyFrameManifest.Entry> entries =
				LobbyFrameManifest.parse(JsonParser.parseString(JSON));
		assertEquals(27.5, LobbyFrameManifest.find(entries, 27.5, 66.5, -30.969).x(), 1e-9);
		// One block off (the obvious wrong lookup) is not a match.
		assertNull(LobbyFrameManifest.find(entries, 27.5, 66.5, -31.5));
		assertNull(LobbyFrameManifest.find(entries, 20.0, 66.5, -30.969));
	}

	@Test
	void toleratesBadEntriesInsteadOfFailing() {
		List<LobbyFrameManifest.Entry> entries = LobbyFrameManifest.parse(
				JsonParser.parseString("[{\"x\":1},{\"y\":2},42,{\"x\":3.5,\"y\":4.5,\"z\":5.5,"
						+ "\"item\":{\"id\":\"minecraft:clock\"}}]"));
		assertEquals(1, entries.size());
		assertEquals("minecraft:clock", entries.get(0).item().get("id").getAsString());
		assertTrue(LobbyFrameManifest.parse(null).isEmpty());
		assertTrue(LobbyFrameManifest.parse(JsonParser.parseString("{}")).isEmpty());
	}

	@Test
	void bundledResourceHasTheMapsFrames() {
		List<LobbyFrameManifest.Entry> entries = LobbyFrameManifest.load();
		assertEquals(10, entries.size(), "the lobby map hangs ten decorated frames");
		for (LobbyFrameManifest.Entry e : entries) {
			assertNotNull(e.item().get("id"));
		}
	}

	@Test
	void bundledEntriesDecodeIntoRealItems() {
		// Bootstrapping the registries lets the item codec parse the stored NBT,
		// which is exactly what the guard does at runtime to refill a frame.
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		var access = net.minecraft.core.RegistryAccess.fromRegistryOfRegistries(
				net.minecraft.core.registries.BuiltInRegistries.REGISTRY);
		List<LobbyFrameManifest.Entry> entries = LobbyFrameManifest.load();
		assertFalse(entries.isEmpty());
		for (LobbyFrameManifest.Entry e : entries) {
			var stack = ItemCodecs.decode(e.item().toString(), access);
			assertTrue(stack.isPresent(), "decodes " + e.item().get("id"));
			assertFalse(stack.get().isEmpty(), "not empty " + e.item().get("id"));
		}
	}
}
