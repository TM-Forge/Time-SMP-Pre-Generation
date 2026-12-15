package studio.timeandtime.claimmap.world;

import net.minecraft.resources.Identifier;
import net.minecraft.world.level.Level;

/**
 * One place that turns a level into the short names used across the mod
 * (tab list, status dashboard, logs).
 *
 * <p>Dimension ids are grouped by {@link DimensionLabel}, which is unit-tested:
 * the shared Nether is {@code nether}, the shared End is {@code end} and a
 * managed world's own pair becomes {@code <world>:nether} / {@code <world>:end}
 * instead of colliding with the shared ones.
 */
public final class WorldLabels {
	private WorldLabels() {
	}

	/** Short label: {@code lobby}, {@code main}, {@code nether}, {@code end}, ... */
	public static String label(Level level) {
		if (level == null) return "unknown";
		return DimensionLabel.of(id(level), WorldManager.isLobby(level));
	}

	/** Full dimension id, for example {@code timesmp:lobby}. */
	public static String id(Level level) {
		if (level == null) return "unknown";
		Identifier id = level.dimension().identifier();
		return id.toString();
	}

	/** Section-sign colour for this level's group label. */
	public static String color(Level level) {
		if (level == null) return "§7";
		return DimensionLabel.color(label(level));
	}

	/** Sort order for this level's group label. */
	public static int order(Level level) {
		if (level == null) return Integer.MAX_VALUE;
		return DimensionLabel.order(label(level));
	}
}
