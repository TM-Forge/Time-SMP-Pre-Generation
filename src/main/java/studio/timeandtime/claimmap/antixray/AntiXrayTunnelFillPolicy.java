package studio.timeandtime.claimmap.antixray;

import java.util.ArrayDeque;
import java.util.BitSet;

/**
 * Pure, testable core of "fill enclosed pockets with fake stone".
 *
 * <p>A wall-hack does not only read ores: the shape of the air around a mined
 * shaft tells it where the real caves — and therefore the ores — are. This masks
 * the <em>enclosed</em> air so a camera flying through rock sees solid ground,
 * while every piece of air a player can actually reach stays exactly as it is.
 *
 * <p>The rule is a flood fill, the same one Orebfuscator uses: start from the
 * section faces (which are open by definition) and walk every cell a body could
 * reach. Anything left unvisited is enclosed, so no vanilla player can walk into
 * it and drawing stone there costs nothing. The fill also gives the reachability
 * guarantee for free — it is not a heuristic.
 *
 * <p>Two masks, not one, because "can a body get here" and "may we draw stone
 * here" are different questions:
 * <ul>
 *   <li>{@code passable} — the flood fill travels through these. It includes the
 *   air we will never fill: sky above the surface, anything above
 *   {@code antiXrayMaxY}, and block cells a player already had revealed. If
 *   those were not passable, a pocket next to them would look sealed.</li>
 *   <li>{@code fillable} — the subset we are allowed to replace with stone:
 *   underground air only. Fluids are passable but never fillable, so an air
 *   pocket in an underwater cave stays air.</li>
 * </ul>
 *
 * <p>Work is bounded on purpose: a section that is mostly open air would make the
 * flood fill visit everything, so a visit budget aborts the pass early and
 * nothing is filled. That keeps the cost of a busy chunk (a big cave, a large
 * dug-out room) at the budget instead of 4096 rays.
 */
public final class AntiXrayTunnelFillPolicy {

	/** Upper bound on flood-fill cells visited per section. */
	public static final int DEFAULT_BUDGET = 4096;

	private AntiXrayTunnelFillPolicy() {
	}

	/**
	 * The outcome of one section pass.
	 *
	 * @param fill   16x16x16 mask of cells to replace with stone; never null
	 * @param cells  the number of cells that would be filled
	 * @param aborted true when the budget stopped the pass, so {@code fill} is
	 *                empty and the caller must leave the section untouched
	 */
	public record Result(BitSet fill, int cells, boolean aborted) {
		public static final Result NONE = new Result(new BitSet(0), 0, false);

		public boolean isEmpty() {
			return cells == 0;
		}
	}

	/**
	 * Runs the flood fill over one 16x16x16 section.
	 *
	 * @param passable cells a body could travel through (air, fluids, sky)
	 * @param fillable the subset of {@code passable} that may be drawn over
	 * @param budget   maximum cells the flood fill may visit
	 * @param protect  optional per-cell mask that must never be filled (the
	 *                 bubble around a player's body); may be {@code null}
	 */
	public static Result analyse(boolean[][][] passable, boolean[][][] fillable, int budget,
			boolean[][][] protect) {
		if (passable == null || fillable == null) return Result.NONE;
		int limit = budget < 1 ? DEFAULT_BUDGET : budget;
		BitSet open = new BitSet(4096);
		ArrayDeque<Integer> queue = new ArrayDeque<>();
		int visited = 0;

		// Seed from every passable cell on the six faces: a face touches the
		// outside of the section, so anything there is reachable from beyond it.
		for (int y = 0; y < 16; y++) {
			for (int z = 0; z < 16; z++) {
				seedIfPassable(0, y, z, passable, open, queue);
				seedIfPassable(15, y, z, passable, open, queue);
			}
		}
		for (int x = 0; x < 16; x++) {
			for (int z = 0; z < 16; z++) {
				seedIfPassable(x, 0, z, passable, open, queue);
				seedIfPassable(x, 15, z, passable, open, queue);
			}
		}
		for (int x = 0; x < 16; x++) {
			for (int y = 0; y < 16; y++) {
				seedIfPassable(x, y, 0, passable, open, queue);
				seedIfPassable(x, y, 15, passable, open, queue);
			}
		}

		visited = open.cardinality();
		while (!queue.isEmpty()) {
			int cell = queue.poll();
			int x = cell & 15;
			int y = (cell >> 4) & 15;
			int z = (cell >> 8) & 15;
			// Six-connected only: diagonal air does not connect two spaces a body
			// could walk between, so a diagonal touch must not open a pocket.
			for (int[] d : NEIGHBOURS) {
				int nx = x + d[0];
				int ny = y + d[1];
				int nz = z + d[2];
				if (nx < 0 || nx > 15 || ny < 0 || ny > 15 || nz < 0 || nz > 15) continue;
				if (!passable[nx][ny][nz]) continue;
				int key = index(nx, ny, nz);
				if (open.get(key)) continue;
				open.set(key);
				visited++;
				if (visited > limit) {
					return new Result(new BitSet(0), 0, true);
				}
				queue.add(key);
			}
		}

		BitSet fill = new BitSet(4096);
		int cells = 0;
		for (int x = 0; x < 16; x++) {
			for (int y = 0; y < 16; y++) {
				for (int z = 0; z < 16; z++) {
					if (!fillable[x][y][z]) continue;
					if (open.get(index(x, y, z))) continue;
					if (protect != null && protect[x][y][z]) continue;
					fill.set(index(x, y, z));
					cells++;
				}
			}
		}
		return new Result(fill, cells, false);
	}

	private static final int[][] NEIGHBOURS = {
			{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}
	};

	private static void seedIfPassable(int x, int y, int z, boolean[][][] passable, BitSet open,
			ArrayDeque<Integer> queue) {
		if (!passable[x][y][z]) return;
		int key = index(x, y, z);
		if (open.get(key)) return;
		open.set(key);
		queue.add(key);
	}

	/** {@code x | y<<4 | z<<8}; the same order every caller uses. */
	public static int index(int x, int y, int z) {
		return (x & 15) | ((y & 15) << 4) | ((z & 15) << 8);
	}
}
