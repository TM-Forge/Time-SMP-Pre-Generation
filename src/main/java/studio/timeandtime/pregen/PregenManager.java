package studio.timeandtime.pregen;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.server.level.TicketType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * PregenManager: Manages controlled chunk generation across worlds.
 * Runs strictly in Square (สี่เหลี่ยมตามรัศมีบล็อก) and Auto-Detects existing chunks on disk (Option B)
 * so existing chunks from prior 1k runs or player exploration are automatically skipped.
 */
public class PregenManager {
	private static final Logger LOGGER = LoggerFactory.getLogger("timesmp-pregen");
	private static final PregenManager INSTANCE = new PregenManager();

	/** Approximate disk cost of one chunk in a tall (twg) world. */
	private static final long TWG_BYTES_PER_CHUNK = 75L * 1024L;
	/** Never let a twg pregen eat the last slab of disk. */
	private static final long RESERVE_GIB = 40L;

	public static PregenManager instance() {
		return INSTANCE;
	}

	public enum TaskStatus {
		RUNNING,
		PAUSED,
		COMPLETED,
		CANCELLED
	}

	public static class PregenTask {
		public final String worldName;
		public final int centerX;
		public final int centerZ;
		public final int radiusChunks;
		public final int totalChunks;
		public final int skippedExisting;

		/** What the target world is: bundle/height when it is a twg world. */
		public final transient TwgWorldInfo twg;

		public int currentChunkIndex = 0;
		public TaskStatus status = TaskStatus.RUNNING;
		public long startTime = System.currentTimeMillis();
		public long lastSaveTime = System.currentTimeMillis();

		// Transient list of chunks to generate
		public transient List<ChunkPos> chunkList = new ArrayList<>();
		public transient Set<ChunkPos> inFlight = ConcurrentHashMap.newKeySet();
		public transient AtomicInteger completedCount = new AtomicInteger(0);

		public PregenTask(String worldName, int centerX, int centerZ, int radiusChunks, File dimensionDir, TwgWorldInfo twg) {
			this.worldName = worldName;
			this.centerX = centerX;
			this.centerZ = centerZ;
			this.radiusChunks = radiusChunks;
			this.twg = twg == null ? TwgWorldInfo.NONE : twg;

			int skipped = 0;
			// Build square coordinates only
			for (int dx = -radiusChunks; dx <= radiusChunks; dx++) {
				for (int dz = -radiusChunks; dz <= radiusChunks; dz++) {
					int cx = centerX + dx;
					int cz = centerZ + dz;

					// Option B: Auto-detect if chunk already exists on disk (.mca)
					if (dimensionDir != null && RegionChunkChecker.doesChunkExist(dimensionDir, cx, cz)) {
						skipped++;
						continue; // Skip chunk already generated!
					}
					chunkList.add(new ChunkPos(cx, cz));
				}
			}

			this.skippedExisting = skipped;

			// Sort spiral out from center
			chunkList.sort(Comparator.comparingInt(c -> {
				int dx = c.x() - centerX;
				int dz = c.z() - centerZ;
				return Math.max(Math.abs(dx), Math.abs(dz)); // Square rings
			}));
			this.totalChunks = chunkList.size();
		}
	}

	private final Map<String, PregenTask> activeTasks = new ConcurrentHashMap<>();
	private final int maxInFlight = 24;
	private final double maxMspt = 38.0;
	private volatile long lastDiskCheckMs;
	private volatile long lastDiskFreeBytes = Long.MAX_VALUE;
	private static final long MIN_FREE_DISK_BYTES = 20L * 1024L * 1024L * 1024L;

