package studio.timeandtime.claimmap;

import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundTabListPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Keeps the player list (Tab) grouped by the world each player is currently in.
 *
 * <p>The display name becomes {@code §e[lobby] §fName}, {@code §a[main] §fName}
 * or {@code §b[world] §fName}; the list order puts every player of the same
 * world next to each other (lobby first, then main, then the rest). Vanilla only
 * refreshes a player's list entry on join, so the entry is re-broadcast whenever
 * the label changes (for example after a /wo warp) and periodically to undo any
 * vanilla refresh that would otherwise drop the world prefix.
 *
 * <p>26.3's {@code ServerPlayer#getTabListDisplayName}/{@code getTabListOrder}
 * are constant stubs with no backing fields, so {@link mixin.ServerPlayerTabListMixin}
 * feeds the values computed here into every {@code ClientboundPlayerInfoUpdatePacket.Entry}.
 */
public final class TabListManager {
	private static final int REFRESH_TICKS = 200;
	private static final DateTimeFormatter REAL_CLOCK = DateTimeFormatter.ofPattern("HH:mm");
	private static final ZoneId BANGKOK = ZoneId.of("Asia/Bangkok");

	private record Sent(String key, int tick) {
	}

	private final Map<UUID, Sent> lastSent = new HashMap<>();

	public void tick(MinecraftServer server) {
		if (server == null) return;
		int now = server.getTickCount();
		if (now % 20 != 0) return;
		List<ServerPlayer> players = List.copyOf(server.getPlayerList().getPlayers());
		if (players.isEmpty()) {
			lastSent.clear();
			return;
		}
		for (ServerPlayer player : players) {
			String world = worldName(player);
			String key = world + '\u0000' + order(world);
			Sent prev = lastSent.get(player.getUUID());
			if (prev != null && prev.key().equals(key) && now - prev.tick() < REFRESH_TICKS) continue;
			lastSent.put(player.getUUID(), new Sent(key, now));
			refresh(server, player);
		}
		// Forget players that logged out so a re-join starts clean.
		lastSent.keySet().removeIf(uuid -> server.getPlayerList().getPlayer(uuid) == null);
		updateDaylightCycle(server);
		broadcastWorldTimes(server);
	}

	private static final Map<net.minecraft.core.Holder<net.minecraft.world.clock.WorldClock>, Boolean> lastClockPaused = new java.util.HashMap<>();

	/** Pauses each world's clock independently when no players are in it (lobby keeps real-world clock). */
	private static void updateDaylightCycle(MinecraftServer server) {
		var clockManager = server.clockManager();
		Map<net.minecraft.core.Holder<net.minecraft.world.clock.WorldClock>, Boolean> clockHasPlayers = new java.util.HashMap<>();
		for (ServerLevel lvl : server.getAllLevels()) {
			if (studio.timeandtime.claimmap.world.WorldManager.isLobby(lvl)) continue;
			var optClock = lvl.dimensionType().defaultClock();
			if (optClock.isEmpty()) continue;
			var clock = optClock.get();
			boolean hasPlayers = !lvl.players().isEmpty();
			clockHasPlayers.merge(clock, hasPlayers, (a, b) -> a || b);
		}
		for (var entry : clockHasPlayers.entrySet()) {
			var clock = entry.getKey();
			boolean shouldPause = !entry.getValue();
			Boolean prev = lastClockPaused.get(clock);
			if (prev == null || prev != shouldPause) {
				try {
					clockManager.setPaused(clock, shouldPause);
					lastClockPaused.put(clock, shouldPause);
				} catch (Throwable ignored) {
				}
			}
		}
	}

	private static final Map<UUID, String> lastTabPerPlayer = new HashMap<>();

