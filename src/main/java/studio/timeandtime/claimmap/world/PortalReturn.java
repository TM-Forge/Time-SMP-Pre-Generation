package studio.timeandtime.claimmap.world;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.StandardCopyOption;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Remembers, per player, the portal they last walked into when travelling to a
 * Nether/The End dimension, so the trip back can put them on the exact portal
 * they used to leave — in the world they came from — instead of a fresh portal
 * or the world spawn.
 *
 * <p>One entry per player, written when a Nether/End portal starts the trip and
 * removed the first time the matching return portal is used. The record is
 * persisted to {@code config/timesmp/portal_returns.json} so a server restart
 * while a player is away does not lose it; if no record exists the portal falls
 * back to its normal rules (a ranked fallback, never a crash).
 */
public final class PortalReturn {
	/**
	 * One recorded trip.
	 *
	 * @param originDim  dimension the player left from ({@code timesmp:find},
	 *                   {@code minecraft:overworld}, …)
	 * @param enteredDim dimension the portal led to (the Nether/End they entered)
	 * @param x y z      the portal block they stood in, in {@code originDim}
	 * @param yaw pitch  the direction the player faced when entering
	 * @param arriveX arriveY arriveZ the portal block they actually landed in,
	 *                   or {@code 0,0,0} until the arrival is known
	 */
	public record Entry(String originDim, String enteredDim, int x, int y, int z, float yaw, float pitch,
			int arriveX, int arriveY, int arriveZ) {
		public BlockPos pos() {
			return new BlockPos(x, y, z);
		}

		/** The portal the player arrived through, or {@code null} when unset. */
		public BlockPos arrival() {
			return arriveX == 0 && arriveY == 0 && arriveZ == 0 ? null : new BlockPos(arriveX, arriveY, arriveZ);
		}

		public Entry withArrival(BlockPos arrived) {
			return arrived == null ? this : new Entry(originDim, enteredDim, x, y, z, yaw, pitch,
					arrived.getX(), arrived.getY(), arrived.getZ());
		}

		public boolean originIs(ResourceKey<Level> key) {
			return key != null && originDim.equals(key.identifier().toString());
		}

		public boolean enteredIs(ResourceKey<Level> key) {
			return key != null && enteredDim.equals(key.identifier().toString());
		}
	}

	private static final Logger LOGGER = LoggerFactory.getLogger("timesmp-portals");
	private static final Map<UUID, Entry> ENTRIES = new ConcurrentHashMap<>();
	private static final Path FILE = Path.of("config", "timesmp", "portal_returns.json");
	private static volatile boolean loaded;

	private PortalReturn() {
	}

	/** Records (or overwrites) the trip a portal just started for a player. */
	public static void record(ServerPlayer player, ResourceKey<Level> origin, ResourceKey<Level> entered,
			BlockPos pos, float yaw, float pitch) {
		if (player == null || origin == null || entered == null || pos == null) return;
		ensureLoaded();
		ENTRIES.put(player.getUUID(), new Entry(origin.identifier().toString(), entered.identifier().toString(),
				pos.getX(), pos.getY(), pos.getZ(), yaw, pitch, 0, 0, 0));
		save();
	}

	/**
	 * Remembers the portal the player actually landed on after a trip. The
	 * return trip is only allowed from that portal: walking into a different
	 * portal in the Nether/End must take the player where <em>that</em> portal
	 * leads, not back to the one they happened to use last time.
	 */
	public static void recordArrival(ServerPlayer player, BlockPos arrived) {
		if (player == null || arrived == null) return;
		ensureLoaded();
		Entry current = ENTRIES.get(player.getUUID());
		if (current == null) return;
		Entry updated = current.withArrival(arrived);
		if (updated.equals(current)) return;
		ENTRIES.put(player.getUUID(), updated);
		save();
	}

	/** The trip recorded for a player, or {@code null} when there is none. */
	public static Entry peek(ServerPlayer player) {
		if (player == null) return null;
		ensureLoaded();
		return ENTRIES.get(player.getUUID());
	}

