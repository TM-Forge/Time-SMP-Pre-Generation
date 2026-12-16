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
 * {@code /duel} — the duel lobby screen.
 *
 * <p>Layout (6 rows): the header sword on the top row with the rules card
 * right beside it, the big "ลงท้าประลอง" button dead centre, and the list of
 * open challenges across rows 4-5. Slots that are not part of the layout are
 * left empty (no framing panes), and the menu is closed with Escape — there is
 * no close button.
 *
 * <p>Left-clicking a challenge accepts it. Right-clicking <b>your own</b>
 * challenge cancels it (the {@code /duel cancel} command still works too).
 *
 * <p>This screen is the intended way to accept: the announcement in chat is a
 * plain hint that points here, so a stray click can no longer start a fight.
 */
public final class DuelGui {
	private static final int ROWS = 6;
	private static final int SIZE = ROWS * 9; // 54

	private static final int HEADER_SLOT = 4;  // top row, centre (the sword)
	private static final int HOWTO_SLOT = 5;   // top row, right beside the sword
	private static final int OPEN_SLOT = 22;   // dead centre of the grid
	private static final int LIST_FIRST = 27;
	private static final int LIST_SIZE = 18;

	private DuelGui() {
	}

	public static void open(ServerPlayer player, DuelManager duels) {
		if (player == null || duels == null) return;

		List<DuelManager.ChallengeInfo> challenges = duels.openChallenges();
		SimpleContainer container = new SimpleContainer(SIZE);

		container.setItem(HEADER_SLOT, header(duels, challenges.size()));
		container.setItem(HOWTO_SLOT, howTo());
		container.setItem(OPEN_SLOT, openButton());

		int shown = Math.min(challenges.size(), LIST_SIZE);
		for (int i = 0; i < shown; i++) {
			container.setItem(LIST_FIRST + i, challengeEntry(player, challenges.get(i), i));
		}
		if (challenges.isEmpty()) {
			container.setItem(LIST_FIRST + 4, emptyEntry());
		}

		VirtualChestMenu.open(
				player,
				Component.literal("§0⚔ ท้าประลอง"),
				ROWS,
				true,
				container,
				(slotIndex, button, input, sp) -> {
					if (slotIndex == OPEN_SLOT) {
						duels.openChallenge(sp);
						open(sp, duels);
					} else if (slotIndex >= LIST_FIRST && slotIndex < LIST_FIRST + LIST_SIZE) {
						int index = slotIndex - LIST_FIRST;
						if (index >= challenges.size()) return;
						DuelManager.ChallengeInfo info = challenges.get(index);
						if (info.id().equals(sp.getUUID())) {
							// Right-click your own open challenge to cancel it.
							if (button == 1) {
								duels.cancelChallenge(sp);
								open(sp, duels);
							} else {
								sp.sendSystemMessage(Component.literal(
										"§7[ท้าประลอง] นี่คือคำท้าของคุณ — §cคลิกขวา§7 ที่รายการเพื่อยกเลิก"));
							}
						} else if (duels.accept(sp, info.name())) {
							sp.closeContainer();
						} else {
							open(sp, duels);
						}
					}
				},
				null
		);
	}

	private static ItemStack header(DuelManager duels, int openCount) {
		ItemStack stack = new ItemStack(Items.NETHERITE_SWORD);
		stack.set(DataComponents.CUSTOM_NAME, Component.literal("§6§l⚔ ท้าประลอง"));
		List<Component> lore = new ArrayList<>();
		if (!duels.enabled()) {
			lore.add(Component.literal("§cระบบท้าประลองปิดอยู่"));
		} else {
			lore.add(Component.literal("§7เปิดคำท้าให้ทุกคน — ใครกดรับก่อนได้เป็นคู่ต่อสู้"));
			lore.add(Component.literal("§7คำท้าที่เปิดอยู่ขณะนี้: §f" + openCount + " §7รายการ"));
			lore.add(Component.literal("§8————————————————"));
			lore.add(Component.literal("§7กดปุ่ม §aลงท้าประลอง §7ตรงกลางเพื่อเริ่ม"));
		}
		stack.set(DataComponents.LORE, new ItemLore(lore));
		return stack;
	}

	private static ItemStack howTo() {
		return GuiButtons.button(GuiButtons.HELP,
				Component.literal("§e§lกติกาการดวล"),
				List.of(
						Component.literal("§7• วาร์ปไปโลก §ffind §7จุดสุ่มเดียวกัน หันหน้า"),
						Component.literal("§7• ได้รับคุ้มครอง §f30 §7วินาที ช่วงเตรียมตัว"),
						Component.literal("§7• ตาย = ของร่วงตามปกติ, ผู้แพ้กลับ §flobby"),
						Component.literal("§7• ผู้ชนะมีเวลา §f60 §7วินาทีเก็บของ (§b/pl §7กลับก่อนได้)"),
						Component.literal("§8————————————————"),
						Component.literal("§7คำท้าของตัวเอง: §cคลิกขวา§7 เพื่อยกเลิก")));
	}

	private static ItemStack openButton() {
		return GuiButtons.button(GuiButtons.DUEL,
				Component.literal("§a§l⚔ ลงท้าประลอง"),
				List.of(
						Component.literal("§7เปิดคำท้าให้ทุกคนในเซิร์ฟเวอร์"),
						Component.literal("§7คนแรกที่กดรับจะได้เป็นคู่ต่อสู้ของคุณ"),
						Component.literal("§8————————————————"),
						Component.literal("§b[คลิก] เปิดคำท้า")));
	}

	private static ItemStack emptyEntry() {
		ItemStack stack = new ItemStack(Items.PAPER);
		stack.set(DataComponents.CUSTOM_NAME, Component.literal("§7§oยังไม่มีคำท้าที่เปิดอยู่"));
		stack.set(DataComponents.LORE, new ItemLore(List.of(
				Component.literal("§8————————————————"),
				Component.literal("§7กดปุ่ม §aลงท้าประลอง §7เพื่อเปิดคำท้า"))));
		return stack;
	}

	private static ItemStack challengeEntry(ServerPlayer player, DuelManager.ChallengeInfo info, int index) {
		boolean self = info.id().equals(player.getUUID());
		ItemStack stack = new ItemStack(self ? Items.SHIELD : Items.IRON_SWORD);
		// Anonymous list: never show the challenger's name. The click handler
		// still resolves the real name internally to start the duel.
		stack.set(DataComponents.CUSTOM_NAME, Component.literal(
				self ? "§7คำท้าของคุณ" : "§e§lผู้ท้าดวล #" + (index + 1)));
		List<Component> lore = new ArrayList<>();
		lore.add(Component.literal("§7เปิดคำท้าไว้ — รอผู้ท้าดวล"));
		lore.add(Component.literal("§7เหลือเวลา: §f" + info.secondsLeft() + " §7วินาที"));
		lore.add(Component.literal("§8————————————————"));
		if (self) {
			lore.add(Component.literal("§c[คลิกขวา] ยกเลิกคำท้านี้"));
			lore.add(Component.literal("§8(หรือพิมพ์ §f/duel cancel§8)"));
		} else {
			lore.add(Component.literal("§b[คลิก] รับคำท้าดวล"));
		}
		stack.set(DataComponents.LORE, new ItemLore(lore));
		return stack;
	}
}
