package studio.timeandtime.claimmap;

import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * Member roster of one claim, opened from the claim detail screen.
 *
 * <p>Lists every member with a clickable "remove" entry so the owner (or an
 * admin) can drop access without typing {@code /claim remove <name>}. Removing
 * an offline member works too: the roster stores UUIDs and the name is resolved
 * from the account database.
 */
public final class ClaimMembersGui {
	private static final int PAGE_SIZE = 36;
	private static final int FIRST_SLOT = 9;
	private static final int INFO_SLOT = 4;
	private static final int PREV_SLOT = 45;
	private static final int BACK_SLOT = 48;
	private static final int PAGE_SLOT = 49;
	private static final int NEXT_SLOT = 53;

	private ClaimMembersGui() {
	}

	public static void open(ServerPlayer player, RegionManager.CellData cell, RegionManager regions,
							ClaimMapConfig config, EconomyManager economy, int page,
							int returnCx, int returnCz) {
		if (player == null || cell == null || regions == null) return;
		String myUuid = player.getUUID().toString();
		boolean owner = cell.isOwner(myUuid);
		boolean admin = player.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_ADMIN);
		if (!owner && !admin) {
			player.sendSystemMessage(Component.literal("§cเฉพาะเจ้าของเขตหรือแอดมินเท่านั้นที่ดูรายชื่อสมาชิกได้"));
			return;
		}

		// Re-read the cell so a removal made on the previous page is reflected.
		RegionManager.CellData live = regions.get(cell.id) == null ? cell : regions.get(cell.id);
		List<String> members = new ArrayList<>(live.members == null ? List.of() : live.members);
		members.sort(Comparator.comparing(s -> resolveName(s).toLowerCase()));

		int pageCount = Math.max(1, (members.size() + PAGE_SIZE - 1) / PAGE_SIZE);
		int current = Math.max(0, Math.min(page, pageCount - 1));
		int start = current * PAGE_SIZE;
		int end = Math.min(members.size(), start + PAGE_SIZE);

		SimpleContainer container = new SimpleContainer(54);
		container.setItem(INFO_SLOT, GuiButtons.button(
				GuiButtons.HELP,
				Component.literal("§6§lสมาชิกในเขต " + live.id),
				List.of(
						Component.literal("§7จำนวนสมาชิก: §f" + members.size() + " §7คน"),
						Component.literal("§7หน้า: §f" + (current + 1) + "§7/§f" + pageCount),
						Component.literal("§8————————————————"),
						Component.literal("§c[คลิกซ้าย] ที่รายชื่อ = ลบสิทธิ์ทันที"),
						Component.literal("§7เพิ่มสมาชิกด้วย §f/claim add <ชื่อ>"))));

		if (members.isEmpty()) {
			container.setItem(22, GuiButtons.button(
					GuiButtons.HELP,
					Component.literal("§cยังไม่มีสมาชิกในเขตนี้"),
					List.of(
							Component.literal("§7เพิ่มได้ด้วยคำสั่ง §f/claim add <ชื่อผู้เล่น>"),
							Component.literal("§7สมาชิกอยู่ในเขตได้ ใช้ประตู/กล่อง แต่ก่อสร้างไม่ได้"))));
		} else {
			for (int i = start; i < end; i++) {
				container.setItem(FIRST_SLOT + (i - start), memberEntry(members.get(i)));
			}
		}

		if (current > 0) {
			container.setItem(PREV_SLOT, GuiButtons.button(GuiButtons.BACK,
					Component.literal("§e§l← หน้าก่อน"),
					List.of(Component.literal("§7กลับไปหน้า " + current))));
		}
		container.setItem(PAGE_SLOT, GuiButtons.button(GuiButtons.PARCEL,
				Component.literal("§e§lหน้า " + (current + 1) + "§7/§f" + pageCount),
				List.of(Component.literal("§7สมาชิกทั้งหมด: §f" + members.size() + " §7คน"))));
		if (end < members.size()) {
			container.setItem(NEXT_SLOT, GuiButtons.button(GuiButtons.NEXT,
					Component.literal("§e§lหน้าถัดไป →"),
					List.of(Component.literal("§7ไปหน้า " + (current + 2)))));
		}
		container.setItem(BACK_SLOT, GuiButtons.button(GuiButtons.BACK,
				Component.literal("§e< กลับไปหน้าจัดการเขต"),
				List.of()));

		VirtualChestMenu.open(
				player,
				Component.literal("§0สมาชิกเขต " + live.id),
				6,
				true,
				container,
				(slotIndex, mouseButton, input, sp) -> {
					if (slotIndex >= FIRST_SLOT && slotIndex < FIRST_SLOT + PAGE_SIZE) {
						int index = start + (slotIndex - FIRST_SLOT);
						if (index >= members.size()) return;
						String targetUuid = members.get(index);
						String targetName = resolveName(targetUuid);
						boolean ok = regions.removeMember(live.id, live.ownerUuid, targetUuid);
						if (ok) {
							sp.sendSystemMessage(Component.literal(
									"§aลบ §f" + targetName + " §aออกจากเขต §f" + live.id + " §aแล้ว"));
						} else {
							sp.sendSystemMessage(Component.literal("§cลบสมาชิกไม่สำเร็จ"));
						}
						open(sp, live, regions, config, economy, current, returnCx, returnCz);
					} else if (slotIndex == PREV_SLOT && current > 0) {
						open(sp, live, regions, config, economy, current - 1, returnCx, returnCz);
					} else if (slotIndex == NEXT_SLOT && end < members.size()) {
						open(sp, live, regions, config, economy, current + 1, returnCx, returnCz);
					} else if (slotIndex == BACK_SLOT) {
						ClaimMapGui.openCellDetail(sp, live, regions, config, economy, returnCx, returnCz);
					}
				},
				null);
	}

	private static ItemStack memberEntry(String uuid) {
		ItemStack stack = new ItemStack(Items.PLAYER_HEAD);
		stack.set(DataComponents.CUSTOM_NAME, Component.literal("§f" + resolveName(uuid)));
		List<Component> lore = new ArrayList<>();
		lore.add(Component.literal("§7สิทธิ์: §aสมาชิกเขต"));
		lore.add(Component.literal("§8————————————————"));
		lore.add(Component.literal("§c[คลิกซ้าย] ลบสิทธิ์สมาชิกคนนี้"));
		stack.set(DataComponents.LORE, new ItemLore(lore));
		return stack;
	}

	/** Online name, else the account name, else a short UUID. */
	private static String resolveName(String uuid) {
		try {
			UUID id = UUID.fromString(uuid);
			var server = ClaimMap.getServer();
			if (server != null) {
				var online = server.getPlayerList().getPlayer(id);
				if (online != null) return online.getScoreboardName();
			}
			ClaimMap mod = ClaimMap.instance();
			if (mod != null && mod.accounts() != null) {
				var name = mod.accounts().nameOf(id);
				if (name.isPresent() && !name.get().isBlank()) return name.get();
			}
		} catch (IllegalArgumentException ignored) {
			// Not a UUID (legacy entry): fall through to the raw text.
		}
		return uuid.length() > 8 ? uuid.substring(0, 8) + "…" : uuid;
	}
}
