package studio.timeandtime.claimmap;

import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Periodically removes dropped {@link ItemEntity}s from every loaded world.
 *
 * <p>Only item entities are touched: player inventories, containers, mail,
 * markets and auctions are never scanned. Experience orbs are intentionally
 * left alone. Items with custom names are cleared too.
 *
 * <p>Warnings are sent through the action bar at the configured number of
 * seconds before each sweep. The first sweep happens one full interval after
 * the server starts.
 */
public final class GroundItemCleaner {
	private final ClaimMapConfig cfg;
	private final Set<Integer> warned = new HashSet<>();
	private String cachedWarningSpec;
	private int[] cachedWarnings = new int[0];

	private static volatile long lastSecondsLeft = -1L;

	public static long secondsLeft() {
		return lastSecondsLeft;
	}

	public GroundItemCleaner(ClaimMapConfig cfg) {
		this.cfg = cfg;
	}

	public void tick(MinecraftServer server) {
		if (server == null || !cfg.itemClearEnabled || cfg.itemClearSeconds <= 0) return;

		long intervalTicks = cfg.itemClearSeconds * 20L;
		long tick = server.getTickCount();
		long remainder = tick % intervalTicks;

		if (remainder == 0L && tick > 0L) {
			clear(server);
			warned.clear();
			return;
		}

		// Remaining seconds rounded up, so a warning fires once when the
		// countdown reaches (or just passes) its threshold.
		long secondsLeft = (intervalTicks - remainder + 19L) / 20L;
		lastSecondsLeft = secondsLeft;
		for (int warning : warnings()) {
			if (warning > 0 && secondsLeft <= warning && warned.add(warning)) {
				String message = String.format(cfg.itemClearMessage, warning);
				for (ServerPlayer player : java.util.List.copyOf(server.getPlayerList().getPlayers())) {
					ActionBar.send(player, message);
					NotifySounds.click(player);
				}
			}
		}
	}

	private void clear(MinecraftServer server) {
		int count = sweep(server);
		int worlds = 0;
		for (ServerLevel ignored : server.getAllLevels()) worlds++;

		if (count > 0) {
			ClaimMap.LOGGER.info("[timesmp] Cleared {} dropped items across {} worlds", count, worlds);
			Component message = Component.literal("§c[ล้างไอเท็ม] ล้างไอเท็มบนพื้นแล้ว " + count + " ชิ้น");
			for (ServerPlayer player : java.util.List.copyOf(server.getPlayerList().getPlayers())) {
				player.sendSystemMessage(message);
				NotifySounds.alert(player);
			}
		} else {
			ClaimMap.LOGGER.debug("[timesmp] Item clear found no dropped items across {} worlds", worlds);
		}
	}

	/**
	 * Deletes every dropped item still reachable, without messaging anyone —
	 * meant to run from {@code SERVER_STOPPING}.
	 *
	 * <p>Separate from the timed sweep because nobody is left to warn, so the
	 * countdown has no meaning, and because it runs before the world backup: the
	 * zip then holds the cleaned world instead of items that will be gone on the
	 * next start.</p>
	 *
	 * <p>Scope, stated plainly: this reaches exactly what
	 * {@code level.getAllEntities()} reaches, i.e. chunks that are still loaded.
	 * It does <em>not</em> reach chunks that already dropped out of memory —
	 * every public entity query goes through
	 * {@code EntitySectionStorage.forEachAccessibleNonEmptySection}, which skips
	 * sections whose visibility is no longer {@code isAccessible()}, so there is
	 * no supported way to list them without force-loading. Those are
	 * {@link GroundItemVanisher}'s job: they get the tag when the chunk demotes
	 * and are refused when it loads again.</p>
	 *
	 * @return how many items were discarded
	 */
	public int sweepOnShutdown(MinecraftServer server) {
		if (server == null || !cfg.itemClearOnShutdown) return 0;
		int count = sweep(server);
		if (count > 0) {
			ClaimMap.LOGGER.info("[timesmp] Shutdown clear removed {} dropped items", count);
		} else {
			ClaimMap.LOGGER.debug("[timesmp] Shutdown clear found no dropped items");
		}
		return count;
	}

	/**
	 * Discards every live {@link ItemEntity} the server can currently see.
	 */
	private static int sweep(MinecraftServer server) {
		Set<ItemEntity> items = new HashSet<>();
		for (ServerLevel level : server.getAllLevels()) {
			for (Entity entity : level.getAllEntities()) {
				if (!(entity instanceof ItemEntity item)) continue;
				if (!item.isAlive() || item.isRemoved()) continue;
				items.add(item);
			}
		}
		for (ItemEntity item : items) {
			item.discard();
		}
		return items.size();
	}

	private int[] warnings() {
		String spec = cfg.itemClearWarnings == null ? "" : cfg.itemClearWarnings.trim();
		if (spec.equals(cachedWarningSpec)) return cachedWarnings;
		cachedWarningSpec = spec;
		if (spec.isEmpty()) {
			cachedWarnings = new int[0];
			return cachedWarnings;
		}
		List<Integer> out = new ArrayList<>();
		for (String part : spec.split(",")) {
			try {
				int value = Integer.parseInt(part.trim());
				if (value > 0) out.add(value);
			} catch (NumberFormatException ignored) {
				// Ignore malformed warnings rather than failing the whole sweep.
			}
		}
		cachedWarnings = out.stream().mapToInt(Integer::intValue).toArray();
		return cachedWarnings;
	}
}
