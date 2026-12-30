package studio.timeandtime.pregen;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.server.level.TicketType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.*;
import java.util.concurrent.CompletableFuture;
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

	/**
	 * One {@code /pregen start} runs the whole sequence: when the overworld
	 * finishes, the nether starts, then the end — each centred on 0,0 (the
	 * nether at R/8 − 16 blocks so nether-side portals can never link outside
	 * the overworld border; the end at the same radius as the overworld).
	 */
	private static final Map<String, String> AUTO_CHAIN = Map.of(
			"overworld", "the_nether",
			"the_nether", "the_end");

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
		/** The radius the job was started with, in blocks — the auto-chain math ({@code R/8 …}) uses the original. */
		public final int radiusBlocks;
		public final int totalChunks;
		public final int skippedExisting;
		/** Chunks already on disk but left mid-generation (Status != full) — queued for repair. */
		public final int incompleteExisting;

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

		public PregenTask(String worldName, int centerX, int centerZ, int radiusChunks, int radiusBlocks, File dimensionDir, TwgWorldInfo twg) {
			this.worldName = worldName;
			this.centerX = centerX;
			this.centerZ = centerZ;
			this.radiusChunks = radiusChunks;
			this.radiusBlocks = radiusBlocks;
			this.twg = twg == null ? TwgWorldInfo.NONE : twg;

			int skipped = 0;
			int incompleteFound = 0;

			// Chunks saved while mid-generation (game force-closed during worldgen)
			// have Status != minecraft:full and are air/void in the world until a
			// player loads them. Detect them up front so the task re-loads and
			// finishes their generation instead of blindly skipping them.
			Set<Long> incomplete = RegionChunkChecker.findIncompleteChunks(
					dimensionDir,
					centerX - radiusChunks, centerX + radiusChunks,
					centerZ - radiusChunks, centerZ + radiusChunks);

			// Build square coordinates only
			for (int dx = -radiusChunks; dx <= radiusChunks; dx++) {
				for (int dz = -radiusChunks; dz <= radiusChunks; dz++) {
					int cx = centerX + dx;
					int cz = centerZ + dz;
					boolean isIncomplete = incomplete.contains(RegionChunkChecker.packChunkPos(cx, cz));

					// Option B: Auto-detect if chunk already exists on disk (.mca)
					if (dimensionDir != null && !isIncomplete
							&& RegionChunkChecker.doesChunkExist(dimensionDir, cx, cz)) {
						skipped++;
						continue; // Skip chunk already generated!
					}
					if (isIncomplete) incompleteFound++;
					chunkList.add(new ChunkPos(cx, cz));
				}
			}

			this.skippedExisting = skipped;
			this.incompleteExisting = incompleteFound;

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

	/**
	 * Throughput knobs. Every one of them can be overridden without rebuilding:
	 * either a JVM system property ({@code -Dtimesmp.pregen.maxInFlight=128}) or
	 * {@code config/timesmp/pregen-settings.properties}. Defaults are tuned for a
	 * dedicated pregen box — an idle server has no reason to hold itself back to
	 * interactive latency budgets.
	 *
	 * <ul>
	 *   <li>{@code maxInFlight} — chunks whose FORCED ticket is armed at once.</li>
	 *   <li>{@code ticketRadius} — ticket radius (level = 33 - radius); 31 is the
	 *       same value {@code /forceload} uses, and it also pulls the surrounding
	 *       ring into the same generation window.</li>
	 *   <li>{@code maxMspt} — dispatch pauses while the average tick time is over
	 *       this; only applies while nobody is online.</li>
	 *   <li>{@code maxMemUsedRatio} — dispatch pauses above this heap occupancy.</li>
	 *   <li>{@code minFreeDiskGiB} — dispatch pauses below this much free space.</li>
	 * </ul>
	 */
	private final int maxInFlight = intSetting("maxInFlight", 128);
	/** Chain overworld → nether → end after each job completes (autoChain=false to disable). */
	private final boolean autoChain = booleanSetting("autoChain", true);
	/** The overworld's radius, remembered across the nether job so the end job reuses it. */
	private volatile int chainBaseRadius;
	private final int ticketRadius = intSetting("ticketRadius", 31);
	private final double maxMspt = doubleSetting("maxMspt", 250.0);
	private final double maxMemUsedRatio = doubleSetting("maxMemUsedRatio", 0.92);
	private final long minFreeDiskBytes = (long) (doubleSetting("minFreeDiskGiB", 20.0) * 1024.0 * 1024.0 * 1024.0);
	private volatile long lastDiskCheckMs;
	private volatile long lastDiskFreeBytes = Long.MAX_VALUE;
	/** Progress line cadence for the server log (0 disables it). */
	private final long progressLogIntervalMs = (long) (doubleSetting("progressLogSeconds", 10.0) * 1000.0);
	private volatile long lastProgressLogMs;
	/** Ticks where the MSPT guard held dispatching back, reported on the next progress line. */
	private volatile long throttledMspt;

	/**
	 * Place the vanilla world border (the blue wall in-game) on the outer edge
	 * of the square being pre-generated, so players stop at the edge of the
	 * generated world instead of walking into not-yet-generated terrain.
	 * Default on; set {@code worldBorderOnPregen=false} to leave the border alone.
	 */
	private final boolean worldBorderOnPregen = booleanSetting("worldBorderOnPregen", true);

	/** Reads {@code timesmp.pregen.<name>} from the JVM, then from the settings file. */
	private static java.util.Properties settingsCache;

	private static java.util.Properties settings() {
		if (settingsCache != null) return settingsCache;
		java.util.Properties props = new java.util.Properties();
		try {
			File file = new File(FabricLoader.getInstance().getGameDir().toFile(), "config/timesmp/pregen-settings.properties");
			if (file.isFile()) {
				try (java.io.FileInputStream in = new java.io.FileInputStream(file)) {
					props.load(in);
				}
				LOGGER.info("โหลด pregen settings จาก {}", file.getName());
			}
		} catch (Exception e) {
			LOGGER.warn("อ่าน pregen-settings.properties ไม่ได้: {}", e.getMessage());
		}
		settingsCache = props;
		return props;
	}

	private static int intSetting(String name, int def) {
		return (int) Math.round(doubleSetting(name, def));
	}

	/** Reads a true/false setting (also accepts 1/0, yes/no, on/off). */
	private static boolean booleanSetting(String name, boolean def) {
		String raw = System.getProperty("timesmp.pregen." + name);
		if (raw == null || raw.isBlank()) raw = settings().getProperty(name);
		if (raw == null || raw.isBlank()) return def;
		String v = raw.trim().toLowerCase(Locale.ROOT);
		if (v.equals("true") || v.equals("1") || v.equals("yes") || v.equals("on")) return true;
		if (v.equals("false") || v.equals("0") || v.equals("no") || v.equals("off")) return false;
		LOGGER.warn("ค่า {} = '{}' ไม่ใช่ true/false — ใช้ค่า default {}", name, raw, def);
		return def;
	}

	private static double doubleSetting(String name, double def) {
		String raw = System.getProperty("timesmp.pregen." + name);
		if (raw == null || raw.isBlank()) raw = settings().getProperty(name);
		if (raw == null || raw.isBlank()) return def;
		try {
			return Double.parseDouble(raw.trim());
		} catch (NumberFormatException e) {
			LOGGER.warn("ค่า {} = '{}' ไม่ใช่ตัวเลข — ใช้ค่า default {}", name, raw, def);
			return def;
		}
	}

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
					t.worldName, t.status, t.radiusBlocks, done, t.totalChunks, t.skippedExisting, pct, cps));
		}
		sb.append("]}");
		return sb.toString();
	}

	public synchronized boolean startTask(String worldName, int centerX, int centerZ, int radiusBlocks, CommandSourceStack source) {
		return startTask(worldName, centerX, centerZ, radiusBlocks, source,
				source != null ? source.getServer() : null);
	}

	/**
	 * The real start. {@code server} is passed explicitly so the auto-chain
	 * (overworld → nether → end) can start the next job with {@code source == null}.
	 */
	public synchronized boolean startTask(String worldName, int centerX, int centerZ, int radiusBlocks, CommandSourceStack source, MinecraftServer server) {
		int radiusChunks = Math.max(1, radiusBlocks / 16);
		if (activeTasks.containsKey(worldName) && activeTasks.get(worldName).status == TaskStatus.RUNNING) {
			if (source != null) {
				source.sendFailure(Component.literal("§cมีงาน Pregen โลก " + worldName + " กำลังทำงานอยู่แล้ว"));
			}
			return false;
		}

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

		PregenTask task = new PregenTask(worldName, centerX >> 4, centerZ >> 4, radiusChunks, radiusBlocks, dimDir, twg);
		activeTasks.put(worldName, task);
		saveTaskState(task);
		final TwgWorldInfo pinned = twg;
		if (server != null && worldBorderOnPregen) {
			ServerLevel lvl = findLevel(server, worldName);
			if (lvl != null) applyPregenWorldBorder(lvl, task);
		}

		String msg = String.format("§aเริ่ม Pregen โลก §e%s §a(สี่เหลี่ยม รัศมี %d บล็อก | ต้องทำใหม่: §e%d ชังก์ §a| ซ่อมชังก์ค้าง gen: §d%d §a| ข้ามของเดิม: §b%d ชังก์§a)",
				worldName, radiusBlocks, task.totalChunks, task.incompleteExisting, task.skippedExisting);
		LOGGER.info(msg);
		LOGGER.info("Pregen scan {}: พบ chunk ค้างสถานะ (Status != full) {} ชังก์ — จะโหลด/gen ต่อให้ครบ",
				worldName, task.incompleteExisting);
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
	 * Puts the vanilla world border (the blue wall visible in-game) on the outer
	 * edge of the square being pre-generated. The border is square like the
	 * pregen task: chunks {@code [centerChunk - r .. centerChunk + r]} cover the
	 * blocks {@code [centerChunk*16 - r*16, (centerChunk + r + 1)*16)}, whose
	 * centre is the middle of the centre chunk and whose side is (2r+1)*16.
	 * The border is SavedData of the level, so it survives restarts.
	 */
	private void applyPregenWorldBorder(ServerLevel level, PregenTask task) {
		try {
			double centerBlockX = task.centerX * 16.0 + 8.0;
			double centerBlockZ = task.centerZ * 16.0 + 8.0;
			double side = (2.0 * task.radiusChunks + 1.0) * 16.0;
			WorldBorder border = level.getWorldBorder();
			border.setCenter(centerBlockX, centerBlockZ);
			border.setSize(side);
			LOGGER.info("ตั้ง world border (บาเรียสีฟ้า) ที่ขอบสี่เหลี่ยม pregen: center=({}, {}) size={} บล็อก (รัศมี {} บล็อก)",
					centerBlockX, centerBlockZ, side, task.radiusChunks * 16);
		} catch (Throwable e) {
			LOGGER.warn("ตั้ง world border ไม่ได้: {}", e.toString());
		}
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
	// ------------------------------------------------------------------
	// Distant Horizons LOD pregen — fires DH's own /dh pregen once.
	// ------------------------------------------------------------------
	/**
	 * Chunk radius handed to {@code /dh pregen start}; 0 disables the trigger.
	 * Read like every other knob from {@code config/timesmp/pregen-settings.properties}.
	 */
	private final int dhPregenRadius = intSetting("dhPregenRadius", 0);
	private final int dhPregenOriginX = intSetting("dhPregenOriginX", 0);
	private final int dhPregenOriginZ = intSetting("dhPregenOriginZ", 0);
	private boolean dhPregenStarted;
	private int dhPregenAttempts;
	private long dhPregenNextAttemptMs;
	/** The direct-API pregen future (singleplayer) — ticked to keep DH's queue draining. */
	private volatile CompletableFuture<?> dhPregenFuture;
	private int dhPregenTriggerCooldown;
	private int dhPregenDiagCounter;

	/**
	 * Runs DH's pregen through the command dispatcher with the server's own
	 * command source (permission level 4 — exactly what {@code /dh pregen}
	 * requires). A load-time datapack function would run at level 2 and be
	 * rejected, so the command is issued from here instead.
	 *
	 * <p>Retries every 5s (max 60 tries) because DH registers its command and
	 * its server world a few ticks after the server is up. On a dedicated
	 * server without DH the {@code dh} root node is absent and this switches
	 * itself off for good.
	 */
	private void maybeStartDhPregen(MinecraftServer server) {
		if (dhPregenRadius <= 0 || dhPregenStarted || dhPregenAttempts >= 60) return;
		long now = System.currentTimeMillis();
		if (now < dhPregenNextAttemptMs) return;
		dhPregenNextAttemptMs = now + 5_000L;
		dhPregenAttempts++;
		try {
			if (server.getCommands().getDispatcher().getRoot().getChild("dh") != null) {
				String cmd = String.format(Locale.ROOT, "dh pregen start minecraft:overworld %d %d %d",
						dhPregenOriginX, dhPregenOriginZ, dhPregenRadius);
				int rc = server.getCommands().getDispatcher().execute(cmd, server.createCommandSourceStack());
				dhPregenStarted = rc > 0;
				if (dhPregenStarted) {
					LOGGER.info("สั่ง DH LOD pregen: '{}' (rc={})", cmd, rc);
				} else {
					LOGGER.warn("DH LOD pregen คืน rc={} (ครั้งที่ {}) — จะลองใหม่", rc, dhPregenAttempts);
				}
				return;
			}
			// No /dh command in the dispatcher: DH registers it only from its
			// dedicated-server entrypoint, so singleplayer/client worlds never
			// get it. Drive DH's PregenManager directly instead (returns false
			// while DH's world isn't ready yet — we retry on the next tick).
			dhPregenStarted = startDhPregenDirect(server);
			if (dhPregenStarted) {
				LOGGER.info("สั่ง DH LOD pregen โดยตรงผ่าน API (ไม่มีคำสั่ง /dh ในโลกนี้): origin=({}, {}), radius={}",
						dhPregenOriginX, dhPregenOriginZ, dhPregenRadius);
			} else {
				LOGGER.warn("DH LOD pregen ยังเริ่มไม่ได้ (ครั้งที่ {}) — จะลองใหม่", dhPregenAttempts);
			}
		} catch (Exception e) {
			LOGGER.warn("DH LOD pregen ยังเริ่มไม่ได้ (ครั้งที่ {}): {}", dhPregenAttempts, e.toString());
		}
	}

	/**
	 * Calls DH's public pregen API reflectively — {@code PregenManager#startPregen}
	 * is what {@code /dh pregen start} runs under the hood, and a fresh
	 * {@code PregenManager} instance carries all of its own state, so this works
	 * without the command tree. Returns {@code false} when DH's world isn't
	 * registered yet (safe to retry), throws on unexpected failures.
	 */
	private boolean startDhPregenDirect(MinecraftServer server) throws Exception {
		Class<?> sharedApi = Class.forName("com.seibel.distanthorizons.core.api.internal.SharedApi");
		Object dhServerWorld = sharedApi.getMethod("tryGetDhServerWorld").invoke(null);
		if (dhServerWorld == null) return false; // DH world not ready yet

		Class<?> wrapperCls = Class.forName("com.seibel.distanthorizons.common.wrappers.world.ServerLevelWrapper");
		Object levelWrapper = wrapperCls.getMethod("getWrapper", ServerLevel.class)
				.invoke(null, server.getLevel(Level.OVERWORLD));
		Class<?> posCls = Class.forName("com.seibel.distanthorizons.core.pos.blockPos.DhBlockPos2D");
		Object origin = posCls.getConstructor(int.class, int.class)
				.newInstance(dhPregenOriginX, dhPregenOriginZ);
		Object dhPregenManager = Class.forName("com.seibel.distanthorizons.core.generation.PregenManager")
				.getDeclaredConstructor().newInstance();
		Method startPregen = null;
		for (Method m : dhPregenManager.getClass().getMethods()) {
			if (m.getName().equals("startPregen") && m.getParameterCount() == 3) {
				startPregen = m;
				break;
			}
		}
		if (startPregen == null) throw new NoSuchMethodException("DH PregenManager.startPregen");
		CompletableFuture<?> future = (CompletableFuture<?>) startPregen.invoke(
				dhPregenManager, levelWrapper, origin, dhPregenRadius);
		future.whenComplete((result, throwable) -> {
			if (throwable != null) {
				LOGGER.warn("DH LOD pregen ล้มเหลว: {}", throwable.toString());
			} else {
				LOGGER.info("DH LOD pregen เสร็จสมบูรณ์ (ครบ radius {})", dhPregenRadius);
			}
			this.dhPregenFuture = null;
		});
		this.dhPregenFuture = future;
		return true;
	}

	/**
	 * While the direct-API pregen is pending, poke DH's world-gen queue once a
	 * second. {@code startPregen} only <i>submits</i> section tasks — draining
	 * {@code waitingTaskByPos} is normally kicked off by the render-side LOD
	 * request state, which never fires while nobody moves the camera. Without
	 * this tick the queue stalls mid-spiral (observed: frozen at radius 216/260
	 * with all DH threads idle).
	 */
	private void tickDhWorldGenQueue(MinecraftServer server) {
		CompletableFuture<?> future = this.dhPregenFuture;
		if (future == null || future.isDone()) return;
		if (--this.dhPregenTriggerCooldown > 0) return;
		this.dhPregenTriggerCooldown = 20; // once per second
		try {
			Class<?> sharedApi = Class.forName("com.seibel.distanthorizons.core.api.internal.SharedApi");
			Object dhServerWorld = sharedApi.getMethod("tryGetDhServerWorld").invoke(null);
			if (dhServerWorld == null) return;
			Class<?> wrapperCls = Class.forName("com.seibel.distanthorizons.common.wrappers.world.ServerLevelWrapper");
			Object levelWrapper = wrapperCls.getMethod("getWrapper", ServerLevel.class)
					.invoke(null, server.getLevel(Level.OVERWORLD));
			Object dhLevel = findMethod(dhServerWorld, "getLevel", 1).invoke(dhServerWorld, levelWrapper);
			Object provider = findMethod(dhLevel, "getFullDataProvider", 0).invoke(dhLevel);
			Object queueRef = provider.getClass().getField("worldGenQueueRef").get(provider);
			Object queue = ((java.util.concurrent.atomic.AtomicReference<?>) queueRef).get();
			if (queue == null) return;
			// Every 10s: dump the queue's internals so a stall is diagnosable.
			if (++this.dhPregenDiagCounter % 10 == 0) {
				Class<?> proxyCls = Class.forName("com.seibel.distanthorizons.core.world.DhApiWorldProxy");
				Object proxy = proxyCls.getField("INSTANCE").get(null);
				boolean loaded = (Boolean) proxyCls.getMethod("worldLoaded").invoke(proxy);
				boolean readOnly = (Boolean) proxyCls.getMethod("tryGetReadOnly").invoke(proxy);
				Field waiting = queue.getClass().getDeclaredField("waitingTaskByPos");
				waiting.setAccessible(true);
				int waitingCount = ((java.util.Map<?, ?>) waiting.get(queue)).size();
				Field inProgress = queue.getClass().getDeclaredField("inProgressGenTasksByLodPos");
				inProgress.setAccessible(true);
				int inProgressCount = ((java.util.Map<?, ?>) inProgress.get(queue)).size();
				LOGGER.info("DH queue diag: worldLoaded={}, readOnly={}, waiting={}, inProgress={}, queueClass={}",
						loaded, readOnly, waitingCount, inProgressCount, queue.getClass().getSimpleName());
			}
			Class<?> posCls = Class.forName("com.seibel.distanthorizons.core.pos.blockPos.DhBlockPos2D");
			Object origin = posCls.getConstructor(int.class, int.class)
					.newInstance(dhPregenOriginX, dhPregenOriginZ);
			findMethod(queue, "startAndSetTargetPos", 1).invoke(queue, origin);
		} catch (Exception e) {
			LOGGER.warn("กระตุ้น DH world gen queue ไม่ได้: {}", e.toString());
		}
	}

	/** First public method with the given name and arity (DH's signatures vary by level). */
	private static Method findMethod(Object target, String name, int paramCount) throws NoSuchMethodException {
		for (Method m : target.getClass().getMethods()) {
			if (m.getName().equals(name) && m.getParameterCount() == paramCount) return m;
		}
		throw new NoSuchMethodException(target.getClass().getName() + "." + name);
	}

	public void tick(MinecraftServer server) {
		maybeStartDhPregen(server);
		tickDhWorldGenQueue(server);
		if (activeTasks.isEmpty()) return;

		// Idle-aware adaptive throttling (admin-triggered only)
		int online = server.getPlayerList().getPlayerCount();
		if (online >= 4) return; // Pause dispatching when 4+ players are online
		int effectiveMaxInFlight = online == 0 ? maxInFlight : 4;
		double effectiveMaxMspt = online == 0 ? maxMspt : 26.0;

		// Heap guard (pause dispatching before the GC starts thrashing)
		Runtime rt = Runtime.getRuntime();
		long maxMem = rt.maxMemory();
		if (maxMem > 0 && (double) (rt.totalMemory() - rt.freeMemory()) / maxMem > maxMemUsedRatio) {
			return;
		}

		// Disk guard (check every 30s; pause if free space drops below the reserve)
		long nowMs = System.currentTimeMillis();
		if (nowMs - lastDiskCheckMs > 30_000L) {
			lastDiskCheckMs = nowMs;
			lastDiskFreeBytes = server.getWorldPath(LevelResource.ROOT).toFile().getUsableSpace();
		}
		if (lastDiskFreeBytes < minFreeDiskBytes) {
			return;
		}

		// Check server load
		double currentMspt = server.getAverageTickTimeNanos() / 1_000_000.0;
		if (currentMspt > effectiveMaxMspt) {
			throttledMspt++;
			return;
		}

		// Successor of a completing job in the auto-chain, started after the
		// iteration so starting a task cannot disturb the running iterator.
		String chainWorld = null;
		int chainRadius = 0;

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
				level.getChunkSource().addTicketWithRadius(TicketType.FORCED, pos, ticketRadius);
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
						level.getChunkSource().removeTicketWithRadius(TicketType.FORCED, p, ticketRadius);
						task.completedCount.incrementAndGet();
					}
				}
			}

			// Progress line: ch/s, what is holding the dispatcher back, and how
			// much heap the forced ticket window is actually keeping alive.
			if (progressLogIntervalMs > 0 && System.currentTimeMillis() - lastProgressLogMs >= progressLogIntervalMs) {
				lastProgressLogMs = System.currentTimeMillis();
				long elapsedSec = Math.max(1, (System.currentTimeMillis() - task.startTime) / 1000);
				double usedPercent = maxMem > 0 ? (rt.totalMemory() - rt.freeMemory()) * 100.0 / maxMem : 0.0;
				double percent = task.totalChunks > 0 ? task.completedCount.get() * 100.0 / task.totalChunks : 100.0;
				LOGGER.info(String.format(java.util.Locale.ROOT,
						"Pregen %s %d/%d (%.1f%%) | %.1f ch/s | inFlight %d/%d | mspt %.1f | heap %.0f%% | mspt-throttle %d",
						task.worldName, task.completedCount.get(), task.totalChunks, percent,
						task.completedCount.get() / (double) elapsedSec,
						task.inFlight.size(), effectiveMaxInFlight, currentMspt, usedPercent, throttledMspt));
				throttledMspt = 0;
			}

			// Check completion
			if (task.currentChunkIndex >= task.chunkList.size() && task.inFlight.isEmpty()) {
				task.status = TaskStatus.COMPLETED;
				deleteTaskState(task.worldName);
				LOGGER.info("§aPregen โลก {} เสร็จสมบูรณ์! รวมสร้างใหม่ {} ชังก์ (ข้ามชังก์เดิม {})",
						task.worldName, task.totalChunks, task.skippedExisting);
				it.remove();
				String next = autoChain ? AUTO_CHAIN.get(task.worldName) : null;
				if (next != null) {
					chainWorld = next;
					// nether: R/8 − 16 (block) so a nether-side portal at the edge
					// still links inside the overworld border; end: the overworld's
					// own radius, remembered here because the nether job only knows
					// its own (much smaller) one.
					if ("the_nether".equals(next)) {
						chainBaseRadius = task.radiusBlocks;
						chainRadius = Math.max(16, task.radiusBlocks / 8 - 16);
					} else {
						chainRadius = chainBaseRadius > 0 ? chainBaseRadius : task.radiusBlocks * 8;
					}
				}
			}
		}

		if (chainWorld != null) {
			startChainedTask(server, chainWorld, chainRadius);
		}
	}

	/**
	 * Starts the next pregen of the overworld → nether → end sequence. Runs
	 * with {@code source == null}: the level lookup, the world border and the
	 * chat broadcast all come from the server itself.
	 */
	private void startChainedTask(MinecraftServer server, String worldName, int radiusBlocks) {
		if (server == null || activeTasks.containsKey(worldName)) return;
		if (findLevel(server, worldName) == null) {
			LOGGER.warn("ข้าม pregen ต่ออัตโนมัติ: ไม่พบโลก {}", worldName);
			return;
		}
		if (!startTask(worldName, 0, 0, radiusBlocks, null, server)) return;
		String msg = String.format(Locale.ROOT,
				"§aPregen ต่ออัตโนมัติ → §e%s §a(สี่เหลี่ยม รัศมี %d บล็อก รอบ 0,0)",
				worldName, radiusBlocks);
		LOGGER.info(msg);
		server.getPlayerList().broadcastSystemMessage(Component.literal(msg), false);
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
