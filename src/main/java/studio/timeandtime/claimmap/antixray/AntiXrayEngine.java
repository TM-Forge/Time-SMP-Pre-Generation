package studio.timeandtime.claimmap.antixray;

import net.minecraft.core.BlockPos;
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
 * <p>Two rules, chosen by {@code antiXrayStrict} (default on):
 *
 * <ul>
 *   <li><b>Strict</b> — every hidden ore and container is sent as stone, in
 *   rock or exposed on a cave wall. A camera that flies through terrain, a
 *   spectator and a see-through client all find nothing, and the ore only
 *   appears when the player actually breaks up to it
 *   ({@link AntiXrayUpdater#revealAround}).</li>
 *   <li><b>Sealed only</b> — the static six-neighbour rule: a block is sent as
 *   stone only when all six neighbours are opaque, so an exposed vein stays
 *   visible. This is what the server shipped before.</li>
 * </ul>
 *
 * <p>The sealed rule used to give up as soon as one neighbour chunk had not
 * been generated on the server yet ({@code getChunkNow} returning {@code null}),
 * which left a ring of untouched chunks around every unloaded area — the
 * "some chunks are not hidden until I walk closer" report. An unloaded
 * neighbour holds no cave either, so with {@code antiXrayEdgeOpaque} (default)
 * it counts as opaque and the ore is hidden straight away.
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
		ServerLevel serverLevel = level instanceof ServerLevel sl ? sl : null;
		boolean isNether = level.dimension() == Level.NETHER;
		int minSectionY = chunk.getMinSectionY();
		int sectionBottomY = (minSectionY + sectionIndex) << 4;
		if (!isNether && sectionBottomY > config.antiXrayMaxY) {
			return section;
		}

		boolean hideChests = config.antiXrayHideChests;
		// Unloaded neighbours hold no cave, so they must not make an ore visible.
		boolean edgeOpaque = config.antiXrayEdgeOpaque;
		// Strict: hide every ore, sealed or not. Nothing a camera can see
		// through rock survives, and a broken block brings its own ore back
		// through `AntiXrayUpdater`.
		boolean strict = config.antiXrayStrict;
		// Sealed air pockets are only filled when the frame is a real level.
		boolean fillTunnels = config.antiXrayFillTunnels && serverLevel != null;
		// Skip any section that contains nothing we could hide or fill.
		if (!section.maybeHas(s -> pal.isHidden(s, hideChests)) && !fillTunnels) {
			return section;
		}

		LevelChunkSection[] allSections = chunk.getSections();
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
					if (!pal.isHidden(state, hideChests)) continue;
					// A block the player already mined out keeps its real state:
					// re-hiding it made a dug vein turn back into stone. The
					// check is per player, so a reveal never opens the rock for
					// anybody else loading this chunk.
					long packed = BlockPos.asLong((cx << 4) + lx, wy, (cz << 4) + lz);
					if (serverLevel != null && AntiXrayUpdater.isRevealed(serverLevel,
							AntiXrayUpdater.currentPlayer(), packed)) continue;

					boolean sealed = allSixNeighborsOpaque(pal, section, below, above,
							north, south, west, east, sectionIndex, lx, ly, lz, edgeOpaque);
					// Strict hides every ore; containers are only hidden when they
					// are sealed inside rock, so a chest the player is looking at
					// never turns into stone in front of them.
					boolean hide = AntiXrayRevealPolicy.shouldHide(strict,
							!pal.isContainer(state), pal.isContainer(state), sealed, hideChests, false);
					if (hide) {
						if (copy == null) copy = section.copy();
						// Write directly into the copied PalettedContainer to bypass
						// LevelChunkSection.setBlockState mixins (e.g. Lithium's
						// RandomTickingSectionData) which are not initialized on copies.
						copy.getStates().set(lx, ly, lz, baseStone);
					}
				}
			}
		}
		if (copy == null && !fillTunnels) return section;
		// Fill enclosed air pockets with stone, so a camera flying through rock
		// sees solid ground instead of a map of every crack. The filler protects
		// a bubble around every body itself, so a chunk with a player in it can
		// still be masked — the old "skip the whole column" rule is why the
		// player's own chunk never looked any different.
		if (fillTunnels) {
			copy = AntiXrayTunnelFiller.fill(serverLevel, chunk, section, sectionIndex, copy,
					sectionBottomY, pal, config.antiXrayMaxY, playerPositions(serverLevel),
					config.antiXrayFillTunnelsBudget);
		}
		return copy != null ? copy : section;
	}

	/** Every body in this level, for the filler's no-touch bubble. */
	private static java.util.List<BlockPos> playerPositions(ServerLevel level) {
		java.util.List<BlockPos> out = new java.util.ArrayList<>(4);
		for (net.minecraft.server.level.ServerPlayer player : level.players()) {
			out.add(player.blockPosition());
		}
		return out;
	}

	/**
	 * The state a client may see for one block: the obfuscated one when
	 * {@code antiXrayStrict} hides it, the real one otherwise.
	 *
	 * <p>Used by resync paths (ghost-block repair, protection bounce) so they
	 * stop handing an x-ray mod the real state of an ore just because the player
	 * clicked at it. A {@code null} player means "no player context", in which
	 * case nothing is revealed.
	 */
	public net.minecraft.world.level.block.state.BlockState visibleState(
			Level level, net.minecraft.core.BlockPos pos, java.util.UUID player) {
		if (level == null || pos == null) return net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
		AntiXrayPalette pal = this.palette;
		net.minecraft.world.level.block.state.BlockState real = level.getBlockState(pos);
		if (pal == null || !config.antiXrayEnabled || config.antiXrayMode <= 0) return real;
		if (!(level instanceof ServerLevel serverLevel)) return real;
		if (!dimActive(level)) return real;
		if (pal.isHidden(real, config.antiXrayHideChests)
				&& AntiXrayUpdater.isRevealed(serverLevel, player, pos.asLong())) {
			return real;
		}
		if (!pal.isHidden(real, config.antiXrayHideChests)) return real;
		if (config.antiXrayStrict) return pal.baseStone(level.dimension() == Level.NETHER, pos.getY());
		// Non-strict: only a fully sealed block is hidden.
		LevelChunk chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
		if (chunk == null) return real;
		int sectionIndex = (pos.getY() >> 4) - chunk.getMinSectionY();
		LevelChunkSection[] sections = chunk.getSections();
		if (sectionIndex < 0 || sectionIndex >= sections.length) return real;
		LevelChunkSection sec = sections[sectionIndex];
		if (sec == null || sec.hasOnlyAir()) return real;
		boolean sealed = allSixNeighborsOpaque(pal, sec,
				sectionIndex > 0 ? sections[sectionIndex - 1] : null,
				sectionIndex + 1 < sections.length ? sections[sectionIndex + 1] : null,
				chunkNear(serverLevel, chunk.getPos().x(), chunk.getPos().z() - 1),
				chunkNear(serverLevel, chunk.getPos().x(), chunk.getPos().z() + 1),
				chunkNear(serverLevel, chunk.getPos().x() - 1, chunk.getPos().z()),
				chunkNear(serverLevel, chunk.getPos().x() + 1, chunk.getPos().z()),
				sectionIndex, pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15,
				config.antiXrayEdgeOpaque);
		return sealed ? pal.baseStone(level.dimension() == Level.NETHER, pos.getY()) : real;
	}

	/**
	 * How many blocks this section would be masked in, counted for
	 * {@code /ac xray probe}. Read-only: nothing is copied and nothing is sent.
	 */
	public int countFillable(ServerLevel level, LevelChunk chunk, LevelChunkSection section,
			int sectionIndex) {
		AntiXrayPalette pal = this.palette;
		if (pal == null || level == null || chunk == null || section == null) return 0;
		if (!dimActive(level)) return 0;
		int sectionBottomY = (chunk.getMinSectionY() + sectionIndex) << 4;
		return AntiXrayTunnelFiller.count(level, chunk, section, sectionBottomY, pal,
				config.antiXrayMaxY, playerPositions(level), config.antiXrayFillTunnelsBudget);
	}

	/** Live sections of a level for the probe; never forces a chunk to load. */
	public LevelChunk loadedChunk(ServerLevel level, int cx, int cz) {
		return chunkNear(level, cx, cz);
	}

	/** An already-loaded neighbour chunk, or {@code null} when absent. */
	private static LevelChunk chunkNear(ServerLevel level, int cx, int cz) {
		return level != null ? level.getChunkSource().getChunkNow(cx, cz) : null;
	}

	private static boolean allSixNeighborsOpaque(
			AntiXrayPalette pal,
			LevelChunkSection sec, LevelChunkSection below, LevelChunkSection above,
			LevelChunk north, LevelChunk south, LevelChunk west, LevelChunk east,
			int sectionIndex, int x, int y, int z, boolean edgeOpaque) {
		// Y-
		if (y > 0) {
			if (!pal.isOpaque(sec.getBlockState(x, y - 1, z))) return false;
		} else if (below != null && !below.hasOnlyAir()) {
			if (!pal.isOpaque(below.getBlockState(x, 15, z))) return false;
		} else if (!edgeOpaque) {
			return false;
		}
		// Y+
		if (y < 15) {
			if (!pal.isOpaque(sec.getBlockState(x, y + 1, z))) return false;
		} else if (above != null && !above.hasOnlyAir()) {
			if (!pal.isOpaque(above.getBlockState(x, 0, z))) return false;
		} else if (!edgeOpaque) {
			return false;
		}
		// X-
		if (x > 0) {
			if (!pal.isOpaque(sec.getBlockState(x - 1, y, z))) return false;
		} else if (west != null) {
			if (!neighbourOpaque(pal, west, sectionIndex, 15, y, z, edgeOpaque)) return false;
		} else if (!edgeOpaque) {
			return false;
		}
		// X+
		if (x < 15) {
			if (!pal.isOpaque(sec.getBlockState(x + 1, y, z))) return false;
		} else if (east != null) {
			if (!neighbourOpaque(pal, east, sectionIndex, 0, y, z, edgeOpaque)) return false;
		} else if (!edgeOpaque) {
			return false;
		}
		// Z-
		if (z > 0) {
			if (!pal.isOpaque(sec.getBlockState(x, y, z - 1))) return false;
		} else if (north != null) {
			if (!neighbourOpaque(pal, north, sectionIndex, x, y, 15, edgeOpaque)) return false;
		} else if (!edgeOpaque) {
			return false;
		}
		// Z+
		if (z < 15) {
			if (!pal.isOpaque(sec.getBlockState(x, y, z + 1))) return false;
		} else if (south != null) {
			if (!neighbourOpaque(pal, south, sectionIndex, x, y, 0, edgeOpaque)) return false;
		} else if (!edgeOpaque) {
			return false;
		}
		return true;
	}

	/**
	 * Opacity of the block on the far side of a section border. A loaded chunk
	 * that has no section there (or only air) is genuinely open sky and stays
	 * transparent; a section index that does not even exist in the neighbour is
	 * treated by {@code edgeOpaque} only when the neighbour is missing entirely.
	 */
	private static boolean neighbourOpaque(AntiXrayPalette pal, LevelChunk neighbour,
			int sectionIndex, int x, int y, int z, boolean edgeOpaque) {
		LevelChunkSection[] sections = neighbour.getSections();
		if (sectionIndex < 0 || sectionIndex >= sections.length) return edgeOpaque;
		LevelChunkSection ns = sections[sectionIndex];
		if (ns == null || ns.hasOnlyAir()) {
			// A loaded, empty section is real open space around the ore.
			return false;
		}
		return pal.isOpaque(ns.getBlockState(x, y, z));
	}
}
