package studio.timeandtime.claimmap;

import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/**
 * Restarts the server automatically on a fixed interval (default every 6 hours).
 *
 * <p>This scheduler only asks the running server to execute {@code stop}; it does
 * not relaunch the JVM. The generated {@code run.sh} wraps the JVM in a
 * supervisor loop that starts it again whenever it exits (unless the file
 * {@code .timesmp-no-restart} exists), so a scheduled stop becomes a restart.
 * Players see a chat countdown before the restart.</p>
 *
 * <p>The countdown is visible on the server console too, not only in chat: a
 * player who saw "5 seconds" and then a silent 90-second world backup assumed
 * the restart had been cancelled. The shutdown path is also announced, so the
 * gap between the last second and the JVM exiting is explained.</p>
 */
public final class AutoRestartScheduler {
	private static final Logger LOGGER = LoggerFactory.getLogger("timesmp");
	/** Countdown thresholds (seconds). Only those <= autoRestartWarnSeconds are used. */
	private static final long[] WARN_STEPS = {300, 180, 60, 30, 10, 5, 4, 3, 2, 1};
	/**
	 * How long after a restart the world backup is allowed to run. A shutdown
	 * backup takes ~70 s on this world and blocks the server thread; the mod
	 * skips it when a restart is already in progress so the countdown the
	 * players just watched actually ends in a restart.
	 */
	public static final long RESTART_GRACE_MS = 10L * 60_000L;

	private final ClaimMapConfig config;
	private final Supplier<MinecraftServer> server;
	private final Set<Long> warned = ConcurrentHashMap.newKeySet();
	private ScheduledExecutorService executor;
	private long nextRestartAt;
	private volatile boolean stopping;

	public AutoRestartScheduler(ClaimMapConfig config, Supplier<MinecraftServer> server) {
		this.config = config;
		this.server = server;
	}

	/** Called from {@code SERVER_STARTED}; starts a fresh interval. */
	public void start() {
		shutdown();
		if (!config.autoRestartEnabled || config.autoRestartHours <= 0) {
			LOGGER.info("[timesmp] Auto-restart disabled");
			return;
		}
		nextRestartAt = System.currentTimeMillis() + config.autoRestartHours * 3_600_000L;
		warned.clear();
		stopping = false;
		executor = Executors.newSingleThreadScheduledExecutor(Threads.named("timesmp-autorestart"));
		executor.scheduleAtFixedRate(this::tick, 1, 1, TimeUnit.SECONDS);
		LOGGER.info("[timesmp] Auto-restart every {}h (warn {}s before), next at {}",
				config.autoRestartHours, config.autoRestartWarnSeconds,
				java.time.format.DateTimeFormatter.ofPattern("HH:mm").format(
						java.time.Instant.ofEpochMilli(nextRestartAt)
								.atZone(java.time.ZoneId.systemDefault())));
	}

	/** Called from {@code SERVER_STOPPING}. */
	public void shutdown() {
		ScheduledExecutorService ex = executor;
		executor = null;
		if (ex != null) ex.shutdownNow();
	}

	/**
	 * True while a scheduled restart is counting down or already stopping the
	 * server. The shutdown backup reads this to skip the ~70 s world zip: the
	 * restart is what the players were told to expect, and a backup on top of
	 * it only made the server look frozen after the countdown ended.
	 */
	public boolean restartInProgress() {
		if (stopping) return true;
		MinecraftServer s = server.get();
		long now = System.currentTimeMillis();
		return s != null && executor != null && nextRestartAt - now <= RESTART_GRACE_MS;
	}

	private void tick() {
		if (stopping) return;
		MinecraftServer s = server.get();
		if (s == null) return;
		long remainingSec = (nextRestartAt - System.currentTimeMillis() + 999) / 1000;
		long warnSeconds = Math.max(0, config.autoRestartWarnSeconds);
		if (warnSeconds > 0) {
			for (long step : WARN_STEPS) {
				if (step <= warnSeconds && remainingSec <= step && warned.add(step)) {
					broadcast(s, step);
				}
			}
		}
		if (remainingSec <= 0) {
			stopping = true;
			LOGGER.info("[timesmp] Auto-restart: stopping server for the scheduled restart");
			s.execute(() -> {
				try {
					s.getCommands().performPrefixedCommand(s.createCommandSourceStack(), "stop");
				} catch (Throwable t) {
					LOGGER.warn("[timesmp] Auto-restart stop failed, halting: {}", t.getMessage());
					s.halt(false);
				}
			});
		}
	}

	private void broadcast(MinecraftServer s, long seconds) {
		String when;
		if (seconds >= 60 && seconds % 60 == 0) {
			when = (seconds / 60) + " นาที";
		} else {
			when = seconds + " วินาที";
		}
		String msg = "§e[Time SMP] §fเซิร์ฟเวอร์จะรีสตาร์ทอัตโนมัติใน §e" + when;
		LOGGER.info("[timesmp] Auto-restart countdown: {}s left", seconds);
		s.execute(() -> {
			s.getPlayerList().broadcastSystemMessage(Component.literal(msg), false);
			// A bell note draws attention to the restart countdown; the last
			// few seconds are emphasised with a pitch that rises as it nears.
			float pitch = seconds <= 5 ? 1.6f : 1.0f;
			for (net.minecraft.server.level.ServerPlayer player : java.util.List.copyOf(s.getPlayerList().getPlayers())) {
				NotifySounds.alert(player, pitch);
			}
		});
	}
}