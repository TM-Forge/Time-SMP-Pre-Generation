package studio.timeandtime.claimmap.world;

/**
 * One place that turns a dimension id into the short, grouped label shown in
 * the tab list and on the dashboard.
 *
 * <p>Players need to see at a glance <em>which</em> world each name belongs to,
 * and the Nether and the End must not be folded into the overworld count. The
 * rules are pure string handling so they can be unit-tested without a running
 * server:
 *
 * <ul>
 *   <li>{@code lobby} - the lobby itself</li>
 *   <li>{@code main} - the shared overworld</li>
 *   <li>{@code nether} - the shared Nether ({@code minecraft:the_nether})</li>
 *   <li>{@code end} - the shared End ({@code minecraft:the_end})</li>
 *   <li>{@code <world>} - a managed world's own overworld dimension</li>
 *   <li>{@code <world>:nether} / {@code <world>:end} - that world's own pair</li>
 * </ul>
 *
 * <p>Game rules here are about presentation only: the labels never decide which
 * dimension a teleport lands in, so a typo can never send a player somewhere
 * unexpected.
 */
public final class DimensionLabel {

	public static final String LOBBY = "lobby";
	public static final String MAIN = "main";
	public static final String NETHER = "nether";
	public static final String END = "end";

	private static final String CUSTOM_NAMESPACE = "timesmp";
	private static final String NETHER_SUFFIX = "_nether";
	private static final String END_SUFFIX = "_end";

	private DimensionLabel() {
	}

	/**
	 * Group label of a dimension.
	 *
	 * @param dimensionId full id such as {@code minecraft:the_nether}
	 * @param lobby       whether the server treats this level as the lobby
	 */
	public static String of(String dimensionId, boolean lobby) {
		if (lobby) return LOBBY;
		if (dimensionId == null || dimensionId.isBlank()) return "unknown";
		String namespace;
		String path;
		int colon = dimensionId.indexOf(':');
		if (colon < 0) {
			namespace = "minecraft";
			path = dimensionId;
		} else {
			namespace = dimensionId.substring(0, colon);
			path = dimensionId.substring(colon + 1);
		}
		path = path.trim();
		if (namespace.equals("minecraft")) {
			return switch (path) {
				case "overworld" -> MAIN;
				case "the_nether" -> NETHER;
				case "the_end" -> END;
				default -> path.isEmpty() ? "unknown" : path;
			};
		}
		if (namespace.equals(CUSTOM_NAMESPACE)) {
			if (path.equals(LOBBY)) return LOBBY;
			if (path.endsWith(NETHER_SUFFIX)) {
				return path.substring(0, path.length() - NETHER_SUFFIX.length()) + ":" + NETHER;
			}
			if (path.endsWith(END_SUFFIX)) {
				return path.substring(0, path.length() - END_SUFFIX.length()) + ":" + END;
			}
			return path.isEmpty() ? "unknown" : path;
		}
		// A datapack dimension keeps its namespace so two worlds with the same
		// path never look identical in the tab list.
		return namespace + ":" + path;
	}

	/** Section-sign colour for a group label. */
	public static String color(String label) {
		if (LOBBY.equals(label)) return "§e";
		if (MAIN.equals(label)) return "§a";
		if (NETHER.equals(label)) return "§c";
		if (END.equals(label)) return "§5";
		if (isNether(label)) return "§c";
		if (isEnd(label)) return "§5";
		return "§b";
	}

	/**
	 * Sort order: lobby, main, the Nether, the End, then managed worlds by name.
	 * Nether and End always sit directly under their own world group, so the
	 * tab list reads "main / nether / end" and then "alpha / alpha:nether".
	 */
	public static int order(String label) {
		if (LOBBY.equals(label)) return 0;
		if (MAIN.equals(label)) return 1;
		if (NETHER.equals(label)) return 2;
		if (END.equals(label)) return 3;
		return 4 + Math.floorMod(label == null ? 0 : label.hashCode(), 100_000);
	}

	/** Whether the label is a Nether (shared or a managed world's own). */
	public static boolean isNether(String label) {
		return NETHER.equals(label) || (label != null && label.endsWith(":" + NETHER));
	}

	/** Whether the label is an End (shared or a managed world's own). */
	public static boolean isEnd(String label) {
		return END.equals(label) || (label != null && label.endsWith(":" + END));
	}
}
