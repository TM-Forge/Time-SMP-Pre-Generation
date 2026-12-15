package studio.timeandtime.claimmap.antixray;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.BitSet;
import java.util.List;

/**
 * Marks enclosed air in a copied section as stone.
 *
 * <p>Reads the <em>live</em> section and writes only into the copy the caller
 * passes in, so neither the chunk in memory nor the saved world is ever touched.
 *
 * <p>The rule lives in {@link AntiXrayTunnelFillPolicy} (a bounded flood fill):
 * air that cannot be reached from the section border is enclosed, so no player
 * can walk into it and drawing stone there costs nothing. Air a player can
 * reach — a cave, a corridor, their own tunnel — is left alone.
 *
 * <p>The flood fill walks through more than it fills. Sky, blocks above
 * {@code antiXrayMaxY}, fluids and blocks a player already had revealed are all
 * <em>passable</em> but never <em>fillable</em>: a pocket next to the open sky is
 * still a pocket (the sky must not make it look reachable from inside the
 * section), yet the sky itself is never drawn over.
 *
 * <p>One extra guard on top of the flood fill: a small bubble around every
 * player's body is never filled, so nothing can ever trap or blind the person
 * standing there.
 */
final class AntiXrayTunnelFiller {

	/** Radius (blocks) around a player's body that is never touched. */
	static final double PLAYER_BUBBLE = 4.0D;

	private AntiXrayTunnelFiller() {
	}

	/**
	 * Fills enclosed pockets of {@code section} into a copy.
	 *
	 * <p>{@code copy} may be {@code null}: one is created on the first pocket
	 * that is actually inside the fill mask, so a section with nothing to mask is
	 * never copied. When the ore pass already made a copy it is reused, so both
	 * passes end up in one packet.
	 *
	 * @param level        the live level of the chunk
	 * @param chunk        the live chunk (base coordinates, heightmap)
	 * @param section      the live section being serialized
	 * @param sectionIndex index of {@code section} in {@code chunk.getSections()}
	 * @param copy         the writer's copy so far, or {@code null}
	 * @param sectionBottomY world Y of {@code ly == 0}
	 * @param pal          shared lookup tables
	 * @param maxWorldY    {@code antiXrayMaxY}: nothing above this is filled
	 * @param players      live player positions to protect; may be empty
	 * @param budget       flood-fill cells allowed per section
	 * @return the copy (new or the one passed in), or {@code null} when nothing
	 *         needed filling
	 */
	static LevelChunkSection fill(ServerLevel level, LevelChunk chunk, LevelChunkSection section,
			int sectionIndex, LevelChunkSection copy, int sectionBottomY, AntiXrayPalette pal,
			int maxWorldY, List<BlockPos> players, int budget) {
		Plan plan = plan(level, chunk, section, sectionBottomY, pal, maxWorldY, players, budget);
		if (plan == null) return null;

		BitSet mask = plan.analyse();
		if (mask == null || mask.isEmpty()) return null;

		boolean isNether = level.dimension() == net.minecraft.world.level.Level.NETHER;
		for (int i = mask.nextSetBit(0); i >= 0; i = mask.nextSetBit(i + 1)) {
			int lx = i & 15;
			int ly = (i >> 4) & 15;
			int lz = (i >> 8) & 15;
			BlockState stone = pal.baseStone(isNether, sectionBottomY + ly);
			if (copy == null) copy = section.copy();
			// Write into the copied PalettedContainer directly: a copy carries no
			// mixin state, so setBlockState must not be used here.
			copy.getStates().set(lx, ly, lz, stone);
		}
		return copy;
	}

	/**
	 * How many cells in this section would be drawn over, without touching
	 * anything. Used by {@code /ac xray probe}.
	 */
	static int count(ServerLevel level, LevelChunk chunk, LevelChunkSection section,
			int sectionBottomY, AntiXrayPalette pal, int maxWorldY, List<BlockPos> players,
			int budget) {
		Plan plan = plan(level, chunk, section, sectionBottomY, pal, maxWorldY, players, budget);
		if (plan == null) return 0;
		BitSet mask = plan.analyse();
		return mask == null ? 0 : mask.cardinality();
	}

	/** The three masks one section needs, before any decision is made. */
	private record Plan(boolean[][][] passable, boolean[][][] fillable, boolean[][][] protect,
			int budget) {

		/** The cells to draw over, or {@code null} when nothing is worth it. */
		BitSet analyse() {
			AntiXrayTunnelFillPolicy.Result result =
					AntiXrayTunnelFillPolicy.analyse(passable, fillable, budget, protect);
			if (result.aborted() || result.isEmpty()) return null;
			return result.fill();
		}
	}