	public String statusJson() {
		StringBuilder sb = new StringBuilder("{\"tasks\":[");
		boolean first = true;
		for (PregenTask t : activeTasks.values()) {
			if (!first) sb.append(',');
			first = false;
			int done = t.completedCount.get();
			double pct = t.totalChunks > 0 ? (done * 100.0 / t.totalChunks) : 100.0;
			long elapsed = Math.max(1, (System.currentTimeMillis() - t.startTime) / 1000);
			double cps = (double) done / elapsed;
			sb.append(String.format(java.util.Locale.ROOT,
					"{\"world\":\"%s\",\"status\":\"%s\",\"radiusBlocks\":%d,\"done\":%d,\"total\":%d,\"skipped\":%d,\"percent\":%.1f,\"cps\":%.2f}",
					t.worldName, t.status, t.radiusChunks * 16, done, t.totalChunks, t.skippedExisting, pct, cps));
		}
		sb.append("]}");
		return sb.toString();
	}

	public synchronized boolean startTask(String worldName, int centerX, int centerZ, int radiusBlocks, CommandSourceStack source) {
		int radiusChunks = Math.max(1, radiusBlocks / 16);
		if (activeTasks.containsKey(worldName) && activeTasks.get(worldName).status == TaskStatus.RUNNING) {
			if (source != null) {
				source.sendFailure(Component.literal("§cมีงาน Pregen โลก " + worldName + " กำลังทำงานอยู่แล้ว"));
			}
			return false;
		}

		MinecraftServer server = source != null ? source.getServer() : null;
		File dimDir = null;
		TwgWorldInfo twg = TwgWorldInfo.NONE;
		if (server != null) {
			ServerLevel lvl = findLevel(server, worldName);
			if (lvl == null) {
				// No loaded level answers to that name: the job could never arm a
				// ticket, so it would report RUNNING forever without generating.
				if (source != null) {
					source.sendFailure(Component.literal("§cไม่พบโลก " + worldName
							+ " — ใช้ชื่อมิติที่โหลดอยู่ (overworld, the_nether, the_end) หรือชื่อ worlds/<name>"));
				}
				return false;
			}
			dimDir = getDimensionDirectory(server, lvl);
			twg = TwgWorldInfo.forLevel(server, lvl);
		}

		// A twg world is tall (2112) and expensive to generate; refuse to stack it
		// on top of Chunky, which would double the load for no extra coverage.
		if (twg.isTwg() && server != null && chunkyGenerating(server)) {
			if (source != null) {
				source.sendFailure(Component.literal(
						"§cChunky กำลังสร้างแผนที่อยู่ — รัน /chunky cancel ก่อนแล้วค่อยสั่ง pregen (ทำทีละตัว)"));
			}
			return false;
		}

		long side = (long) radiusChunks * 2L + 1L;
		long neededChunks = side * side;
		long estimateBytes = twg.isTwg() ? neededChunks * TWG_BYTES_PER_CHUNK : 0L;
		long freeBytes = dimDir != null ? dimDir.getUsableSpace() : 0L;
		long reserveBytes = RESERVE_GIB * 1024L * 1024L * 1024L;
		if (estimateBytes > 0 && freeBytes > 0 && freeBytes - estimateBytes < reserveBytes) {
			if (source != null) {
				source.sendFailure(Component.literal(String.format(Locale.ROOT,
						"§cพื้นที่ดิสก์ไม่พอ: ต้องใช้ประมาณ %.1f GiB แต่เหลือ %.1f GiB (กันสำรอง %d GiB)",
						estimateBytes / 1073741824.0, freeBytes / 1073741824.0, RESERVE_GIB)));
			}
			return false;
		}

		PregenTask task = new PregenTask(worldName, centerX >> 4, centerZ >> 4, radiusChunks, dimDir, twg);
		activeTasks.put(worldName, task);
		saveTaskState(task);
		final TwgWorldInfo pinned = twg;

		String msg = String.format("§aเริ่ม Pregen โลก §e%s §a(สี่เหลี่ยม รัศมี %d บล็อก | ต้องทำใหม่: §e%d ชังก์ §a| ข้ามของเดิม: §b%d ชังก์§a)",
				worldName, radiusBlocks, task.totalChunks, task.skippedExisting);
		LOGGER.info(msg);
		if (source != null) {
			source.sendSuccess(() -> Component.literal(msg), true);
			if (pinned.isTwg()) {
				source.sendSuccess(() -> Component.literal(
						"§7  โลกนี้ใช้ Time WorldGen: " + pinned.describe() + " §7(ใช้ความสูงจริงคำนวณดิสก์แล้ว)"), false);
			}
		}
		return true;
	}

