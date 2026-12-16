package studio.timeandtime.claimmap;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Shows the sell price and the warehouse price of the item held in the main
 * hand on the action bar for a few seconds whenever the player selects a
 * priced item, then lets it disappear again.
 *
 * <p>Vanilla clients cannot render a tooltip the server injects, so this is
 * the server-only stand-in for "hover an item in the inventory and see what it
 * is worth". Only the sell price of the held item is shown — the warehouse
 * stock line was removed because it cluttered the bar and answered a question
 * nobody asked while playing. The line stays for
 * {@code handPriceActionbarShowSeconds} (3 by default) after which it is
 * cleared, so it never permanently covers the action bar. The line is
 * also skipped while another overlay (teleport countdown, zone announcement,
 * spawn protection, world switch) owns the action bar.
 *
 * <p>The item the player holds is checked every server tick, so switching to
 * a priced item shows its line on the very next tick instead of waiting for
 * the refresh interval. Only the (heavier, warehouse-locked) price lookup is
 * throttled to {@code handPriceActionbarSeconds}, which is enough to keep a
 * changing price current without recomputing it 20 times a second.
 *
 * <p>The line appears every time a priced item is selected, including after
 * emptying the hand: the price is a lookup, not a notification, so a player who
 * puts the item away and takes it out again expects to see it again.
 */
public final class HeldItemPriceTicker {
	private final ClaimMapConfig config;
	private final PriceService prices;
	private final ShopManager shop;
	/** Per-player visibility state of the price line. */
	private final Map<UUID, ShowState> states = new HashMap<>();

	public HeldItemPriceTicker(ClaimMapConfig config, PriceService prices, ShopManager shop) {
		this.config = config;
		this.prices = prices;
		this.shop = shop;
	}

	/**
	 * Runs at 10 Hz. Item switching is visible on the next refresh, which is
	 * 100 ms - faster than a player can read - and this halves the per-player
	 * inventory/price work on a busy server.
	 */
	private static final int TICK_STRIDE = 2;

	public void tick(MinecraftServer server) {
		if (server.getTickCount() % TICK_STRIDE != 0) return;
		long now = System.currentTimeMillis();

		Map<UUID, ShowState> next = new HashMap<>();
		for (ServerPlayer p : java.util.List.copyOf(server.getPlayerList().getPlayers())) {
			ShowState s = states.get(p.getUUID());
			if (s != null) next.put(p.getUUID(), s);
		}
		states.clear();
		states.putAll(next);
		ActionBar.prune(states.keySet());

		if (!config.handPriceActionbarEnabled) {
			clearAll(server);
			return;
		}

		long showMs = Math.max(1, config.handPriceActionbarShowSeconds) * 1000L;
		long refreshMs = Math.max(1, config.handPriceActionbarSeconds) * 1000L;
		for (ServerPlayer player : java.util.List.copyOf(server.getPlayerList().getPlayers())) {
			try {
				render(player, now, showMs, refreshMs);
			} catch (RuntimeException e) {
				ClaimMap.LOGGER.warn("[timesmp] Held-item price overlay failed for {}: {}",
						player.getScoreboardName(), e.getMessage());
			}
		}
	}

	private void render(ServerPlayer player, long now, long showMs, long refreshMs) {
		if (ActionBar.busy(player.getUUID())) return;
		if (!player.isAlive()) return;

		ItemStack stack = player.getMainHandItem();
		String itemId = (stack == null || stack.isEmpty()) ? "" : ItemCodecs.idOf(stack);
		String key = itemId.isEmpty() ? null : itemId;
		ShowState state = states.computeIfAbsent(player.getUUID(), k -> new ShowState());

		// Rebuild the price line only when the held item changed (show it right
		// away) or the refresh interval elapsed (keep a moving price current).
		String line = state.line;
		if (state.shouldProbe(key, now, refreshMs)) {
			line = lineFor(stack, itemId);
		}

		String action = state.update(key, line, now, showMs);
		if (action != null) ActionBar.sendPrice(player, action);
	}

