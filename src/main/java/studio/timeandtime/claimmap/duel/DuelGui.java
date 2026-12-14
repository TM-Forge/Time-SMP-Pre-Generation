package studio.timeandtime.claimmap.duel;

import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import studio.timeandtime.claimmap.GuiButtons;
import studio.timeandtime.claimmap.VirtualChestMenu;

import java.util.ArrayList;
import java.util.List;

/**
 * {@code /duel} — a chest GUI with one "open a challenge" button and the list of
 * challenges other players have open. Clicking a challenge accepts it.
 */
public final class DuelGui {
	private static final int HEADER_SLOT = 4;
	private static final int OPEN_SLOT = 11;
	private static final int LIST_FIRST = 27;
	private static final int LIST_SIZE = 18;

	private DuelGui() {
	}

	public static void open(ServerPlayer player, DuelManager duels) {
		if (player == null || duels == null) return;

		List<DuelManager.ChallengeInfo> challenges = duels.openChallenges();
		SimpleContainer container = new SimpleContainer(54);
		container.setItem(HEADER_SLOT, header(player, duels, challenges.size()));
		container.setItem(OPEN_SLOT, openButton(duels));

		int shown = Math.min(challenges.size(), LIST_SIZE);
		for (int i = 0; i < shown; i++) {
			DuelManager.ChallengeInfo info = challenges.get(i);
			container.setItem(LIST_FIRST + i, challengeEntry(player, info));
		}

		VirtualChestMenu.open(
				player,
				Component.literal("§8⚔ ท้าประลอง"),
				6,
				true,
				container,
				(slotIndex, mouseButton, input, sp) -> {
					if (slotIndex == OPEN_SLOT) {
						duels.openChallenge(sp);
						open(sp, duels);
					} else if (slotIndex >= LIST_FIRST && slotIndex < LIST_FIRST + LIST_SIZE) {
						int index = slotIndex - LIST_FIRST;
						if (index < challenges.size()) {
							DuelManager.ChallengeInfo info = challenges.get(index);
							if (duels.accept(sp, info.name())) {
								sp.closeContainer();
							} else {
								open(sp, duels);
							}
						}
					}
				},
				null
		);
	}

	private static ItemStack header(ServerPlayer player, DuelManager duels, int openCount) {
		ItemStack stack = new ItemStack(Items.NETHERITE_SWORD);
		stack.set(DataComponents.CUSTOM_NAME, Component.literal("§6§l⚔ ท้าประลอง"));
		List<Component> lore = new ArrayList<>();
		if (!duels.enabled()) {
			lore.add(Component.literal("§cระบบท้าประลองปิดอยู่"));
		} else {
			lore.add(Component.literal("§7เปิดท้าทุกคน — ใครกดรับก่อนได้เป็นคู่ต่อสู้"));
			lore.add(Component.literal("§7วาร์ปไปโลก §ffind §7จุดสุ่มเดียวกัน หันหน้า"));
			lore.add(Component.literal("§7ได้คุ้มครอง §f30 §7วิ (ช่วงเตรียมตัว)"));
			lore.add(Component.literal("§7ตาย = ของร่วงตามปกติ, ผู้แพ้กลับ §flobby"));
			lore.add(Component.literal("§7ผู้ชนะมีเวลา §f60 §7วิเก็บของ (§b/pl §7กลับก่อนได้)"));
			lore.add(Component.literal("§8————————————————"));
			lore.add(Component.literal("§7คำท้าที่เปิดอยู่: §f" + openCount));
		}
		stack.set(DataComponents.LORE, new ItemLore(lore));
		return stack;
	}

	private static ItemStack openButton(DuelManager duels) {
		return GuiButtons.button(GuiButtons.DUEL,
				Component.literal("§a§lลงท้าประลอง"),
				List.of(
						Component.literal("§7เปิดคำท้าให้ทุกคนในเซิร์ฟเวอร์"),
						Component.literal("§7คนแรกที่กดรับจะได้เป็นคู่ต่อสู้ของคุณ"),
						Component.literal("§8————————————————"),
						Component.literal("§b[คลิก] เปิดคำท้า")));
	}

	private static ItemStack challengeEntry(ServerPlayer player, DuelManager.ChallengeInfo info) {
		boolean self = info.id().equals(player.getUUID());
		ItemStack stack = new ItemStack(Items.IRON_SWORD);
		stack.set(DataComponents.CUSTOM_NAME, Component.literal(
				(self ? "§7" : "§e") + info.name() + (self ? " §7(คุณ)" : "")));
		List<Component> lore = new ArrayList<>();
		lore.add(Component.literal("§7เปิดคำท้าไว้"));
		lore.add(Component.literal("§7เหลือเวลา: §f" + info.secondsLeft() + " §7วิ"));
		lore.add(Component.literal("§8————————————————"));
		if (self) {
			lore.add(Component.literal("§7นี่คือคำท้าของคุณเอง"));
			lore.add(Component.literal("§7ยกเลิกได้ด้วย §f/duel cancel"));
		} else {
			lore.add(Component.literal("§b[คลิก] รับคำท้า"));
		}
		stack.set(DataComponents.LORE, new ItemLore(lore));
		return stack;
	}
}