	/** Builds the masks for one section; {@code null} when there is no work. */
	private static Plan plan(ServerLevel level, LevelChunk chunk, LevelChunkSection section,
			int sectionBottomY, AntiXrayPalette pal, int maxWorldY, List<BlockPos> players,
			int budget) {
		if (section == null || section.hasOnlyAir()) return null;
		int baseX = chunk.getPos().getMinBlockX();
		int baseZ = chunk.getPos().getMinBlockZ();

		boolean[][][] passable = new boolean[16][16][16];
		boolean[][][] fillable = new boolean[16][16][16];
		boolean[][][] protect = new boolean[16][16][16];
		int fillableCount = 0;

		for (int ly = 0; ly < 16; ly++) {
			int wy = sectionBottomY + ly;
			boolean belowCeiling = wy <= maxWorldY;
			for (int lz = 0; lz < 16; lz++) {
				int wz = baseZ + lz;
				for (int lx = 0; lx < 16; lx++) {
					BlockState state = section.getBlockState(lx, ly, lz);
					int wx = baseX + lx;
					if (state.isAir()) {
						passable[lx][ly][lz] = true;
						if (!belowCeiling) continue;
						// Sky is passable but never filled. The heightmap is one
						// lookup per column, far cheaper than a ray per block.
						if (wy >= chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, lx, lz)) continue;
						if (AntiXrayUpdater.isRevealedAnywhere(level, BlockPos.asLong(wx, wy, wz))) {
							// Somebody already saw this block for real: keep it
							// air and untouchable, but let the fill walk through
							// it so a pocket beside it is still a pocket.
							protect[lx][ly][lz] = true;
							continue;
						}
						fillable[lx][ly][lz] = true;
						fillableCount++;
					} else if (!pal.isOpaque(state) && state.getFluidState().isEmpty()) {
						// Glass, fences, signs, torches: a body can see and move
						// past them, so they must not seal a pocket. Water and
						// lava are handled next.
						passable[lx][ly][lz] = true;
					} else if (!state.getFluidState().isEmpty()) {
						// A fluid is a real space. Passable so it cannot seal a
						// pocket, but never filled: an underwater cave stays.
						passable[lx][ly][lz] = true;
					}
				}
			}
		}
		if (fillableCount == 0) return null;
		// A BFS cannot visit fewer cells than there are fillable ones, so a
		// section at or over the budget is guaranteed to abort. Skipping it here
		// keeps a big cave or a dug-out room from paying for the whole walk.
		if (fillableCount > budget) return null;

		if (players != null) {
			for (BlockPos p : players) {
				protectBubble(protect, p, baseX, sectionBottomY, baseZ);
			}
		}
		return new Plan(passable, fillable, protect, budget);
	}

	/** Marks the cells around one player's body as untouchable. */
	private static void protectBubble(boolean[][][] protect, BlockPos p,
			int baseX, int baseY, int baseZ) {
		int minX = Math.max(0, (int) Math.floor(p.getX() - PLAYER_BUBBLE) - baseX);
		int maxX = Math.min(15, (int) Math.ceil(p.getX() + PLAYER_BUBBLE) - baseX);
		int minY = Math.max(0, (int) Math.floor(p.getY() - PLAYER_BUBBLE) - baseY);
		int maxY = Math.min(15, (int) Math.ceil(p.getY() + PLAYER_BUBBLE) - baseY);
		int minZ = Math.max(0, (int) Math.floor(p.getZ() - PLAYER_BUBBLE) - baseZ);
		int maxZ = Math.min(15, (int) Math.ceil(p.getZ() + PLAYER_BUBBLE) - baseZ);
		for (int x = minX; x <= maxX; x++) {
			for (int y = minY; y <= maxY; y++) {
				for (int z = minZ; z <= maxZ; z++) {
					// Cheap box test first, then the sphere: a body at the corner
					// of the box should not lose cells 7 blocks away.
					double dx = baseX + x + 0.5D - p.getX();
					double dy = baseY + y + 0.5D - p.getY();
					double dz = baseZ + z + 0.5D - p.getZ();
					if (dx * dx + dy * dy + dz * dz <= PLAYER_BUBBLE * PLAYER_BUBBLE) {
						protect[x][y][z] = true;
					}
				}
			}
		}
	}
}