	/** Sends a per-player Tab list header/footer with world times, clear timer, and player balance. */
	private static void broadcastWorldTimes(MinecraftServer server) {
		var players = List.copyOf(server.getPlayerList().getPlayers());
		if (players.isEmpty()) {
			lastTabPerPlayer.clear();
			return;
		}
		lastTabPerPlayer.keySet().removeIf(uuid -> server.getPlayerList().getPlayer(uuid) == null);

		StringBuilder baseFooter = new StringBuilder();
		String realTime = ZonedDateTime.now(BANGKOK).format(REAL_CLOCK);
		baseFooter.append("§eLobby: §f").append(realTime);

		ServerLevel overworld = server.overworld();
		if (overworld != null) {
			baseFooter.append("\n§aMain: §f").append(formatMcTime(overworld.getDefaultClockTime()));
		}
		// The Nether, the End and every managed world get their own line, so a
		// player can always see which dimension each clock belongs to. A
		// dimension without a day/night clock (the Nether, the End) shows the
		// player count instead of a meaningless time.
		java.util.List<ServerLevel> others = new java.util.ArrayList<>();
		for (ServerLevel lvl : server.getAllLevels()) {
			if (lvl == overworld) continue;
			if (studio.timeandtime.claimmap.world.WorldManager.isLobby(lvl)) continue;
			// The End is disabled on this server and its line was only noise.
			if (studio.timeandtime.claimmap.world.DimensionLabel.isEnd(
					studio.timeandtime.claimmap.world.WorldLabels.label(lvl))) continue;
			others.add(lvl);
		}
		others.sort(java.util.Comparator.comparingInt(
				studio.timeandtime.claimmap.world.WorldLabels::order));
		for (ServerLevel lvl : others) {
			int inside = lvl.players().size();
			String label = studio.timeandtime.claimmap.world.WorldLabels.label(lvl);
			String color = studio.timeandtime.claimmap.world.WorldLabels.color(lvl);
			// Only worlds somebody is in, plus the shared Nether/End while they
			// are enabled: a long list of empty managed worlds would push the
			// important lines out of the footer.
			boolean shared = studio.timeandtime.claimmap.world.DimensionLabel.NETHER.equals(label)
					|| studio.timeandtime.claimmap.world.DimensionLabel.END.equals(label);
			if (inside == 0 && !shared) continue;
			baseFooter.append('\n').append(color).append(label).append(": §f");
			// Dimensions with a fixed time (the Nether at 18000, the End at 6000)
			// carry a clock holder like any other level, so `defaultClock()` is
			// true for them and the footer printed a time that never moves. Only
			// a level with a real day/night cycle gets a clock here; the rest
			// show how many players are inside.
			boolean hasClock = !lvl.dimensionType().hasFixedTime();
			if (hasClock) {
				baseFooter.append(formatMcTime(lvl.getDefaultClockTime()));
				if (inside > 0) baseFooter.append(" §7(").append(inside).append(')');
			} else {
				baseFooter.append(inside).append(" คน");
			}
		}

		long clearSec = GroundItemCleaner.secondsLeft();
		if (clearSec > 0) {
			// Minutes-only until the final minute, so the footer text (and thus the
			// tab packet) does not change every single second.
			baseFooter.append("\n\n§7ล้างไอเท็มในอีก §6");
			if (clearSec >= 60) {
				baseFooter.append(clearSec / 60).append(" §7นาที");
			} else {
				baseFooter.append(clearSec).append(" §7วิ");
			}
		}

		String headerStr = "§6§lTime SMP §7(" + players.size() + " ออนไลน์)";
		String baseStr = baseFooter.toString();
		ClaimMap cm = ClaimMap.instance();
		EconomyManager econ = cm == null ? null : cm.economy();
		String currency = (cm != null && cm.config() != null && cm.config().currencyName != null)
				? cm.config().currencyName : "Eria";

		for (ServerPlayer sp : players) {
			String footerStr = baseStr;
			if (econ != null) {
				long bal = econ.balance(sp.getUUID());
				footerStr = baseStr + "\n§eเงินของคุณ: §6" + Money.format(bal) + " " + currency;
			}
			String key = headerStr + "\n" + footerStr;
			if (key.equals(lastTabPerPlayer.get(sp.getUUID()))) continue;
			lastTabPerPlayer.put(sp.getUUID(), key);
			sp.connection.send(new ClientboundTabListPacket(Component.literal(headerStr), Component.literal(footerStr)));
		}
	}

	private static String formatMcTime(long dayTime) {
		// Quantised to 10 in-game minutes: see GameClock.
		return studio.timeandtime.claimmap.world.GameClock.icon(dayTime) + "§f"
				+ studio.timeandtime.claimmap.world.GameClock.format(dayTime);
	}

	private static void refresh(MinecraftServer server, ServerPlayer player) {
		ClientboundPlayerInfoUpdatePacket packet = new ClientboundPlayerInfoUpdatePacket(
				EnumSet.of(ClientboundPlayerInfoUpdatePacket.Action.UPDATE_DISPLAY_NAME,
						ClientboundPlayerInfoUpdatePacket.Action.UPDATE_LIST_ORDER),
				List.of(player));
		server.getPlayerList().broadcastAll(packet);
	}

	/** Tab list name for one player; used by the ServerPlayer mixin. */
	public static Component displayNameFor(ServerPlayer player) {
		if (player == null || player.level() == null) return null;
		return Component.literal(studio.timeandtime.claimmap.world.WorldLabels.prefix(player.level())
				+ player.getScoreboardName());
	}

	/** Tab list sort order for one player; used by the ServerPlayer mixin. */
	public static int orderFor(ServerPlayer player) {
		if (player == null || player.level() == null) return 0;
		return order(worldName(player));
	}

	private static int order(String world) {
		return studio.timeandtime.claimmap.world.DimensionLabel.order(world);
	}

	private static String worldName(ServerPlayer player) {
		if (player == null || player.level() == null) return "unknown";
		return studio.timeandtime.claimmap.world.WorldLabels.label(player.level());
	}
}
