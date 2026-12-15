package studio.timeandtime.claimmap.antixray;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Sends small sealed air pockets under the surface as stone.
 *
 * <p>A freecam or a wall-hack does not only look for ores: the empty space
 * around a mined shaft tells the cheater exactly where the real caves - and
 * therefore the ores - are, without digging anything. Sending those pockets as
 * stone hides that map.
 *
 * <p>Only reads the live world, never writes to it: the caller passes a copy of
 * the section and this class fills that copy, exactly like the ore pass does.
 *
 * <p>Reachability is the hard constraint. Filling walkable air would make the
 * client collide with an invisible wall, so a pocket is only filled when opaque
 * rock seals it on all six sides within {@code antiXrayFillTunnelsDepth} blocks.
 * With the default depth of one that is a fully enclosed single block: a
 * vanilla player can neither stand in it nor walk into it. Air above the
 * column's surface is never filled (it is the sky), and a chunk a player's body
 * currently occupies is skipped by {@link AntiXrayEngine}.
 *
 * <p>Every decision is delegated to {@link AntiXrayTunnelFillPolicy}, so the
 * rules are unit-tested without a running server. Reads stay inside the
 * already-copied section whenever possible: crossing a border goes to the
 * adjacent section or chunk that is already in memory, never to a world lookup
 * that could force a chunk load.
 */
final class AntiXrayTunnelFiller {

	private AntiXrayTunnelFiller() {
	}

	/**
	 * Fills sealed pockets of {@code section} into a copy.
	 *
	 * <p>{@code copy} may be {@code null}, in which case one is created on the
	 * first pocket that is actually filled: a section with nothing to hide is
	 * never copied, so the packet path stays as cheap as it was before this
	 * feature existed. When the ore pass already made a copy, the same copy is
	 * reused so both passes end up in one packet.
	 *
	 * @param level          the live level of the chunk
	 * @param chunk          the live chunk (base world coordinates, heightmaps)
	 * @param section        the live section being serialized
	 * @param sectionIndex   index of {@code section} in {@code chunk.getSections()}
	 * @param copy           the writer's copy so far, or {@code null}
	 * @param sectionBottomY world Y of {@code ly == 0}
	 * @param pal            shared lookup tables
	 * @param depth          how far rock must seal a pocket (1-4)
	 * @param maxWorldY      {@code antiXrayMaxY}: nothing above this is filled
	 * @return the copy (new or the one passed in), or {@code null} when nothing
	 *         needed filling
	 */
	static LevelChunkSection fill(ServerLevel level, LevelChunk chunk, LevelChunkSection section,
			int sectionIndex, LevelChunkSection copy, int sectionBottomY, AntiXrayPalette pal,
			int depth, int maxWorldY) {
		int maxLocalY = Math.min(15, maxWorldY - sectionBottomY);
		if (maxLocalY < 0) return null;
		// A section with no air at all has nothing to fill; skip before any rays.
		if (!section.maybeHas(BlockState::isAir)) return null;

		Neighbourhood hood = new Neighbourhood(level, chunk, sectionIndex);
		int baseX = chunk.getPos().getMinBlockX();
		int baseZ = chunk.getPos().getMinBlockZ();
		boolean isNether = level.dimension() == Level.NETHER;

		// Air above the column's surface is the sky, not a hidden pocket; the
		// heightmap makes that a single lookup instead of a rock test.
		int[] surfaceY = new int[256];
		for (int lz = 0; lz < 16; lz++) {
			for (int lx = 0; lx < 16; lx++) {
				surfaceY[lz * 16 + lx] = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, lx, lz);
			}
		}

