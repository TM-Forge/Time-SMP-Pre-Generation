package studio.timeandtime.claimmap.antixray;

import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkSource;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.Vec3;
import studio.timeandtime.claimmap.ClaimMap;
import studio.timeandtime.claimmap.ClaimMapConfig;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Server-side Anti-Xray engine (hides buried ores and containers; no fake ores).
 *
 * <p>Always operates on a copy of {@link LevelChunkSection} during packet
 * serialization; never mutates the live {@link LevelChunk} in memory, so it is
 * completely safe with C2ME, Lithium, and world saving.
 *
 * <p>The freecam guard goes one step further: when a chunk is built for a
 * specific player, blocks the player could not see even by turning around
 * (i.e. with no face open to the region of air the player's eye sits in) are
 * hidden too. That defeats freecam/xray clients, which read the block data the
 * server actually sent, and reaches buried bases and flooded mines the static
 * six-neighbour rule cannot. Because visibility depends on where the eye is,
 * the affected chunks are re-sent whenever the eye moves far enough.
 */
public final class AntiXrayEngine {
	private static final int[] DX = {1, -1, 0, 0, 0, 0};
	private static final int[] DY = {0, 0, 1, -1, 0, 0};
	private static final int[] DZ = {0, 0, 0, 0, 1, -1};

	/** Hard cap on the flood-fill size so a single player can never stall a tick. */
	private static final int MAX_PASSABLE_NODES = 200_000;
	/** Eye must move this far before the visible region is recomputed (2 blocks). */
	private static final double VIS_RECOMPUTE_SQR = 4.0;

	private volatile AntiXrayPalette palette;
	private final ClaimMapConfig config;
	private final Map<UUID, Viewer> viewers = new ConcurrentHashMap<>();

	/** Per-player visibility cache; only ever touched on the server thread. */
	private static final class Viewer {
		Vec3 visEye;
		LongSet passable;
		boolean visComplete;
		long visMs;
		Vec3 tickEye;
		Vec3 resendEye;
		LongSet viewChunks;
	}

	/** Result of a visibility flood-fill. */
	private static final class Vis {
		final LongSet set;
		final boolean complete;

		Vis(LongSet set, boolean complete) {
			this.set = set;
			this.complete = complete;
		}
	}

	public AntiXrayEngine(ClaimMapConfig config) {
		this.config = config;
	}

	public void initPalette() {
		this.palette = new AntiXrayPalette();
	}

	public void onPlayerQuit(UUID uuid) {
		if (uuid != null) viewers.remove(uuid);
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

	/**
	 * @param viewer the player this chunk is being built for, or {@code null}
	 *               when unknown (falls back to the view-independent rule).
	 */
	public LevelChunkSection obfuscateSection(LevelChunk chunk, LevelChunkSection section,
			int sectionIndex, ServerPlayer viewer) {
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
		boolean hideBuilds = config.antiFreecamHideBuilds;
		boolean hideFluids = config.antiFreecamHideFluids;

		int cx0 = chunk.getPos().x() << 4;
		int cz0 = chunk.getPos().z() << 4;

		Viewer view = null;
		if (config.antiFreecamEnabled && viewer != null
				&& !viewer.isCreative() && !viewer.isSpectator()
				&& level instanceof ServerLevel serverLevel) {
			Vec3 eye = viewer.getEyePosition();
			if (chunkWithinRadius(eye, config.antiFreecamRadius, cx0, cz0)) {
				view = ensureVisibility(viewer, serverLevel, eye);
				if (view != null) recordViewChunk(view, chunk.getPos().x(), chunk.getPos().z());
			}
		}

		// Skip any section that contains nothing we could hide.
		final boolean viewActive = view != null;
		if (!section.maybeHas(s -> pal.isHidden(s, hideChests)
				|| (viewActive && pal.isViewHidable(s, hideBuilds, hideFluids)))) {
			return section;
		}

		LevelChunkSection[] allSections = chunk.getSections();
		ChunkSource source = level.getChunkSource();
		int cx = chunk.getPos().x();
		int cz = chunk.getPos().z();
		LevelChunk north = source.getChunkNow(cx, cz - 1);
		LevelChunk south = source.getChunkNow(cx, cz + 1);
		LevelChunk west = source.getChunkNow(cx - 1, cz);
		LevelChunk east = source.getChunkNow(cx + 1, cz);

		LevelChunkSection below = sectionIndex > 0 ? allSections[sectionIndex - 1] : null;
		LevelChunkSection above = sectionIndex + 1 < allSections.length ? allSections[sectionIndex + 1] : null;

		int maxLocalY = isNether ? 15 : Math.min(15, config.antiXrayMaxY - sectionBottomY);
		LevelChunkSection copy = null;

		double eyeX = view != null ? view.visEye.x : 0.0;
		double eyeY = view != null ? view.visEye.y : 0.0;
		double eyeZ = view != null ? view.visEye.z : 0.0;
		double viewLimitSqr = 0.0;
		if (view != null) {
			// Keep a margin from the flood-fill edge so truncated coverage can
			// never be mistaken for "not visible" and hide a lit-up block.
			double limit = Math.max(1.0, config.antiFreecamRadius - 3.0);
			viewLimitSqr = limit * limit;
		}

		for (int ly = 0; ly <= maxLocalY; ly++) {
			int wy = sectionBottomY + ly;
			BlockState baseStone = pal.baseStone(isNether, wy);
			for (int lz = 0; lz < 16; lz++) {
				for (int lx = 0; lx < 16; lx++) {
					BlockState state = section.getBlockState(lx, ly, lz);
					boolean hide = false;

					// View-independent rule: an eight-way sealed ore/container.
					if (pal.isHidden(state, hideChests)
							&& allSixNeighborsOpaque(pal, section, below, above, north, south, west, east,
									sectionIndex, lx, ly, lz)) {
						hide = true;
					} else if (view != null && pal.isViewHidable(state, hideBuilds, hideFluids)) {
						int wx = cx0 + lx;
						int wz = cz0 + lz;
						double dx = (wx + 0.5) - eyeX;
						double dy = (wy + 0.5) - eyeY;
						double dz = (wz + 0.5) - eyeZ;
						if (dx * dx + dy * dy + dz * dz <= viewLimitSqr
								&& !visibleFrom(view.passable, wx, wy, wz)) {
							hide = true;
						}
					}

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
		return copy != null ? copy : section;
	}

	// ---- Freecam guard: re-send view-dependent chunks on movement ------------

	/** Re-sends chunks whose hiding depends on where the player is standing. */
	public void tick(MinecraftServer server) {
		if (!config.antiXrayEnabled || config.antiXrayMode <= 0
				|| !config.antiFreecamEnabled || palette == null) {
			return;
		}
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			try {
				tickPlayer(player);
			} catch (RuntimeException e) {
				ClaimMap.LOGGER.warn("[antixray] freecam tick failed for {}: {}",
						player.getScoreboardName(), e.getMessage());
			}
		}
	}

	private void tickPlayer(ServerPlayer player) {
		if (player.isCreative() || player.isSpectator()) return;
		ServerLevel level = player.level();
		if (!dimActive(level)) return;

		Vec3 eye = player.getEyePosition();
		Viewer v = viewers.computeIfAbsent(player.getUUID(), k -> new Viewer());
		if (v.tickEye != null && eye.distanceToSqr(v.tickEye) < 1.0) return;
		v.tickEye = eye;

		int radius = config.antiFreecamRadius;
		int minCx = (int) Math.floor((eye.x - radius) / 16.0);
		int maxCx = (int) Math.floor((eye.x + radius) / 16.0);
		int minCz = (int) Math.floor((eye.z - radius) / 16.0);
		int maxCz = (int) Math.floor((eye.z + radius) / 16.0);
		LongSet near = new LongOpenHashSet();
		for (int cx = minCx; cx <= maxCx; cx++) {
			for (int cz = minCz; cz <= maxCz; cz++) {
				if (chunkWithinRadius(eye, radius, cx << 4, cz << 4)) {
					near.add(chunkKey(cx, cz));
				}
			}
		}

		LongSet active = v.viewChunks;
		boolean setChanged = active == null || !active.equals(near);
		int resend = config.antiFreecamResendDistance;
		boolean moved = v.resendEye == null || eye.distanceToSqr(v.resendEye) >= (double) resend * resend;
		if (!setChanged && !moved) return;

		// Chunks that left the radius need one more send so the client gets the
		// real blocks back; chunks inside the radius are sent with fresh hiding.
		if (active != null) {
			for (LongIterator it = active.iterator(); it.hasNext(); ) {
				long key = it.nextLong();
				if (!near.contains(key)) markChunk(player, level, key);
			}
		}
		for (LongIterator it = near.iterator(); it.hasNext(); ) {
			markChunk(player, level, it.nextLong());
		}
		v.viewChunks = near;
		v.resendEye = eye;
	}

	private static void markChunk(ServerPlayer player, ServerLevel level, long key) {
		int cx = (int) (key >> 32);
		int cz = (int) key;
		LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
		if (chunk != null && player.connection != null && player.connection.chunkSender != null) {
			player.connection.chunkSender.markChunkPendingToSend(chunk);
		}
	}

	private static long chunkKey(int cx, int cz) {
		return ((long) cx << 32) | (cz & 0xFFFFFFFFL);
	}

	private static void recordViewChunk(Viewer v, int cx, int cz) {
		if (v.viewChunks == null) v.viewChunks = new LongOpenHashSet();
		v.viewChunks.add(chunkKey(cx, cz));
	}

	/**
	 * True when the chunk's XZ box is within {@code radius} blocks of the eye.
	 * Package-private and static so it can be unit-tested without a world.
	 */
	static boolean chunkWithinRadius(Vec3 eye, int radius, int blockX0, int blockZ0) {
		double minX = blockX0;
		double maxX = blockX0 + 16.0;
		double minZ = blockZ0;
		double maxZ = blockZ0 + 16.0;
		double dx = Math.max(minX - eye.x, Math.max(0.0, eye.x - maxX));
		double dz = Math.max(minZ - eye.z, Math.max(0.0, eye.z - maxZ));
		return dx * dx + dz * dz <= (double) radius * radius;
	}

	// ---- Visibility flood-fill ----------------------------------------------

	/** @return the viewer with a usable visibility set, or {@code null} if none. */
	private Viewer ensureVisibility(ServerPlayer player, ServerLevel level, Vec3 eye) {
		Viewer v = viewers.computeIfAbsent(player.getUUID(), k -> new Viewer());
		long now = System.currentTimeMillis();
		boolean stale = v.passable == null || v.visEye == null
				|| eye.distanceToSqr(v.visEye) >= VIS_RECOMPUTE_SQR
				|| (!v.visComplete && now - v.visMs >= 500L);
		if (!stale) return v;

		Vis vis = computePassable(level, eye, config.antiFreecamRadius + 4);
		v.visMs = now;
		if (vis == null) {
			v.passable = null;
			v.visEye = null;
			v.visComplete = false;
			return null;
		}
		v.passable = vis.set;
		v.visComplete = vis.complete;
		v.visEye = eye;
		return v;
	}

	/** Floods the region of blocks the eye can "see through" to, up to {@code r}. */
	private Vis computePassable(ServerLevel level, Vec3 eye, int r) {
		AntiXrayPalette pal = this.palette;
		if (pal == null) return null;
		int ex = (int) Math.floor(eye.x);
		int ey = (int) Math.floor(eye.y);
		int ez = (int) Math.floor(eye.z);
		int minY = level.getMinY();
		int maxY = level.getMaxY();

		int sx = Integer.MIN_VALUE, sy = 0, sz = 0;
		search:
		for (int ox = -1; ox <= 1; ox++) {
			for (int oy = -1; oy <= 1; oy++) {
				for (int oz = -1; oz <= 1; oz++) {
					int x = ex + ox;
					int y = ey + oy;
					int z = ez + oz;
					if (y < minY || y >= maxY) continue;
					if (passableState(level, pal, x, y, z) == 1) {
						sx = x;
						sy = y;
						sz = z;
						break search;
					}
				}
			}
		}
		if (sx == Integer.MIN_VALUE) return null;

		LongSet visited = new LongOpenHashSet(1 << 14);
		LongArrayFIFOQueue queue = new LongArrayFIFOQueue();
		long start = BlockPos.asLong(sx, sy, sz);
		visited.add(start);
		queue.enqueue(start);

		long r2 = (long) r * r;
		boolean complete = true;
		int nodes = 0;
		while (!queue.isEmpty() && nodes < MAX_PASSABLE_NODES) {
			long p = queue.dequeueLong();
			nodes++;
			int x = BlockPos.getX(p);
			int y = BlockPos.getY(p);
			int z = BlockPos.getZ(p);
			for (int d = 0; d < 6; d++) {
				int nx = x + DX[d];
				int ny = y + DY[d];
				int nz = z + DZ[d];
				if (ny < minY || ny >= maxY) continue;
				long ddx = nx - ex;
				long ddy = ny - ey;
				long ddz = nz - ez;
				if (ddx * ddx + ddy * ddy + ddz * ddz > r2) continue;
				long key = BlockPos.asLong(nx, ny, nz);
				if (visited.contains(key)) continue;
				int st = passableState(level, pal, nx, ny, nz);
				if (st < 1) {
					if (st < 0) complete = false;
					continue;
				}
				visited.add(key);
				queue.enqueue(key);
			}
		}
		if (nodes >= MAX_PASSABLE_NODES) complete = false;
		return new Vis(visited, complete);
	}

	/** @return 1 passable, 0 blocked, -1 unknown (chunk not loaded). */
	private static int passableState(ServerLevel level, AntiXrayPalette pal, int x, int y, int z) {
		LevelChunk chunk = level.getChunkSource().getChunkNow(x >> 4, z >> 4);
		if (chunk == null) return -1;
		int idx = (y >> 4) - chunk.getMinSectionY();
		LevelChunkSection[] sections = chunk.getSections();
		if (idx < 0 || idx >= sections.length) return 0;
		LevelChunkSection sec = sections[idx];
		if (sec == null || sec.hasOnlyAir()) return 1;
		return pal.isPassable(sec.getBlockState(x & 15, y & 15, z & 15)) ? 1 : 0;
	}

	private static boolean visibleFrom(LongSet passable, int x, int y, int z) {
		return passable.contains(BlockPos.asLong(x + 1, y, z))
				|| passable.contains(BlockPos.asLong(x - 1, y, z))
				|| passable.contains(BlockPos.asLong(x, y + 1, z))
				|| passable.contains(BlockPos.asLong(x, y - 1, z))
				|| passable.contains(BlockPos.asLong(x, y, z + 1))
				|| passable.contains(BlockPos.asLong(x, y, z - 1));
	}

	// ---- Static six-neighbour rule ------------------------------------------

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