	/**
	 * True when a Chunky job is running on this server. Reflective on purpose:
	 * timesmp must build and load without Chunky installed.
	 */
	public boolean chunkyGenerating(MinecraftServer server) {
		try {
			Class<?> provider = Class.forName("org.popcraft.chunky.ChunkyProvider");
			Object chunky = provider.getMethod("get").invoke(null);
			if (chunky == null) return false;
			Object tasks = chunky.getClass().getMethod("getTasks").invoke(chunky);
			if (tasks instanceof Collection<?> running) {
				return !running.isEmpty();
			}
		} catch (Throwable ignored) {
			// Chunky absent or API changed: treat as "not running".
		}
		return false;
	}

	public synchronized boolean pauseTask(String worldName, CommandSourceStack source) {
		String world = resolveTaskWorld(worldName, source);
		if (world == null) return false;
		PregenTask task = activeTasks.get(world);
		if (task != null && task.status == TaskStatus.RUNNING) {
			task.status = TaskStatus.PAUSED;
			saveTaskState(task);
			if (source != null) source.sendSuccess(() -> Component.literal("§eหยุดชั่วคราว Pregen โลก " + world), true);
			return true;
		}
		if (source != null) source.sendFailure(Component.literal("§cไม่มีงาน Pregen ที่กำลังทำงานในโลก " + world));
		return false;
	}

	public synchronized boolean resumeTask(String worldName, CommandSourceStack source) {
		String world = resolveTaskWorld(worldName, source);
		if (world == null) return false;
		PregenTask task = activeTasks.get(world);
		if (task != null && task.status == TaskStatus.PAUSED) {
			task.status = TaskStatus.RUNNING;
			if (source != null) source.sendSuccess(() -> Component.literal("§aทำต่อ Pregen โลก " + world), true);
			return true;
		}
		if (source != null) source.sendFailure(Component.literal("§cไม่มีงาน Pregen ที่หยุดพักอยู่ในโลก " + world));
		return false;
	}

	public synchronized boolean cancelTask(String worldName, CommandSourceStack source) {
		String world = resolveTaskWorld(worldName, source);
		if (world == null) return false;
		PregenTask task = activeTasks.remove(world);
		if (task != null) {
			task.status = TaskStatus.CANCELLED;
			deleteTaskState(world);
			if (source != null) source.sendSuccess(() -> Component.literal("§cยกเลิกงาน Pregen โลก " + world + " เรียบร้อย"), true);
			return true;
		}
		if (source != null) source.sendFailure(Component.literal("§cไม่มีงาน Pregen ในโลก " + world));
		return false;
	}

	/**
	 * The world a bare {@code pause|resume|cancel} acts on: the only job there
	 * is, so an admin does not have to remember the name; {@code null} with a
	 * message when there is none, or several and the name matters.
	 *
	 * @param worldName the world the command named, or {@code null}
	 * @return the world to act on, or {@code null} when the command failed
	 */
	private String resolveTaskWorld(String worldName, CommandSourceStack source) {
		if (worldName != null && !worldName.isBlank()) {
			return worldName;
		}
		if (activeTasks.isEmpty()) {
			if (source != null) source.sendFailure(Component.literal("§cไม่มีงาน Pregen ที่กำลังดำเนินการ"));
			return null;
		}
		if (activeTasks.size() == 1) {
			return activeTasks.keySet().iterator().next();
		}
		if (source != null) {
			source.sendFailure(Component.literal("§cมีงาน Pregen หลายโลกอยู่ — ระบุโลก: "
					+ String.join(", ", new TreeSet<>(activeTasks.keySet()))));
		}
		return null;
	}

