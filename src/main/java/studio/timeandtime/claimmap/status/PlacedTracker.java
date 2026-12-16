package studio.timeandtime.claimmap.status;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import studio.timeandtime.claimmap.ClaimMap;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Counts "blocks placed" per player, persisted to
 * {@code config/timesmp/places.json}.
 *
 * <p>Vanilla Minecraft has no block-place statistic ({@code Stats} only ships
 * mining/crafting/breaking/kills/distance), so the count is fed by
 * {@code BlockPlaceCountMixin} hooking a successful {@code useItemOn} and shown
 * on the {@code /sb} placed page. The shape mirrors {@link PlaytimeStore}: a
 * concurrent map plus a debounced atomic save.
 */
public final class PlacedTracker {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final long SAVE_INTERVAL_MS = 30_000L;

	public static final class Entry {
		public final String uuid;
		public volatile String name;
		public volatile long placed;
		public volatile long lastPlacedMs;

		public Entry(String uuid, String name, long placed, long lastPlacedMs) {
			this.uuid = uuid;
			this.name = name;
			this.placed = placed;
			this.lastPlacedMs = lastPlacedMs;
		}
	}

	private final Path file;
	private final Map<String, Entry> entries = new ConcurrentHashMap<>();
	private volatile boolean dirty;
	private long lastSaveMs;

	public PlacedTracker(Path file) {
		this.file = file;
		load();
	}

	public synchronized void load() {
		if (!Files.exists(file)) return;
		try {
			JsonObject root = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
			JsonObject players = root.getAsJsonObject("players");
			if (players == null) return;
			for (Map.Entry<String, JsonElement> e : players.entrySet()) {
				if (!e.getValue().isJsonObject()) continue;
				JsonObject o = e.getValue().getAsJsonObject();
				String name = o.has("name") ? o.get("name").getAsString() : e.getKey();
				long placed = o.has("placed") ? o.get("placed").getAsLong() : 0L;
				long seen = o.has("lastPlacedMs") ? o.get("lastPlacedMs").getAsLong() : 0L;
				entries.put(e.getKey(), new Entry(e.getKey(), name, Math.max(0L, placed), seen));
			}
		} catch (Exception e) {
			ClaimMap.LOGGER.warn("[placed] Could not load {}: {}", file, e.getMessage());
		}
	}

	public synchronized void save() {
		try {
			if (file.getParent() != null) Files.createDirectories(file.getParent());
			JsonObject root = new JsonObject();
			root.addProperty("version", 1);
			JsonObject players = new JsonObject();
			for (Entry en : entries.values()) {
				JsonObject o = new JsonObject();
				o.addProperty("name", en.name);
				o.addProperty("placed", en.placed);
				o.addProperty("lastPlacedMs", en.lastPlacedMs);
				players.add(en.uuid, o);
			}
			root.add("players", players);
			Path tmp = file.resolveSibling("places.json.tmp");
			Files.writeString(tmp, GSON.toJson(root), StandardCharsets.UTF_8);
			Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
			dirty = false;
			lastSaveMs = System.currentTimeMillis();
		} catch (IOException e) {
			ClaimMap.LOGGER.warn("[placed] Could not save {}: {}", file, e.getMessage());
		}
	}

	/** Records one successfully placed block for {@code player}. */
	public void record(ServerPlayer player) {
		record(player.getUUID(), player.getScoreboardName());
	}

	/** Records one successfully placed block for a raw uuid + name. */
	public void record(UUID uuid, String name) {
		if (uuid == null) return;
		long now = System.currentTimeMillis();
		Entry en = entries.computeIfAbsent(uuid.toString(), k -> new Entry(k, name, 0L, now));
		if (name != null && !name.isBlank()) en.name = name;
		en.placed++;
		en.lastPlacedMs = now;
		dirty = true;
	}

	/** Debounced, periodic flush so a crash loses at most {@value #SAVE_INTERVAL_MS} ms of counts. */
	public void tick(MinecraftServer server) {
		if (server.getTickCount() % 20 != 0) return;
		if (!dirty) return;
		if (System.currentTimeMillis() - lastSaveMs >= SAVE_INTERVAL_MS) {
			save();
		}
	}

	public long placedOf(UUID uuid) {
		if (uuid == null) return 0L;
		Entry en = entries.get(uuid.toString());
		return en == null ? 0L : en.placed;
	}
}
