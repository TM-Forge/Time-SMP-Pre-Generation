package studio.timeandtime.claimmap.antixray;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import studio.timeandtime.claimmap.ClaimMap;

/**
 * Forces real block updates to tracking players whenever a block is broken,
 * attacked, or exploded so hidden ores immediately reveal their true state.
 */
public final class AntiXrayUpdater {
	private AntiXrayUpdater() {
	}

	/**
	 * True when {@code y} is inside the world's build height. Callers must skip
	 * positions where this is false: {@code ServerChunkCache.blockChanged} feeds
	 * the Y straight into {@code ChunkHolder.blockChanged}, which indexes its
	 * per-section set array and throws {@code ArrayIndexOutOfBoundsException}
	 * (e.g. "Index -1 out of bounds for length 24") for a Y below the world floor.
	 */
	public static boolean withinBuildHeight(int y, int minY, int maxY) {
		return y >= minY && y < maxY;
	}

	public static void revealAround(ServerLevel level, BlockPos center, int radius) {
		if (level == null || center == null || radius < 1) return;
		var cfg = ClaimMap.activeConfig();
		if (cfg == null || !cfg.antiXrayEnabled || cfg.antiXrayMode <= 0) return;
		// A mined/exploded block can open or seal the region the freecam guard
		// reasons about; let viewers near it re-send their chunks with fresh fill.
		AntiXrayEngine engine = ClaimMap.antiXray();
		if (engine != null) engine.onBlockChanged(level, center);
		int r = Math.min(3, radius);
		int minY = level.getMinY();
		int maxY = level.getMaxY();
		int cx = center.getX();
		int cy = center.getY();
		int cz = center.getZ();
		BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
		var chunkSource = level.getChunkSource();
		for (int dx = -r; dx <= r; dx++) {
			for (int dy = -r; dy <= r; dy++) {
				int y = cy + dy;
				// Breaking a block near the world floor (e.g. bedrock at y=-63)
				// used to scan past the bottom and crash the server tick.
				if (!withinBuildHeight(y, minY, maxY)) continue;
				for (int dz = -r; dz <= r; dz++) {
					if (dx == 0 && dy == 0 && dz == 0) continue;
					if (Math.abs(dx) + Math.abs(dy) + Math.abs(dz) > r) continue;
					cursor.set(cx + dx, y, cz + dz);
					chunkSource.blockChanged(cursor);
				}
			}
		}
	}
}