	/**
	 * The pregen target name of the level a sender stands in, so
	 * {@code /pregen start <radius>} needs no world argument.
	 */
	public static String specForLevel(ServerLevel level) {
		net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> key = level.dimension();
		if (key.equals(net.minecraft.world.level.Level.OVERWORLD)) return "overworld";
		if (key.equals(net.minecraft.world.level.Level.NETHER)) return "the_nether";
		if (key.equals(net.minecraft.world.level.Level.END)) return "the_end";
		return key.identifier().toString();
	}

	public void showStatus(String worldName, CommandSourceStack source) {
		if (worldName != null) {
			PregenTask task = activeTasks.get(worldName);
			if (task == null) {
				source.sendFailure(Component.literal("§cไม่มีงาน Pregen ในโลก " + worldName));
				return;
			}
			printTaskStatus(task, source);
		} else {
			if (activeTasks.isEmpty()) {
				source.sendSuccess(() -> Component.literal("§7ไม่มีงาน Pregen ที่กำลังดำเนินการ"), false);
				return;
			}
			for (PregenTask t : activeTasks.values()) {
				printTaskStatus(t, source);
			}
		}
	}

	private void printTaskStatus(PregenTask task, CommandSourceStack source) {
		int done = task.completedCount.get();
		int total = task.totalChunks;
		double pct = total > 0 ? (done * 100.0 / total) : 100.0;
		long elapsedSec = (System.currentTimeMillis() - task.startTime) / 1000;
		double cps = elapsedSec > 0 ? (double) done / elapsedSec : 0.0;
		long leftSec = cps > 0 ? (long) ((total - done) / cps) : 0;

		String text = String.format("§6[%s] §fสถานะ: §e%s §7| §fเสร็จ: §a%d/%d (%.1f%%) §7| §fข้ามเดิม: §b%d §7| §fความเร็ว: §b%.1f ch/s §7| §fเหลือ: §e%02d:%02d",
				task.worldName, task.status, done, total, pct, task.skippedExisting, cps, leftSec / 60, leftSec % 60);
		source.sendSuccess(() -> Component.literal(text), false);
		if (task.twg.isTwg()) {
			source.sendSuccess(() -> Component.literal(
					"§7  มิติ: §b" + task.twg.describe()), false);
		}
	}

