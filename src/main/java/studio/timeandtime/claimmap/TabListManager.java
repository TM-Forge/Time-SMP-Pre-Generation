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
			// The Nether has no clock of its own: its "time" would be a frozen
			// 18000, so the footer does not give it a line at all. The End is
			// disabled on this server and was already skipped above.
			if (lvl.dimensionType().hasFixedTime()) continue;
			// A managed world only earns a line once somebody is in it, so a long
			// list of empty worlds cannot push the important lines off screen.
			if (inside == 0) continue;
			baseFooter.append('\n').append(color).append(label).append(": §f")
					.append(formatMcTime(lvl.getDefaultClockTime()));
			if (inside > 0) baseFooter.append(" §7(").append(inside).append(')');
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

		AuctionManager auctions = cm == null ? null : cm.auctions();
		OrderManager orders = cm == null ? null : cm.orders();
		// Count once per refresh instead of once per player: the market lists are
		// shared, so N players cost one pass, not N passes.
		Map<String, int[]> marketCounts = countMarket(auctions, orders);

		for (ServerPlayer sp : players) {
			String footerStr = baseStr;
			String uuid = sp.getUUID().toString();
			// What this player has on the market right now. Counted per tick
			// from the in-memory lists (a few hundred entries at most) so the
			// number is never stale after a sale, a cancel or an expiry.
			footerStr += marketLines(marketCounts.get(uuid));
			if (econ != null) {
				long bal = econ.balance(sp.getUUID());
				footerStr += "\n§eเงินของคุณ: §6" + Money.format(bal) + " " + currency;
			}
			String key = headerStr + "\n" + footerStr;
			if (key.equals(lastTabPerPlayer.get(sp.getUUID()))) continue;
			lastTabPerPlayer.put(sp.getUUID(), key);
			sp.connection.send(new ClientboundTabListPacket(Component.literal(headerStr), Component.literal(footerStr)));
		}
	}

	/**
	 * The market line a player gets under the world clocks: how many of their
	 * items are listed on the auction house and how many buy orders they have
	 * open. Always printed, including {@code 0 / 0}, so the line keeps its place
	 * in the footer and a player can tell an empty market from a missing one.
	 */
	static Map<String, int[]> countMarket(AuctionManager auctions, OrderManager orders) {
		Map<String, int[]> counts = new HashMap<>();
		if (auctions != null) {
			for (AuctionManager.Auction a : auctions.all()) {
				if (a == null || !a.isActive() || a.seller == null) continue;
				counts.computeIfAbsent(a.seller, k -> new int[2])[0]++;
			}
		}
		if (orders != null) {
			for (OrderManager.Order o : orders.all()) {
				if (o == null || !o.isOpen() || o.buyer == null) continue;
				counts.computeIfAbsent(o.buyer, k -> new int[2])[1]++;
			}
		}
		return counts;
	}

	/** The market line for one player; a missing entry prints {@code 0 / 0}. */
	private static String marketLines(int[] counts) {
		int listed = counts == null ? 0 : counts[0];
		int open = counts == null ? 0 : counts[1];
		StringBuilder out = new StringBuilder();
		out.append("\n§6ตลาด: §fลงขาย §e").append(listed).append(" §fชิ้น");
		out.append(" §8| §fออเดอร์ §e").append(open).append(" §fรายการ");
		return out.toString();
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
