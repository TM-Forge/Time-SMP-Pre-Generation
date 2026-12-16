package studio.timeandtime.claimmap;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The lobby map's fixed decoration, shipped inside the mod as
 * {@code lobby_item_frames.json}.
 *
 * <p>Item frames in the lobby are part of the map, not player storage. The mod
 * can refill a frame that was emptied, but the set of (position, item) pairs has
 * to come from somewhere durable: keeping it only in memory means a frame that
 * was emptied before a restart stays empty forever. The map itself lives in a
 * GitHub release, so this manifest is generated from that world and is the
 * authoritative record of what each frame holds.
 */
public final class LobbyFrameManifest {
	/** Resource path inside the jar. */
	public static final String RESOURCE = "/lobby_item_frames.json";

	/** One decorated frame: where it hangs, how it is turned, what it holds. */
	public record Entry(double x, double y, double z, int rotation, JsonObject item) {
		/**
		 * True when the frame sits at this position. Entity coordinates are the
		 * frame's centre, so a block position check would land one block off on
		 * half-facing frames; compare with a small tolerance instead.
		 */
		public boolean matches(double px, double py, double pz) {
			return Math.abs(px - x) < 0.01
					&& Math.abs(py - y) < 0.01
					&& Math.abs(pz - z) < 0.01;
		}
	}

	private LobbyFrameManifest() {
	}

	/**
	 * Loads the bundled manifest. A missing or malformed resource yields an
	 * empty list: the lobby then simply has no fixed decoration to protect,
	 * which is better than crashing the server on startup.
	 */
	public static List<Entry> load() {
		try (InputStream in = LobbyFrameManifest.class.getResourceAsStream(RESOURCE)) {
			if (in == null) return List.of();
			try (InputStreamReader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
				return parse(JsonParser.parseReader(reader));
			}
		} catch (Exception e) {
			ClaimMap.LOGGER.warn("[lobby] Could not read {}: {}", RESOURCE, e.getMessage());
			return List.of();
		}
	}

	/** Pure parser (unit-tested): a JSON array of frame entries. */
	public static List<Entry> parse(JsonElement root) {
		if (root == null || !root.isJsonArray()) return List.of();
		List<Entry> out = new ArrayList<>();
		for (JsonElement el : root.getAsJsonArray()) {
			if (!el.isJsonObject()) continue;
			JsonObject o = el.getAsJsonObject();
			if (!o.has("item") || !o.get("item").isJsonObject()) continue;
			try {
				out.add(new Entry(
						o.get("x").getAsDouble(),
						o.get("y").getAsDouble(),
						o.get("z").getAsDouble(),
						o.has("rotation") ? o.get("rotation").getAsInt() : 0,
						o.getAsJsonObject("item")));
			} catch (RuntimeException e) {
				ClaimMap.LOGGER.warn("[lobby] Skipping a bad frame entry: {}", e.getMessage());
			}
		}
		return Collections.unmodifiableList(out);
	}

	/** The decoration for a frame at this position, or {@code null}. */
	public static Entry find(List<Entry> entries, double x, double y, double z) {
		for (Entry e : entries) {
			if (e.matches(x, y, z)) return e;
		}
		return null;
	}

	/** Convenience for tests and diagnostics. */
	public static String describe(List<Entry> entries) {
		JsonArray arr = new JsonArray();
		for (Entry e : entries) {
			JsonObject o = new JsonObject();
			o.addProperty("x", e.x());
			o.addProperty("y", e.y());
			o.addProperty("z", e.z());
			arr.add(o);
		}
		return arr.toString();
	}
}
