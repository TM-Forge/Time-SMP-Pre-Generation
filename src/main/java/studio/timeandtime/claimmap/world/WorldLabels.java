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

	/**
	 * The {dimension, world} pair a player is standing in, as shown before the
	 * name in the tab list.
	 *
	 * <p>A plain overworld is just its own world, so {@code main} and
	 * {@code find} have no second part. The Nether and the End of a world carry
	 * that world's name, so a player mining in main's Nether reads
	 * {@code [nether][main]} and one in find's End reads {@code [the end][find]}.
	 * Without the second part the tab list could not tell main's Nether from
	 * find's Nether.
	 *
	 * @return {@code {dimension, world}}, both already short labels
	 */
	public static String[] parts(String label) {
		if (label == null || label.isBlank()) return new String[] {"main", "main"};
		// The shared Nether/End always belong to the main world.
		if (DimensionLabel.NETHER.equals(label) || DimensionLabel.END.equals(label)) {
			return new String[] {label, DimensionLabel.MAIN};
		}
		int colon = label.indexOf(':');
		if (colon > 0) {
			String dimension = label.substring(colon + 1);
			return new String[] {dimension, label.substring(0, colon)};
		}
		return new String[] {label, label};
	}

	/** Tab-list prefix, for example {@code §c[nether]§a[main] §f} or {@code §a[main] §f}. */
	public static String prefix(Level level) {
		if (level == null) return "§7[unknown] §f";
		return prefixFor(label(level));
	}

	/**
	 * The same prefix from an already-computed short label, so the format is
	 * unit-tested without a running server.
	 */
	public static String prefixFor(String label) {
		if (label == null || label.isBlank()) return "§7[unknown] §f";
		return prefixForParts(parts(label));
	}

	private static String prefixForParts(String[] parts) {
		StringBuilder out = new StringBuilder();
		out.append(DimensionLabel.color(parts[0])).append('[').append(displayDimension(parts[0])).append(']');
		if (!parts[0].equals(parts[1])) {
			out.append(DimensionLabel.color(parts[1])).append('[').append(parts[1]).append(']');
		}
		return out.append(" §f").toString();
	}

	/** The End reads as a two-word name in the tab list; the rest keep their label. */
	private static String displayDimension(String dimension) {
		return DimensionLabel.END.equals(dimension) ? "the end" : dimension;
	}
}