	/** Takes the recorded trip and forgets it (used by the return portal once). */
	public static Entry consume(ServerPlayer player) {
		if (player == null) return null;
		ensureLoaded();
		Entry entry = ENTRIES.remove(player.getUUID());
		if (entry != null) save();
		return entry;
	}

	/** Forgets a player's recorded trip (nothing to return to). */
	public static void clear(ServerPlayer player) {
		if (player != null && ENTRIES.remove(player.getUUID()) != null) save();
	}

	/**
	 * True when {@code pos} is the portal recorded as {@code arrival}: the same
	 * block, or the neighbour block of a 2-wide portal (the player is recorded
	 * where their feet were when it fired, which can be the block beside the
	 * one that fires the exit). Pure and unit-tested: getting this wrong either
	 * sends a player back from a portal they never entered or strands them in a
	 * portal that "does nothing".
	 */
	public static boolean samePortal(BlockPos recorded, BlockPos pos) {
		if (recorded == null || pos == null) return false;
		if (recorded.equals(pos)) return true;
		int dx = Math.abs(recorded.getX() - pos.getX());
		int dy = Math.abs(recorded.getY() - pos.getY());
		int dz = Math.abs(recorded.getZ() - pos.getZ());
		return dy <= 1 && dx + dz <= 1;
	}

	private static synchronized void ensureLoaded() {
		if (loaded) return;
		loaded = true;
		if (!Files.exists(FILE)) return;
		try {
			String json = Files.readString(FILE, StandardCharsets.UTF_8);
			JsonObject root = JsonParser.parseString(json).getAsJsonObject();
			for (Map.Entry<String, JsonElement> e : root.entrySet()) {
				if (!e.getValue().isJsonObject()) continue;
				JsonObject o = e.getValue().getAsJsonObject();
				ENTRIES.put(UUID.fromString(e.getKey()), new Entry(
						o.get("origin").getAsString(),
						o.get("entered").getAsString(),
						o.get("x").getAsInt(),
						o.get("y").getAsInt(),
						o.get("z").getAsInt(),
						o.get("yaw").getAsFloat(),
						o.get("pitch").getAsFloat(),
						o.has("arriveX") ? o.get("arriveX").getAsInt() : 0,
						o.has("arriveY") ? o.get("arriveY").getAsInt() : 0,
						o.has("arriveZ") ? o.get("arriveZ").getAsInt() : 0));
			}
		} catch (Exception e) {
			LOGGER.warn("[portals] Could not read {}: {}", FILE, e.getMessage());
		}
	}

	private static synchronized void save() {
		if (!loaded) return;
		try {
			JsonObject root = new JsonObject();
			for (Map.Entry<UUID, Entry> e : ENTRIES.entrySet()) {
				Entry v = e.getValue();
				JsonObject o = new JsonObject();
				o.addProperty("origin", v.originDim());
				o.addProperty("entered", v.enteredDim());
				o.addProperty("x", v.x());
				o.addProperty("y", v.y());
				o.addProperty("z", v.z());
				o.addProperty("yaw", v.yaw());
				o.addProperty("pitch", v.pitch());
				o.addProperty("arriveX", v.arriveX());
				o.addProperty("arriveY", v.arriveY());
				o.addProperty("arriveZ", v.arriveZ());
				root.add(e.getKey().toString(), o);
			}
			Files.createDirectories(FILE.getParent());
			Path tmp = FILE.resolveSibling(FILE.getFileName() + ".tmp");
			Files.writeString(tmp, root.toString(), StandardCharsets.UTF_8);
			try {
				Files.move(tmp, FILE, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
			} catch (AtomicMoveNotSupportedException e) {
				Files.move(tmp, FILE, StandardCopyOption.REPLACE_EXISTING);
			}
		} catch (Exception e) {
			LOGGER.warn("[portals] Could not save {}: {}", FILE, e.getMessage());
		}
	}
}
