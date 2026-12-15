package studio.timeandtime.claimmap.antixray;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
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
import net.minecraft.world.level.levelgen.Heightmap;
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
 * specific player, a block is kept real only when the player's own eyes have an
 * unobstructed line to it. Anything the eye cannot see through — ores, chests,
 * water and other fluids, player-built blocks, and even plain <em>air</em> in a
 * mine or cave around the corner — is sent as solid stone. That defeats
 * freecam/xray clients, which render the block data the server actually sent,
 * and reaches buried bases and flooded mines the static six-neighbour rule
 * cannot. Because visibility depends on where the eye is, the affected chunks
 * are re-sent whenever the eye moves far enough (or a nearby block changes).
 *
 * <p>Beyond that radius a per-cell visibility pass would be far too expensive,
 * so far chunks fall back to a cheap depth rule: a see-through or valuable cell
 * buried less than {@link #FAR_PLUG_COVER} blocks below an opaque surface is
 * also sent as stone, unless the eye has a direct line to it. This catches the
 * shallow hidden mines a freecam flies up to look down into, and the rule only
 * ever touches cells under a solid surface, so nothing a normal player on the
 * surface can see is altered.
 */
public final class AntiXrayEngine {
	/** Eye must move this far before the visible region is recomputed (2 blocks). */
	private static final double VIS_RECOMPUTE_SQR = 4.0;
	/** A block edit at most this often triggers a local chunk re-send (ms). */
	private static final long BLOCK_CHANGE_RESEND_MS = 400L;
	/** Blocks this close to the eye are always kept real (no close-up artifacts). */
	private static final int SAFE_RADIUS = 5;
	/** Max voxels a single line-of-sight ray may traverse before giving up. */
	private static final int MAX_RAY_STEPS = 256;
	/**
	 * Far-zone depth plugging. Beyond the line-of-sight radius we cannot know
	 * where a detached freecam camera sits, so instead of a (very expensive)
	 * full visibility pass we plug every see-through or valuable cell that lies
	 * shallower than this many blocks below a solid surface. A mine hidden by
	 * only a few blocks of dirt is exactly what a freecam flies up to look down
	 * into; deeper rock is left real, and because the rule only ever touches
	 * cells that are buried under an opaque surface block, normal players on the
	 * surface see no difference.
	 */
	private static final int FAR_PLUG_COVER = 10;

	private volatile AntiXrayPalette palette;
	private final ClaimMapConfig config;
	private final Map<UUID, Viewer> viewers = new ConcurrentHashMap<>();

	/** Per-player visibility cache; only ever touched on the server thread. */
	private static final class Viewer {
		Vec3 visEye;
		LongSet visible;
		long visMs;
		Vec3 tickEye;
		Vec3 resendEye;
		LongSet viewChunks;
		/** A nearby block edit may have changed what is sealed; re-send soon. */
		boolean resendPending;
		long lastResendMs;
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
		boolean fillAir = config.antiFreecamFillAir;

		int cx0 = chunk.getPos().x() << 4;
		int cz0 = chunk.getPos().z() << 4;

		boolean freecamOn = config.antiFreecamEnabled && viewer != null
				&& !viewer.isCreative() && !viewer.isSpectator();
		ServerLevel serverLevel = level instanceof ServerLevel sl ? sl : null;
		Vec3 eye = null;
		Viewer view = null;
		if (freecamOn && serverLevel != null) {
			eye = viewer.getEyePosition();
			if (chunkWithinRadius(eye, config.antiFreecamRadius, cx0, cz0)) {
				view = ensureVisibility(viewer, serverLevel, eye);
				if (view != null) recordViewChunk(view, chunk.getPos().x(), chunk.getPos().z());
			}
		}

		// A block is kept real only when the eye has an unobstructed line to it.
		// Everything else — ores/containers/builds/fluids with no line of sight,
		// and even plain air in a mine around the corner — becomes stone.
		final boolean viewActive = view != null;
		final boolean fillActive = view != null && fillAir;
		// Outside the line-of-sight radius there is no per-cell visibility set, so
		// a detached freecam has nothing covering it. For those far chunks we plug
		// every see-through/valuable cell that is both shallow (buried under an
		// opaque surface block, less than FAR_PLUG_COVER deep) and not directly
		// visible from the eye. Shallow hidden mines are the freecam target;
		// anything the eye can actually see stays real.
		final boolean farActive = freecamOn && view == null && serverLevel != null && eye != null;
		// Skip any section that contains nothing we could hide or plug.
		if (!section.maybeHas(s -> pal.isHidden(s, hideChests)
				|| (viewActive && pal.isViewHidable(s, hideBuilds, hideFluids))
				|| (fillActive && !pal.isOpaque(s))
				|| (farActive && (!pal.isOpaque(s) || pal.isViewHidable(s, hideBuilds, hideFluids))))) {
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

		// Far rule support: for each column, the Y of the top solid surface block
		// (-1 when the column has no opaque top, e.g. open water), so a shallow
		// buried cell can be recognised; plus a chunk cache for the per-cell
		// line-of-sight rays used to exempt anything the eye can see.
		int[] colTop = null;
		Long2ObjectOpenHashMap<LevelChunk> rayChunks = farActive ? new Long2ObjectOpenHashMap<>() : null;
		if (farActive) {
			colTop = new int[256];
			for (int lz = 0; lz < 16; lz++) {
				for (int lx = 0; lx < 16; lx++) {
					int top = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, lx, lz) - 1;
					colTop[(lz << 4) | lx] = (top >= 0 && pal.isOpaque(
							chunk.getBlockState(new BlockPos(cx0 + lx, top, cz0 + lz)))) ? top : -1;
				}
			}
		}

		double eyeX = view != null ? view.visEye.x : (eye != null ? eye.x : 0.0);
		double eyeY = view != null ? view.visEye.y : (eye != null ? eye.y : 0.0);
		double eyeZ = view != null ? view.visEye.z : (eye != null ? eye.z : 0.0);
		double viewLimitSqr = 0.0;
		if (view != null) {
			// Cover the whole guarded radius; the visible set is computed two
			// blocks wider than this, so the (up to 2-block-stale) eye snapshot
			// can never mistake an edge cell for "not visible".
			double limit = config.antiFreecamRadius + 1.0;
			viewLimitSqr = limit * limit;
		}

		for (int ly = 0; ly <= maxLocalY; ly++) {
			int wy = sectionBottomY + ly;
			BlockState baseStone = pal.baseStone(isNether, wy);
			for (int lz = 0; lz < 16; lz++) {
				for (int lx = 0; lx < 16; lx++) {
					BlockState state = section.getBlockState(lx, ly, lz);
					boolean hide = false;

					// View-dependent rules: with no line of sight from the eye, an
					// ore/container/fluid/build is hidden and, when air-plugging is
					// on, any see-through block (air included) is replaced by stone
					// so a freecam client reads solid rock instead of a mine.
					if (viewActive) {
						int wx = cx0 + lx;
						int wz = cz0 + lz;
						double dx = (wx + 0.5) - eyeX;
						double dy = (wy + 0.5) - eyeY;
						double dz = (wz + 0.5) - eyeZ;
						if (dx * dx + dy * dy + dz * dz <= viewLimitSqr) {
							long key = BlockPos.asLong(wx, wy, wz);
							if (!view.visible.contains(key)) {
								if (fillActive && !pal.isOpaque(state)) {
									hide = true;
								} else if (!state.isAir()
										&& pal.isViewHidable(state, hideBuilds, hideFluids)) {
									hide = true;
								}
							}
						}
					}

					// View-independent rule: a six-way sealed ore/container.
					if (!hide && pal.isHidden(state, hideChests)
							&& allSixNeighborsOpaque(pal, section, below, above, north, south, west, east,
									sectionIndex, lx, ly, lz)) {
						hide = true;
					}

					// Far-zone rule: a shallow buried cell that the eye cannot see
					// directly is plugged. Cells the player looks at stay real (no
					// close-up artefacts), and anything under deep rock is untouched.
					if (!hide && farActive && colTop != null) {
						int top = colTop[(lz << 4) | lx];
						if (top >= 0) {
							int cover = top - wy;
							if (cover >= 1 && cover < FAR_PLUG_COVER
									&& (!pal.isOpaque(state)
										|| pal.isViewHidable(state, hideBuilds, hideFluids))
									&& !hasLineOfSight(serverLevel, pal, rayChunks,
											eyeX, eyeY, eyeZ, cx0 + lx, wy, cz0 + lz)) {
								hide = true;
							}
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
		long now = System.currentTimeMillis();
		boolean due = v.resendPending && now - v.lastResendMs >= BLOCK_CHANGE_RESEND_MS;
		if (v.tickEye != null && eye.distanceToSqr(v.tickEye) < 1.0 && !due) return;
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
		// Air-plugging changes what a chunk should show as the eye moves, so keep
		// the re-send gap short enough that a newly revealed corner updates before
		// it is close enough to notice.
		if (config.antiFreecamFillAir) resend = Math.min(resend, 6);
		boolean moved = v.resendEye == null || eye.distanceToSqr(v.resendEye) >= (double) resend * resend;
		if (!setChanged && !moved && !due) return;

		// Chunks that left the radius need one more send so the client sees the
		// view-independent far-zone data instead of stale line-of-sight hiding;
		// chunks inside the radius are sent with fresh hiding.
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
		v.lastResendMs = now;
		v.resendPending = false;
	}

	/**
	 * A block near a viewer changed (mined, exploded, placed): what the eye can
	 * see through may now be different, so drop the cached visibility and
	 * schedule a fresh chunk send for every viewer close enough for the freecam
	 * guard to apply.
	 */
	public void onBlockChanged(ServerLevel level, BlockPos pos) {
		if (level == null || pos == null || palette == null
				|| !config.antiXrayEnabled || config.antiXrayMode <= 0
				|| !config.antiFreecamEnabled) {
			return;
		}
		if (!dimActive(level)) return;
		double range = (double) config.antiFreecamRadius + 8.0;
		double rangeSqr = range * range;
		double px = pos.getX() + 0.5;
		double py = pos.getY() + 0.5;
		double pz = pos.getZ() + 0.5;
		for (ServerPlayer player : level.players()) {
			if (player.isCreative() || player.isSpectator()) continue;
			Vec3 eye = player.getEyePosition();
			double dx = eye.x - px;
			double dy = eye.y - py;
			double dz = eye.z - pz;
			if (dx * dx + dy * dy + dz * dz > rangeSqr) continue;
			Viewer v = viewers.computeIfAbsent(player.getUUID(), k -> new Viewer());
			// Visibility changed: drop the cached region and re-send the chunks.
			v.visible = null;
			v.visEye = null;
			v.resendPending = true;
		}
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

	// ---- Line-of-sight visibility -------------------------------------------

	/** @return the viewer with a usable visibility set, or {@code null} if none. */
	private Viewer ensureVisibility(ServerPlayer player, ServerLevel level, Vec3 eye) {
		Viewer v = viewers.computeIfAbsent(player.getUUID(), k -> new Viewer());
		long now = System.currentTimeMillis();
		boolean stale = v.visible == null || v.visEye == null
				|| eye.distanceToSqr(v.visEye) >= VIS_RECOMPUTE_SQR
				|| now - v.visMs >= 1000L;
		if (!stale) return v;

		LongSet vis = computeVisible(level, eye);
		v.visMs = now;
		if (vis == null) {
			v.visible = null;
			v.visEye = null;
			return null;
		}
		v.visible = vis;
		v.visEye = eye;
		return v;
	}

	/**
	 * Every cell inside the guarded radius that the eye can see with an
	 * unobstructed straight line, plus everything within {@link #SAFE_RADIUS} so
	 * the player's immediate surroundings are never faked. A cell with a solid
	 * block anywhere along the line to the eye is left out and therefore sent as
	 * stone. Cells that are neither see-through nor in a hidable set are ignored:
	 * they are already opaque, so plugging them would be a no-op.
	 */
	private LongSet computeVisible(ServerLevel level, Vec3 eye) {
		AntiXrayPalette pal = this.palette;
		if (pal == null) return null;
		int radius = config.antiFreecamRadius;
		int reach = radius + 2;
		int ex = (int) Math.floor(eye.x);
		int ey = (int) Math.floor(eye.y);
		int ez = (int) Math.floor(eye.z);
		int minY = level.getMinY();
		int maxY = level.getMaxY();
		if (ey < minY || ey >= maxY) return null;

		boolean hideBuilds = config.antiFreecamHideBuilds;
		boolean hideFluids = config.antiFreecamHideFluids;
		LongSet visible = new LongOpenHashSet(1 << 14);
		Long2ObjectOpenHashMap<LevelChunk> chunks = new Long2ObjectOpenHashMap<>();
		int reachSqr = reach * reach;
		int safeSqr = SAFE_RADIUS * SAFE_RADIUS;

		for (int dy = -reach; dy <= reach; dy++) {
			int wy = ey + dy;
			if (wy < minY || wy >= maxY) continue;
			for (int dz = -reach; dz <= reach; dz++) {
				int wz = ez + dz;
				for (int dx = -reach; dx <= reach; dx++) {
					int d2 = dx * dx + dy * dy + dz * dz;
					if (d2 > reachSqr) continue;
					int wx = ex + dx;
					BlockState state = stateAt(level, chunks, wx, wy, wz);
					if (state == null) continue;
					if (pal.isOpaque(state)
							&& !pal.isViewHidable(state, hideBuilds, hideFluids)) {
						continue;
					}
					if (d2 <= safeSqr || hasLineOfSight(level, pal, chunks,
							eye.x, eye.y, eye.z, wx, wy, wz)) {
						visible.add(BlockPos.asLong(wx, wy, wz));
					}
				}
			}
		}
		return visible;
	}

	/**
	 * Voxel ray walk (Amanatides &amp; Woo) from the eye to the centre of
	 * {@code (tx, ty, tz)}. Returns {@code false} as soon as the ray enters an
	 * opaque cell, or an unloaded one (treated as blocking so a freecam cannot
	 * exploit a chunk that is merely not loaded). The target cell itself is not
	 * tested, so an exposed ore keeps the face the player can genuinely see.
	 */
	private static boolean hasLineOfSight(ServerLevel level, AntiXrayPalette pal,
			Long2ObjectOpenHashMap<LevelChunk> chunks,
			double ex, double ey, double ez, int tx, int ty, int tz) {
		return lineOfSight(ex, ey, ez, tx, ty, tz, (x, y, z) -> {
			BlockState state = stateAt(level, chunks, x, y, z);
			return state == null || pal.isOpaque(state);
		});
	}

	/** Predicate over voxels: {@code true} means the cell blocks the ray. */
	@FunctionalInterface
	interface VoxelOpaque {
		boolean isOpaque(int x, int y, int z);
	}

	/**
	 * Pure voxel ray march, separated from the world so it can be unit-tested.
	 * Walks from the eye to the centre of the target and stops at the first
	 * blocking cell; the target cell is never tested.
	 */
	static boolean lineOfSight(double ex, double ey, double ez, int tx, int ty, int tz,
			VoxelOpaque opaque) {
		int x = (int) Math.floor(ex);
		int y = (int) Math.floor(ey);
		int z = (int) Math.floor(ez);
		if (x == tx && y == ty && z == tz) return true;

		double rx = (tx + 0.5) - ex;
		double ry = (ty + 0.5) - ey;
		double rz = (tz + 0.5) - ez;
		int stepX = Integer.compare(tx, x);
		int stepY = Integer.compare(ty, y);
		int stepZ = Integer.compare(tz, z);

		double tDeltaX = stepX == 0 ? Double.POSITIVE_INFINITY : Math.abs(1.0 / rx);
		double tDeltaY = stepY == 0 ? Double.POSITIVE_INFINITY : Math.abs(1.0 / ry);
		double tDeltaZ = stepZ == 0 ? Double.POSITIVE_INFINITY : Math.abs(1.0 / rz);
		double tMaxX = stepX == 0 ? Double.POSITIVE_INFINITY
				: Math.abs(((stepX > 0 ? x + 1 : x) - ex) / rx);
		double tMaxY = stepY == 0 ? Double.POSITIVE_INFINITY
				: Math.abs(((stepY > 0 ? y + 1 : y) - ey) / ry);
		double tMaxZ = stepZ == 0 ? Double.POSITIVE_INFINITY
				: Math.abs(((stepZ > 0 ? z + 1 : z) - ez) / rz);
		if (tDeltaX == 0.0) tDeltaX = Double.POSITIVE_INFINITY;
		if (tDeltaY == 0.0) tDeltaY = Double.POSITIVE_INFINITY;
		if (tDeltaZ == 0.0) tDeltaZ = Double.POSITIVE_INFINITY;

		for (int steps = 0; steps < MAX_RAY_STEPS; steps++) {
			if (tMaxX <= tMaxY && tMaxX <= tMaxZ) {
				x += stepX;
				tMaxX += tDeltaX;
			} else if (tMaxY <= tMaxZ) {
				y += stepY;
				tMaxY += tDeltaY;
			} else {
				z += stepZ;
				tMaxZ += tDeltaZ;
			}
			if (x == tx && y == ty && z == tz) return true;
			if (opaque.isOpaque(x, y, z)) return false;
		}
		return false;
	}

	/** The block at a world position, or {@code null} when its chunk is absent. */
	private static BlockState stateAt(ServerLevel level, Long2ObjectOpenHashMap<LevelChunk> chunks,
			int x, int y, int z) {
		long key = chunkKey(x >> 4, z >> 4);
		LevelChunk chunk = chunks.get(key);
		if (chunk == null) {
			chunk = level.getChunkSource().getChunkNow(x >> 4, z >> 4);
			if (chunk == null) return null;
			chunks.put(key, chunk);
		}
		int idx = (y >> 4) - chunk.getMinSectionY();
		LevelChunkSection[] sections = chunk.getSections();
		if (idx < 0 || idx >= sections.length) return null;
		LevelChunkSection section = sections[idx];
		if (section == null) return null;
		return section.getBlockState(x & 15, y & 15, z & 15);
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
