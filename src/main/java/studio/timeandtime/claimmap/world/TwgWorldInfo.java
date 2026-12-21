package studio.timeandtime.claimmap.world;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.File;
import java.io.FileReader;
import java.util.Locale;

/**
 * Read-only view of a Time WorldGen ({@code twg}) managed world, as written by
 * the twg mod into {@code <world>/data/twg/world.json}.
 *
 * <p>Used by pregen so a twg world is planned with its real height (2112)
 * instead of the vanilla 384 assumption. Deliberately tolerant: any missing or
 * broken file/field yields {@link #NONE}, so a non-twg world behaves exactly as
 * before this class existed.
 */
public final class TwgWorldInfo {
	public static final TwgWorldInfo NONE = new TwgWorldInfo(null, -64, 384, 320, 320, 0L);

	private final String bundle;
	private final int minY;
	private final int height;
	private final int logicalHeight;
	private final int buildTopY;
	private final long manifestAgeMs;

	private TwgWorldInfo(String bundle, int minY, int height, int logicalHeight, int buildTopY, long manifestAgeMs) {
		this.bundle = bundle;
		this.minY = minY;
		this.height = height;
		this.logicalHeight = logicalHeight;
		this.buildTopY = buildTopY;
		this.manifestAgeMs = manifestAgeMs;
	}

	/**
	 * Loads {@code <worldRoot>/data/twg/world.json}.
	 *
	 * @param worldRoot the world folder (e.g. {@code world_twg})
	 * @return the pin info, or {@link #NONE} when the world is not managed by twg
	 */
	public static TwgWorldInfo read(File worldRoot) {
		if (worldRoot == null) return NONE;
		File pin = new File(new File(worldRoot, "data"), "twg/world.json");
		if (!pin.isFile()) return NONE;
		try (FileReader reader = new FileReader(pin)) {
			JsonObject o = JsonParser.parseReader(reader).getAsJsonObject();
			return new TwgWorldInfo(
					o.has("bundle") ? o.get("bundle").getAsString() : "twg",
					o.has("min_y") ? o.get("min_y").getAsInt() : -64,
					o.has("height") ? o.get("height").getAsInt() : 384,
					o.has("logical_height") ? o.get("logical_height").getAsInt() : 384,
					o.has("build_top_y") ? o.get("build_top_y").getAsInt() : 320,
					pin.lastModified());
		} catch (Exception e) {
			return NONE;
		}
	}

	public boolean isTwg() {
		return bundle != null;
	}

	/** Total vertical block span, used for disk estimates. */
	public String bundle() {
		return bundle;
	}

	public int minY() {
		return minY;
	}

	public int height() {
		return height;
	}

	public int logicalHeight() {
		return logicalHeight;
	}

	public int buildTopY() {
		return buildTopY;
	}

	/** True when the pin file changed after {@code sinceMs} (likely an MC bump rewrite). */
	public boolean changedSince(long sinceMs) {
		return manifestAgeMs > sinceMs;
	}

	/**
	 * Reads the pin of the world that owns {@code level}. The pin lives at the
	 * world root next to {@code level.dat}, which is not always the dimension
	 * folder, so this tries the server world path and then its parent.
	 */
	public static TwgWorldInfo forLevel(Object server, Object level) {
		try {
			File root = ((net.minecraft.server.MinecraftServer) server)
					.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT).toFile();
			TwgWorldInfo direct = read(root);
			if (direct.isTwg()) return direct;
			File parent = root.getParentFile();
			if (parent != null) {
				TwgWorldInfo sibling = read(parent);
				if (sibling.isTwg()) return sibling;
			}
		} catch (Throwable ignored) {
			// A missing API must never break pregen.
		}
		return NONE;
	}

	/** One-line description for command output and logs. */
	public String describe() {
		if (!isTwg()) return "non-twg world (height " + height + ")";
		return String.format(Locale.ROOT, "twg bundle=%s height=%d (min_y=%d, build_top_y=%d)",
				bundle, height, minY, buildTopY);
	}
}