	/**
	 * Called every server tick from ServerTickEvents.END_SERVER_TICK.
	 */
	public void tick(MinecraftServer server) {
		if (activeTasks.isEmpty()) return;

		// Idle-aware adaptive throttling (admin-triggered only)
		int online = server.getPlayerList().getPlayerCount();
		if (online >= 4) return; // Pause dispatching when 4+ players are online
		int effectiveMaxInFlight = online == 0 ? maxInFlight : 4;
		double effectiveMaxMspt = online == 0 ? maxMspt : 26.0;

		// Heap guard (>78% used -> pause dispatching to prevent OOM)
		Runtime rt = Runtime.getRuntime();
		long maxMem = rt.maxMemory();
		if (maxMem > 0 && (double) (rt.totalMemory() - rt.freeMemory()) / maxMem > 0.78) {
			return;
		}

		// Disk guard (check every 30s; pause if < 20 GB free)
		long nowMs = System.currentTimeMillis();
		if (nowMs - lastDiskCheckMs > 30_000L) {
			lastDiskCheckMs = nowMs;
			lastDiskFreeBytes = server.getWorldPath(LevelResource.ROOT).toFile().getUsableSpace();
		}
		if (lastDiskFreeBytes < MIN_FREE_DISK_BYTES) {
			return;
		}

		// Check server load
		double currentMspt = server.getAverageTickTimeNanos() / 1_000_000.0;
		if (currentMspt > effectiveMaxMspt) {
			return;
		}

		for (Iterator<Map.Entry<String, PregenTask>> it = activeTasks.entrySet().iterator(); it.hasNext(); ) {
			Map.Entry<String, PregenTask> entry = it.next();
			PregenTask task = entry.getValue();

			if (task.status != TaskStatus.RUNNING) {
				if (task.status == TaskStatus.COMPLETED || task.status == TaskStatus.CANCELLED) {
					it.remove();
				}
				continue;
			}

			// Find ServerLevel for task
			ServerLevel level = findLevel(server, task.worldName);
			if (level == null) {
				continue;
			}

			// Pump tasks up to effectiveMaxInFlight
			while (task.inFlight.size() < effectiveMaxInFlight && task.currentChunkIndex < task.chunkList.size()) {
				ChunkPos pos = task.chunkList.get(task.currentChunkIndex++);
				task.inFlight.add(pos);

				// Non-blocking dispatch: arm the same FORCED ticket /forceload
				// uses and let the chunk system generate the chunk on its own
				// workers. Waiting on a chunk future here deadlocked against
				// c2me's async chunk system twice (180s watchdog kill, crash
				// 2026-12-24_09.06.32 / _09.26.42); a ticket never waits.
				level.getChunkSource().addTicketWithRadius(TicketType.FORCED, pos, 31);
			}

			// Save state periodically
			if (System.currentTimeMillis() - task.lastSaveTime > 10_000) {
				task.lastSaveTime = System.currentTimeMillis();
				saveTaskState(task);
			}

			// Drain chunks whose generation finished (ticket dispatch is
			// polled here instead of waited on).
			if (!task.inFlight.isEmpty()) {
				java.util.Iterator<ChunkPos> done = task.inFlight.iterator();
				while (done.hasNext()) {
					ChunkPos p = done.next();
					if (level.getChunkSource().getChunkNow(p.x(), p.z()) != null) {
						done.remove();
						level.getChunkSource().removeTicketWithRadius(TicketType.FORCED, p, 31);
						task.completedCount.incrementAndGet();
					}
				}
			}

			// Check completion
			if (task.currentChunkIndex >= task.chunkList.size() && task.inFlight.isEmpty()) {
				task.status = TaskStatus.COMPLETED;
				deleteTaskState(task.worldName);
				LOGGER.info("§aPregen โลก {} เสร็จสมบูรณ์! รวมสร้างใหม่ {} ชังก์ (ข้ามชังก์เดิม {})",
						task.worldName, task.totalChunks, task.skippedExisting);
				it.remove();
			}
		}
	}

	/** Resolves a pregen target name to the live level, or {@code null}. */
	public ServerLevel findLevel(MinecraftServer server, String worldName) {
		if (server == null || worldName == null || worldName.isBlank()) return null;
		String spec = worldName.trim();
		if ("main".equalsIgnoreCase(spec) || "overworld".equalsIgnoreCase(spec)) {
			return server.overworld();
		}
		// Full identifier (timesmp:main) or a bare dimension path (main).
		String path = spec.contains(":") ? spec.substring(spec.indexOf(':') + 1) : spec;
		for (ServerLevel lvl : server.getAllLevels()) {
			String id = lvl.dimension().identifier().toString();
			if (id.equalsIgnoreCase(spec) || lvl.dimension().identifier().getPath().equalsIgnoreCase(path)) {
				return lvl;
			}
		}
		return null;
	}