	/** The overlay text for a single item (durability + enchantments), or {@code null} when unpriced. */
	private String lineFor(ItemStack stack, String itemId) {
		if (itemId.isEmpty() || !ItemRegistryAdapter.exists(itemId) || prices.isBlocked(itemId)) {
			return null;
		}
		long sell = shop.sellUnitPrice(stack);
		if (sell <= 0) return null;
		String line = format(ItemRegistryAdapter.label(itemId), sell, config.currencyName);
		int enchantBonus = EnchantPricing.bonusPercent(stack, config);
		if (enchantBonus > 0) {
			line += " §d✦+" + enchantBonus + "%";
		}
		return line;
	}

	private void clearAll(MinecraftServer server) {
		if (states.isEmpty()) return;
		for (ServerPlayer player : java.util.List.copyOf(server.getPlayerList().getPlayers())) {
			ShowState s = states.get(player.getUUID());
			if (s != null && s.clear() != null) ActionBar.sendPrice(player, "");
		}
		states.clear();
	}

	/**
	 * One overlay line: {@code [ราคา] Diamond » ขาย 12.50}.
	 * Prices are minor units (1 eria = 100), formatted like every other screen.
	 * The warehouse stock segment was removed on request: the bar only answers
	 * "what is this worth when I sell it".
	 */
	public static String format(String label, long sellUnits, String currency) {
		StringBuilder sb = new StringBuilder(64);
		sb.append("§7[ราคา] §f").append(label);
		if (sellUnits > 0) {
			sb.append(" §8» §aขาย ").append(Money.format(sellUnits, currency));
		}
		return sb.toString();
	}

	/**
	 * Decides what to send to the action bar: the line when a newly selected
	 * item should be shown, {@code ""} when the line must be turned off, and
	 * {@code null} when nothing should be sent. Pure logic, unit-tested.
	 */
	static final class ShowState {
		/** Currently selected item id ({@code null} = nothing selectable). */
		private String key;
		/** Whether the line is on screen right now. */
		private boolean visible;
		/** When the current showing started. */
		private long shownAt;
		/** The line text currently associated with {@link #key}. */
		private String line;
		/** When {@link #line} was last looked up (for the refresh interval). */
		private long lineAt;
		/** Last held item id we looked up a price for, priced or not. */
		private String probedKey;

		/**
		 * Marks and reports whether the price for {@code key} should be looked
		 * up now: always for a newly held item (so the line appears instantly),
		 * and otherwise only while it is visible and the refresh interval has
		 * passed. Unpriced items are remembered too, so a held item with no
		 * price is not re-looked-up every tick. Pure logic, unit-tested.
		 */
		boolean shouldProbe(String key, long now, long refreshMs) {
			if (key == null) return false;
			if (!key.equals(probedKey) || (visible && now - lineAt >= refreshMs)) {
				probedKey = key;
				lineAt = now;
				return true;
			}
			return false;
		}

		/**
		 * @param newKey  held item id, or {@code null} when there is no priced item
		 * @param newLine the price line for {@code newKey}, or {@code null}
		 * @param now     current time (ms)
		 * @param showMs  how long the line stays on screen
		 * @return text to send, or {@code null} to keep the bar untouched
		 */
		String update(String newKey, String newLine, long now, long showMs) {
			if (newKey == null || newLine == null) {
				// Nothing to show anymore: turn the line off once, if it is on.
				boolean wasVisible = visible;
				key = null;
				line = null;
				visible = false;
				shownAt = 0;
				return wasVisible ? "" : null;
			}
			if (!newKey.equals(key)) {
				// Newly selected item (or the same stack picked up again after the
				// hand was empty): always show the line. Suppressing the repeat
				// made the price look broken when a player swapped items in and
				// out of the same slot.
				key = newKey;
				line = newLine;
				visible = true;
				shownAt = now;
				return newLine;
			}
			if (!visible) {
				// Same item already shown and turned off; keep it off.
				line = newLine;
				return null;
			}
			boolean changed = !newLine.equals(line);
			line = newLine;
			if (now - shownAt >= showMs) {
				visible = false;
				shownAt = 0;
				return "";
			}
			// Still on screen: refresh the text only when the price moved.
			return changed ? newLine : null;
		}

		/** Turns the line off if it is on; {@code null} when there is nothing to clear. */
		String clear() {
			if (!visible) return null;
			visible = false;
			shownAt = 0;
			return "";
		}
	}
}