		for (int ly = 0; ly <= maxLocalY; ly++) {
			int wy = sectionBottomY + ly;
			BlockState fillStone = pal.baseStone(isNether, wy);
			for (int lz = 0; lz < 16; lz++) {
				for (int lx = 0; lx < 16; lx++) {
					// Only plain air: never a fluid, never a block entity.
					if (!section.getBlockState(lx, ly, lz).isAir()) continue;
					if (wy >= surfaceY[lz * 16 + lx]) continue;
					if (AntiXrayUpdater.isRevealed(level, BlockPos.asLong(baseX + lx, wy, baseZ + lz))) {
						continue;
					}
					if (!AntiXrayTunnelFillPolicy.shouldFill(true, true, true, wy <= maxWorldY,
							false, sealedDepth(hood, pal, lx, ly, lz, depth), depth)) {
						continue;
					}
					if (copy == null) copy = section.copy();
					// Write into the copied PalettedContainer directly: a copy has
					// no mixin state, so setBlockState must not be used here.
					copy.getStates().set(lx, ly, lz, fillStone);
				}
			}
		}
		return copy;
	}

	/**
	 * The largest distance to opaque rock over the six axes, or {@code -1} as
	 * soon as one axis has no rock within {@code depth} blocks (an open pocket).
	 */
	private static int sealedDepth(Neighbourhood hood, AntiXrayPalette pal,
			int lx, int ly, int lz, int depth) {
		int worst = 1;
		for (Direction dir : Direction.values()) {
			int found = AntiXrayTunnelFillPolicy.depthOfAxis(depth,
					distanceToRock(hood, pal, lx, ly, lz, dir, depth));
			if (found < 0) return -1;
			if (found > worst) worst = found;
		}
		return worst;
	}

	/**
	 * Distance to the first non-air block along one axis (1..{@code depth}), or
	 * {@code -1} when the ray stays in air or meets a block that is not opaque
	 * rock. Water and lava mean a real open cave, so they stop the fill.
	 */
	private static int distanceToRock(Neighbourhood hood, AntiXrayPalette pal,
			int lx, int ly, int lz, Direction dir, int depth) {
		for (int step = 1; step <= depth; step++) {
			BlockState neighbour = hood.stateAt(lx + dir.getStepX() * step,
					ly + dir.getStepY() * step, lz + dir.getStepZ() * step);
			if (neighbour == null) return -1;
			if (neighbour.isAir()) continue;
			return pal.isOpaque(neighbour) ? step : -1;
		}
		return -1;
	}

	/**
	 * Section-local reads over this chunk and its four horizontal neighbours,
	 * resolved once per section instead of once per block. Unloaded neighbours
	 * read as {@code null}, which the policy treats as "not rock" so a chunk
	 * stuck behind unloaded terrain is never filled against nothing.
	 */
	private static final class Neighbourhood {
		private final LevelChunkSection[] own;
		private final int index;
		private final LevelChunkSection[] north;
		private final LevelChunkSection[] south;
		private final LevelChunkSection[] west;
		private final LevelChunkSection[] east;

		Neighbourhood(ServerLevel level, LevelChunk chunk, int index) {
			this.own = chunk.getSections();
			this.index = index;
			int cx = chunk.getPos().x();
			int cz = chunk.getPos().z();
			this.north = sectionsOf(level, cx, cz - 1);
			this.south = sectionsOf(level, cx, cz + 1);
			this.west = sectionsOf(level, cx - 1, cz);
			this.east = sectionsOf(level, cx + 1, cz);
		}

		private static LevelChunkSection[] sectionsOf(ServerLevel level, int cx, int cz) {
			LevelChunk neighbour = level.getChunkSource().getChunkNow(cx, cz);
			return neighbour == null ? null : neighbour.getSections();
		}

		/** State at section-local coordinates that may leave this section. */
		BlockState stateAt(int lx, int ly, int lz) {
			int dy = Math.floorDiv(ly, 16);
			int dx = Math.floorDiv(lx, 16);
			int dz = Math.floorDiv(lz, 16);
			LevelChunkSection[] target;
			if (dx == 0 && dz == 0) {
				target = own;
			} else if (dx == 0 && dz == -1) {
				target = north;
			} else if (dx == 0 && dz == 1) {
				target = south;
			} else if (dx == -1 && dz == 0) {
				target = west;
			} else if (dx == 1 && dz == 0) {
				target = east;
			} else {
				return null; // a diagonal step never happens on an axis ray
			}
			if (target == null) return null;
			int y = index + dy;
			if (y < 0 || y >= target.length) return null;
			LevelChunkSection sec = target[y];
			if (sec == null || sec.hasOnlyAir()) return null;
			return sec.getBlockState(lx & 15, ly & 15, lz & 15);
		}
	}
}
