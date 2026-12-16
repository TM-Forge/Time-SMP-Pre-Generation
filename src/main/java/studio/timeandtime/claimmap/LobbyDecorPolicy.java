package studio.timeandtime.claimmap;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Decisions behind the lobby decoration guard (see {@link LobbyDecorationGuard}):
 * which drops are an arrow shot in the lobby, and whether a held stack is one of
 * the lobby's framed decorations.
 */
final class LobbyDecorPolicy {

	private LobbyDecorPolicy() {
	}

	/**
	 * An arrow lying in the lobby was shot there: the map places none loose, and a
	 * lobby player cannot fill an inventory to drop from.
	 */
	static boolean isArrowDrop(ItemStack stack) {
		if (stack == null || stack.isEmpty()) return false;
		Item item = stack.getItem();
		return item == Items.ARROW || item == Items.SPECTRAL_ARROW || item == Items.TIPPED_ARROW;
	}

	/**
	 * True when {@code held} matches what a lobby frame is decorated with. The
	 * component comparison matters: a named or enchanted copy is a different item
	 * and is left alone.
	 */
	static boolean isLobbyDecoration(ItemStack held, Iterable<ItemStack> decorations) {
		if (held == null || held.isEmpty() || decorations == null) return false;
		for (ItemStack deco : decorations) {
			if (deco != null && !deco.isEmpty() && ItemStack.isSameItemSameComponents(held, deco)) {
				return true;
			}
		}
		return false;
	}
}
