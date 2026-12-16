package studio.timeandtime.claimmap;

import net.minecraft.SharedConstants;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Decisions behind the lobby decoration guard (see {@link LobbyDecorationGuard}). */
class LobbyDecorPolicyTest {

	@BeforeEach
	void setUp() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		DataComponentMap defaults = DataComponentMap.builder()
				.set(DataComponents.MAX_STACK_SIZE, 64)
				.build();
		BuiltInRegistries.ITEM.listElements().forEach(holder -> {
			if (!holder.areComponentsBound()) holder.bindComponents(defaults);
		});
		ItemRegistryAdapter.init(null);
	}

	@Test
	void treatsEveryVanillaArrowAsALobbyDrop() {
		assertTrue(LobbyDecorPolicy.isArrowDrop(new ItemStack(Items.ARROW)), "arrow");
		assertTrue(LobbyDecorPolicy.isArrowDrop(new ItemStack(Items.SPECTRAL_ARROW)), "spectral arrow");
		assertTrue(LobbyDecorPolicy.isArrowDrop(new ItemStack(Items.TIPPED_ARROW)), "tipped arrow");
	}

	@Test
	void leavesOtherDropsAlone() {
		assertFalse(LobbyDecorPolicy.isArrowDrop(new ItemStack(Items.STICK)), "a stick");
		assertFalse(LobbyDecorPolicy.isArrowDrop(new ItemStack(Items.BOW)), "a bow");
		assertFalse(LobbyDecorPolicy.isArrowDrop(ItemStack.EMPTY), "nothing");
		assertFalse(LobbyDecorPolicy.isArrowDrop(null), "no stack");
	}

	@Test
	void takesBackOnlyTheExactDecoration() {
		List<ItemStack> decorations = List.of(new ItemStack(Items.DIAMOND, 3));
		assertTrue(LobbyDecorPolicy.isLobbyDecoration(new ItemStack(Items.DIAMOND, 3), decorations));
		assertTrue(LobbyDecorPolicy.isLobbyDecoration(new ItemStack(Items.DIAMOND, 64), decorations),
				"a partly stacked copy is still the decoration");
	}

	@Test
	void ignoresCopiesThatDifferInComponentsOrItem() {
		List<ItemStack> decorations = List.of(new ItemStack(Items.DIAMOND));
		ItemStack named = new ItemStack(Items.DIAMOND);
		named.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,
				net.minecraft.network.chat.Component.literal("ปลอม"));
		assertFalse(LobbyDecorPolicy.isLobbyDecoration(named, decorations), "renamed copy");
		assertFalse(LobbyDecorPolicy.isLobbyDecoration(new ItemStack(Items.EMERALD), decorations),
				"a different item");
		assertFalse(LobbyDecorPolicy.isLobbyDecoration(ItemStack.EMPTY, decorations), "empty hand");
		assertFalse(LobbyDecorPolicy.isLobbyDecoration(new ItemStack(Items.DIAMOND), List.of()),
				"no decorations recorded");
	}
}
