package studio.timeandtime.claimmap.antixray;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import studio.timeandtime.claimmap.ClaimMapConfig;

/**
 * Server-side Anti-Xray engine (hides buried ores and containers; no fake ores).
 *
 * <p>Always operates on a copy of {@link LevelChunkSection} during packet
 * serialization; never mutates the live {@link LevelChunk} in memory, so it is
 * completely safe with C2ME, Lithium, and world saving.
 *
 * <p>A block is sent as stone only when all six of its neighbours are opaque
 * (the static six-neighbour rule): anything a player can genuinely see from the
 * surface — an exposed ore vein, a cave wall, a chest in an open room — is sent
 * unchanged, while a fully sealed ore deep in solid rock reads as stone.
 */
public final class AntiXrayEngine {
	private volatile AntiXrayPalette palette;
	private final ClaimMapConfig config;

	public AntiXrayEngine(ClaimMapConfig config) {
		this.config = config;
	}

	public void initPalette() {
		this.palette = new AntiXrayPalette();
	}

	public boolean isActiveFor(LevelChunk chunk) {
		if (!config.antiXrayEnabled || config.antiXrayMode <= 0 || palette == null || chunk == null) {
			return false;
		}
		return dimActive(chunk.getLevel());
	}

	private boolean dimActive(Level level) {
		if (level == null) return false;
		String dim = level.dimension().toString();
		// Never obfuscate void/lobby or The End (no ores there).
		return !dim.contains("lobby") && !dim.contains("the_end");
	}

	public LevelChunkSection obfuscateSection(LevelChunk chunk, LevelChunkSection section,
			int sectionIndex) {
		AntiXrayPalette pal = this.palette;
		if (pal == null || !isActiveFor(chunk) || section == null || section.hasOnlyAir()) {
			return section;
		}
		Level level = chunk.getLevel();
		boolean isNether = level.dimension() == Level.NETHER;
		int minSectionY = chunk.getMinSectionY();
		int sectionBottomY = (minSectionY + sectionIndex) << 4;
		if (!isNether && sectionBottomY > config.antiXrayMaxY) {
			return section;
		}

		boolean hideChests = config.antiXrayHideChests;

		// Skip any section that contains nothing we could hide.
		if (!section.maybeHas(s -> pal.isHidden(s, hideChests))) {
			return section;
		}

		LevelChunkSection[] allSections = chunk.getSections();
		ServerLevel serverLevel = level instanceof ServerLevel sl ? sl : null;
		int cx = chunk.getPos().x();
		int cz = chunk.getPos().z();
		LevelChunk north = chunkNear(serverLevel, cx, cz - 1);
		LevelChunk south = chunkNear(serverLevel, cx, cz + 1);
		LevelChunk west = chunkNear(serverLevel, cx - 1, cz);
		LevelChunk east = chunkNear(serverLevel, cx + 1, cz);

		LevelChunkSection below = sectionIndex > 0 ? allSections[sectionIndex - 1] : null;
		LevelChunkSection above = sectionIndex + 1 < allSections.length ? allSections[sectionIndex + 1] : null;

		int maxLocalY = isNether ? 15 : Math.min(15, config.antiXrayMaxY - sectionBottomY);
		LevelChunkSection copy = null;

		for (int ly = 0; ly <= maxLocalY; ly++) {
			int wy = sectionBottomY + ly;
			BlockState baseStone = pal.baseStone(isNether, wy);
			for (int lz = 0; lz < 16; lz++) {
				for (int lx = 0; lx < 16; lx++) {
					BlockState state = section.getBlockState(lx, ly, lz);

					// The view-independent rule: a six-way sealed ore/container.
					if (pal.isHidden(state, hideChests)
							&& allSixNeighborsOpaque(pal, section, below, above, north, south, west, east,
									sectionIndex, lx, ly, lz)) {
						if (copy == null) copy = section.copy();
						// Write directly into the copied PalettedContainer to bypass
						// LevelChunkSection.setBlockState mixins (e.g. Lithium's
						// RandomTickingSectionData) which are not initialized on copies.
						copy.getStates().set(lx, ly, lz, baseStone);
					}
				}
			}
		}
		return copy != null ? copy : section;
	}

	/** An already-loaded neighbour chunk, or {@code null} when absent. */
	private static LevelChunk chunkNear(ServerLevel level, int cx, int cz) {
		return level != null ? level.getChunkSource().getChunkNow(cx, cz) : null;
	}

	private static boolean allSixNeighborsOpaque(
			AntiXrayPalette pal,
			LevelChunkSection sec, LevelChunkSection below, LevelChunkSection above,
			LevelChunk north, LevelChunk south, LevelChunk west, LevelChunk east,
			int sectionIndex, int x, int y, int z) {
		// Y-
		if (y > 0) {
			if (!pal.isOpaque(sec.getBlockState(x, y - 1, z))) return false;
		} else if (below != null && !below.hasOnlyAir()) {
			if (!pal.isOpaque(below.getBlockState(x, 15, z))) return false;
		} else {
			return false;
		}
		// Y+
		if (y < 15) {
			if (!pal.isOpaque(sec.getBlockState(x, y + 1, z))) return false;
		} else if (above != null && !above.hasOnlyAir()) {
			if (!pal.isOpaque(above.getBlockState(x, 0, z))) return false;
		} else {
			return false;
		}
		// X-
		if (x > 0) {
			if (!pal.isOpaque(sec.getBlockState(x - 1, y, z))) return false;
		} else if (west != null) {
			LevelChunkSection ws = west.getSections()[sectionIndex];
			if (ws == null || ws.hasOnlyAir() || !pal.isOpaque(ws.getBlockState(15, y, z))) return false;
		}
		// X+
		if (x < 15) {
			if (!pal.isOpaque(sec.getBlockState(x + 1, y, z))) return false;
		} else if (east != null) {
			LevelChunkSection es = east.getSections()[sectionIndex];
			if (es == null || es.hasOnlyAir() || !pal.isOpaque(es.getBlockState(0, y, z))) return false;
		}
		// Z-
		if (z > 0) {
			if (!pal.isOpaque(sec.getBlockState(x, y, z - 1))) return false;
		} else if (north != null) {
			LevelChunkSection ns = north.getSections()[sectionIndex];
			if (ns == null || ns.hasOnlyAir() || !pal.isOpaque(ns.getBlockState(x, y, 15))) return false;
		}
		// Z+
		if (z < 15) {
			if (!pal.isOpaque(sec.getBlockState(x, y, z + 1))) return false;
		} else if (south != null) {
			LevelChunkSection ss = south.getSections()[sectionIndex];
			if (ss == null || ss.hasOnlyAir() || !pal.isOpaque(ss.getBlockState(x, y, 0))) return false;
		}
		return true;
	}
}