	/**
	 * The on-disk chunk folder for a level, used to skip chunks that already
	 * exist. The main overworld, its {@code DIM-1}/{@code DIM1} and the shared
	 * dimensions live under the main world folder; a managed world keeps its
	 * overworld and its own Nether/End under {@code worlds/<name>}.
	 */
	public File getDimensionDirectory(MinecraftServer server, ServerLevel level) {
		net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> key = level.dimension();
		String namespace = key.identifier().getNamespace();
		String path = key.identifier().getPath();
		File mainRoot = server.getWorldPath(LevelResource.ROOT).toFile();
		if (level == server.overworld() || key.equals(net.minecraft.world.level.Level.OVERWORLD)) {
			File modern = new File(mainRoot, "dimensions/minecraft/overworld");
			return modern.isDirectory() ? modern : mainRoot;
		}
		if (key.equals(net.minecraft.world.level.Level.NETHER)) {
			File modern = new File(mainRoot, "dimensions/minecraft/the_nether");
			return modern.isDirectory() ? modern : new File(mainRoot, "DIM-1");
		}
		if (key.equals(net.minecraft.world.level.Level.END)) {
			File modern = new File(mainRoot, "dimensions/minecraft/the_end");
			return modern.isDirectory() ? modern : new File(mainRoot, "DIM1");
		}
		// "timesmp" is the dimension namespace the timesmp mod creates its
		// worlds under; the literal keeps this mod free of a timesmp class
		// dependency (the branch is simply never taken without that mod).
		if ("timesmp".equals(namespace)) {
			File worldFolder = managedWorldFolder(server, level, path);
			if (worldFolder != null) {
				File modernOverworld = new File(worldFolder, "dimensions/minecraft/overworld");
				return modernOverworld.isDirectory() ? modernOverworld : worldFolder;
			}
		}
		return new File(new File(mainRoot, "dimensions"), namespace + "/" + path);
	}

	/** The folder of the managed world that owns {@code level}, or a best guess. */
	private File managedWorldFolder(MinecraftServer server, ServerLevel level, String path) {
		// Standalone pregen mod: there is no timesmp WorldManager to ask, so
		// worlds live in the default worlds/<name> folder next to the level
		// root - the same default the timesmp mod ships with.
		File mainRoot = server.getWorldPath(LevelResource.ROOT).toFile();
		return new File(new File(mainRoot.getParentFile(), "worlds"), path);
	}


	/**
	 * The pregen target name for a world and one of the shared vanilla
	 * dimensions: {@code main} + {@code nether} → {@code the_nether}.
	 */
	public static String dimensionSpec(String baseWorld, String kind) {
		String base = baseWorld == null ? "main" : baseWorld.trim();
		boolean main = "main".equalsIgnoreCase(base) || "overworld".equalsIgnoreCase(base);
		if ("nether".equalsIgnoreCase(kind)) return "the_nether";
		if ("end".equalsIgnoreCase(kind)) return "the_end";
		return base;
	}

	private File getSaveFile(String worldName) {
		// The game directory, not the working directory: a client launched from
		// a launcher (singleplayer) runs with the launcher's folder as the CWD.
		File dir = new File(FabricLoader.getInstance().getGameDir().toFile(), "config/timesmp/pregen");
		if (!dir.exists()) dir.mkdirs();
		return new File(dir, worldName + ".properties");
	}

	private void saveTaskState(PregenTask task) {
		try {
			Properties props = new Properties();
			props.setProperty("world", task.worldName);
			props.setProperty("centerX", String.valueOf(task.centerX));
			props.setProperty("centerZ", String.valueOf(task.centerZ));
			props.setProperty("radius", String.valueOf(task.radiusChunks));
			props.setProperty("currentIndex", String.valueOf(task.currentChunkIndex));
			props.setProperty("completed", String.valueOf(task.completedCount.get()));
			props.setProperty("status", task.status.name());
			// Record the twg pin so a resumed job notices when the bundle/height
			// changed under it (a twg MC bump rewrites this file).
			props.setProperty("twg", String.valueOf(task.twg.isTwg()));
			if (task.twg.isTwg()) {
				props.setProperty("bundle", String.valueOf(task.twg.bundle()));
				props.setProperty("height", String.valueOf(task.twg.height()));
				props.setProperty("minY", String.valueOf(task.twg.minY()));
				props.setProperty("buildTopY", String.valueOf(task.twg.buildTopY()));
			}

			try (FileWriter fw = new FileWriter(getSaveFile(task.worldName))) {
				props.store(fw, "TimeSMP Pregen State");
			}
		} catch (Exception e) {
			LOGGER.warn("Failed to save pregen state for {}: {}", task.worldName, e.getMessage());
		}
	}

	private void deleteTaskState(String worldName) {
		try {
			File f = getSaveFile(worldName);
			if (f.exists()) f.delete();
		} catch (Exception ignored) {}
	}
}
