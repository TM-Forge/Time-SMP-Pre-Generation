package studio.timeandtime.claimmap;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.players.NameAndId;
import net.minecraft.server.players.UserWhiteList;
import net.minecraft.server.players.UserWhiteListEntry;

import java.io.File;
import java.io.FileWriter;
import java.util.*;

/**
 * TWhiteCommand: Manages whitelist specifically for offline/cracked accounts,
 * preserving the EXACT casing entered by the user (ตัวพิมพ์ใหญ่-ตัวพิมพ์เล็กตามที่พิมพ์).
 *
 * <p>Names are case-sensitive everywhere: {@code Steve} and {@code steve} are two
 * different entries, and removing {@code Steve} requires typing {@code Steve}
 * exactly (see {@link studio.timeandtime.claimmap.mixin.PlayerListWhitelistMixin},
 * which enforces the same at login).
 */
public class TWhiteCommand {

	public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(Commands.literal("twhite")
				.requires(src -> src.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_ADMIN))
				.then(Commands.literal("add")
						.then(Commands.argument("username", StringArgumentType.word())
								.executes(ctx -> {
									String username = StringArgumentType.getString(ctx, "username");
									return addWhitelist(ctx.getSource(), username);
								})))
				.then(Commands.literal("remove")
						.then(Commands.argument("username", StringArgumentType.word())
								.executes(ctx -> {
									String username = StringArgumentType.getString(ctx, "username");
									return removeWhitelist(ctx.getSource(), username);
								})))
				.then(Commands.literal("list")
						.executes(ctx -> listWhitelist(ctx.getSource())))
				.then(Commands.literal("reload")
						.executes(ctx -> reloadWhitelist(ctx.getSource()))));
	}

	private static int addWhitelist(CommandSourceStack source, String rawUsername) {
		MinecraftServer server = source.getServer();
		if (server == null) return 0;
		WebResult r = addName(server, rawUsername);
		if (!r.ok()) {
			source.sendFailure(Component.literal("§c[TWhite] " + r.message()));
			return 0;
		}
		source.sendSuccess(() -> Component.literal("§a[TWhite] " + r.message()), true);
		return 1;
	}

	/** Outcome of a whitelist change, shared by the command and the web admin page. */
	public record WebResult(boolean ok, String message) {
	}

	/**
	 * Adds {@code rawUsername} (exact casing) to the server whitelist and
	 * {@code twhite.txt}. Shared by {@code /twhite add} and the web admin page,
	 * which has no {@link CommandSourceStack}. Safe to call from an HTTP thread:
	 * the whitelist mutation and its save happen on the caller's thread, exactly
	 * like the command does.
	 */
	public static WebResult addName(MinecraftServer server, String rawUsername) {
		if (server == null) return new WebResult(false, "เซิร์ฟเวอร์ยังไม่พร้อม");
		String name = rawUsername == null ? "" : rawUsername.trim();
		if (name.isEmpty()) return new WebResult(false, "ต้องระบุชื่อผู้เล่น");
		if (containsName(server, name)) {
			return new WebResult(true, name + " มีอยู่ใน Whitelist แล้ว");
		}
		UUID offlineUuid = UUIDUtil.createOfflinePlayerUUID(name);
		NameAndId nameAndId = new NameAndId(offlineUuid, name);
		UserWhiteList whitelist = server.getPlayerList().getWhiteList();
		whitelist.add(new UserWhiteListEntry(nameAndId));
		try {
			whitelist.save();
		} catch (Exception e) {
			return new WebResult(false, "บันทึก whitelist.json ไม่สำเร็จ: " + e.getMessage());
		}
		addToTWhiteFile(name);
		return new WebResult(true, String.format("เพิ่ม %s (UUID เถื่อน %s) เข้า Whitelist แล้ว (คงตัวพิมพ์ตามที่พิมพ์)", name, offlineUuid));
	}

	/** Removes {@code rawUsername} (case-sensitive) from the whitelist and {@code twhite.txt}. */
	public static WebResult removeName(MinecraftServer server, String rawUsername) {
		if (server == null) return new WebResult(false, "เซิร์ฟเวอร์ยังไม่พร้อม");
		String name = rawUsername == null ? "" : rawUsername.trim();
		if (name.isEmpty()) return new WebResult(false, "ต้องระบุชื่อผู้เล่น");
		UserWhiteList whitelist = server.getPlayerList().getWhiteList();
		List<NameAndId> exact = new ArrayList<>();
		for (UserWhiteListEntry entry : whitelist.getEntries()) {
			NameAndId user = entry.getUser();
			if (user != null && name.equals(user.name())) exact.add(user);
		}
		for (NameAndId user : exact) {
			whitelist.remove(user);
		}
		boolean removedFromJson = !exact.isEmpty();
		boolean removedFromFile = removeFromTWhiteFile(name);
		if (!removedFromJson && !removedFromFile) {
			return new WebResult(false, "ไม่พบชื่อ " + name + " ใน Whitelist (ตรวจตัวพิมพ์ให้ตรง)");
		}
		try {
			whitelist.save();
		} catch (Exception e) {
			return new WebResult(false, "บันทึก whitelist.json ไม่สำเร็จ: " + e.getMessage());
		}
		return new WebResult(true, "ลบ " + name + " ออกจาก Whitelist เรียบร้อยแล้ว");
	}

	private static int removeWhitelist(CommandSourceStack source, String rawUsername) {
		MinecraftServer server = source.getServer();
		if (server == null) return 0;
		WebResult r = removeName(server, rawUsername);
		if (!r.ok()) {
			source.sendSuccess(() -> Component.literal("§e[TWhite] " + r.message()), false);
			return 0;
		}
		source.sendSuccess(() -> Component.literal("§c[TWhite] " + r.message()), true);
		return 1;
	}

	private static int listWhitelist(CommandSourceStack source) {
		MinecraftServer server = source.getServer();
		if (server == null) return 0;

		List<String> names = whitelistNames(server);
		if (names.isEmpty()) {
			source.sendSuccess(() -> Component.literal("§7[TWhite] ไม่มีรายชื่อใน Whitelist"), false);
			return 1;
		}

		source.sendSuccess(() -> Component.literal("§6[TWhite] รายชื่อใน Whitelist (" + names.size() + " คน): §e" + String.join("§7, §e", names)), false);
		return 1;
	}

	/** True when {@code name} (exact casing) is in the server whitelist or {@code twhite.txt}. */
	private static boolean containsName(MinecraftServer server, String name) {
		return whitelistNames(server).contains(name);
	}

	/**
	 * The effective TWhite whitelist: the server whitelist plus any names listed
	 * in {@code config/timesmp/twhite.txt}. Names are kept with their exact casing
	 * (so {@code Steve} and {@code steve} are distinct), mirroring what
	 * {@link studio.timeandtime.claimmap.mixin.PlayerListWhitelistMixin} accepts at
	 * login, so any feature that offers player names (e.g. {@code /pay}) stays in
	 * sync with {@code /twhite}.
	 */
	public static List<String> whitelistNames(MinecraftServer server) {
		Set<String> names = new LinkedHashSet<>();
		if (server != null) {
			for (String name : server.getPlayerList().getWhiteListNames()) {
				if (name != null && !name.isBlank()) {
					names.add(name);
				}
			}
		}
		File file = new File("config/timesmp/twhite.txt");
		if (file.exists()) {
			try (Scanner scanner = new Scanner(file)) {
				while (scanner.hasNextLine()) {
					String line = scanner.nextLine().trim();
					if (!line.isEmpty()) {
						names.add(line);
					}
				}
			} catch (Exception ignored) {}
		}
		return new ArrayList<>(names);
	}

	private static int reloadWhitelist(CommandSourceStack source) {
		MinecraftServer server = source.getServer();
		if (server == null) return 0;

		server.getPlayerList().reloadWhiteList();
		source.sendSuccess(() -> Component.literal("§a[TWhite] โหลด Whitelist ใหม่เรียบร้อยแล้ว"), true);
		return 1;
	}

	/** Appends {@code username} (exact casing) to {@code twhite.txt} when not already there. */
	private static void addToTWhiteFile(String username) {
		try {
			File dir = new File("config/timesmp");
			if (!dir.exists()) dir.mkdirs();
			File file = new File(dir, "twhite.txt");

			List<String> lines = new ArrayList<>();
			boolean present = false;
			if (file.exists()) {
				try (Scanner scanner = new Scanner(file)) {
					while (scanner.hasNextLine()) {
						String line = scanner.nextLine().trim();
						if (line.isEmpty()) continue;
						if (line.equals(username)) present = true;
						lines.add(line);
					}
				}
			}
			if (present) return;
			lines.add(username);

			try (FileWriter fw = new FileWriter(file, false)) {
				for (String name : lines) {
					fw.write(name + "\n");
				}
			}
		} catch (Exception ignored) {}
	}

	/** Removes every line equal (case-sensitive) to {@code username}; {@code true} when one was removed. */
	private static boolean removeFromTWhiteFile(String username) {
		try {
			File file = new File("config/timesmp", "twhite.txt");
			if (!file.exists()) return false;

			List<String> keep = new ArrayList<>();
			boolean removed = false;
			try (Scanner scanner = new Scanner(file)) {
				while (scanner.hasNextLine()) {
					String line = scanner.nextLine().trim();
					if (line.isEmpty()) continue;
					if (line.equals(username)) {
						removed = true;
						continue;
					}
					keep.add(line);
				}
			}
			try (FileWriter fw = new FileWriter(file, false)) {
				for (String name : keep) {
					fw.write(name + "\n");
				}
			}
			return removed;
		} catch (Exception e) {
			return false;
		}
	}
}
