package studio.timeandtime.claimmap.anticheat;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;
import studio.timeandtime.claimmap.ClaimMapConfig;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** OP-only {@code /ac} commands for Anti-Cheat & Anti-Xray management. */
public final class AntiCheatCommands {
	private AntiCheatCommands() {
	}

	public static void register(CommandDispatcher<CommandSourceStack> dispatcher,
			ClaimMapConfig config, AntiCheatManager ac) {
		dispatcher.register(Commands.literal("ac")
				.requires(src -> src.permissions().hasPermission(Permissions.COMMANDS_OWNER))
				.then(Commands.literal("status").executes(ctx -> {
					ctx.getSource().sendSuccess(() -> Component.literal(
							"§6[Anti-Cheat] §fmode=§e" + config.antiCheatMode
									+ " §fkickVL=§e" + config.antiCheatKickVl
									+ " §7| §6[Anti-Xray] §fenabled=§e" + config.antiXrayEnabled
									+ " §fmode=§e" + config.antiXrayMode
									+ " §fmaxY=§e" + config.antiXrayMaxY
									+ " §fedge=§e" + (config.antiXrayEdgeOpaque ? "on" : "off")
									+ " §fstrict=§e" + (config.antiXrayStrict ? "on" : "off")
									+ " §fradius=§e" + config.antiXrayUpdateRadius), false);
					ctx.getSource().sendSuccess(() -> Component.literal(
							"§6[Anti-Freecam] §fchecks=§e" + (config.antiCheatFreecamEnabled ? "on" : "off")
									+ " §fhover=§e" + config.antiCheatFreecamHoverSeconds + "s"
									+ " §fidleLog=§e" + config.antiCheatFreecamIdleLogSeconds + "s"
									+ " §freach=§e" + (config.antiCheatFreecamReachEnabled
											? "on(+" + FreecamPolicy.CAMERA_MARGIN_BLOCKS + "b)" : "off")
									+ " §7| §6[Sign-Probe] §fenabled=§e" + config.antiCheatSignProbeEnabled
									+ " §fevery=§e" + config.antiCheatSignProbeSeconds + "s"), false);
					ctx.getSource().sendSuccess(() -> Component.literal(
							"§6[Monitor-only] §7"
									+ flag(config.antiCheatVehicleEnabled, "vehicle")
									+ config.antiCheatVehicleEnforce + " "
									+ flag(config.antiCheatFastPlaceEnabled, "fastplace")
									+ flag(config.antiCheatAimEnabled, "aim")
									+ flag(config.antiCheatSwapEnabled, "swap")
									+ "§7| §6[Kick] §7flood=" + flag(config.antiCheatFloodEnabled, "")
									+ " §7vl-persist=" + (config.antiCheatVlPersistEnabled ? "on" : "off")), false);
					return 1;
				}))
				.then(Commands.literal("freecam")
						.then(Commands.argument("state", StringArgumentType.word())
								.executes(ctx -> {
									String s = StringArgumentType.getString(ctx, "state").toLowerCase();
									if (!s.equals("on") && !s.equals("off")) {
										ctx.getSource().sendFailure(Component.literal("§cใช้ได้เฉพาะ on | off"));
										return 0;
									}
									config.antiCheatFreecamEnabled = s.equals("on");
									config.save();
									ctx.getSource().sendSuccess(() -> Component.literal(
											"§a[Anti-Freecam] เช็คพฤติกรรม "
													+ (config.antiCheatFreecamEnabled ? "เปิด" : "ปิด")), true);
									return 1;
								})))
				.then(Commands.literal("mode")
						.then(Commands.argument("mode", StringArgumentType.word())
								.executes(ctx -> {
									String m = StringArgumentType.getString(ctx, "mode").toLowerCase();
									if (!m.equals("enforce") && !m.equals("monitor") && !m.equals("off")) {
										ctx.getSource().sendFailure(Component.literal("§cใช้ได้เฉพาะ enforce | monitor | off"));
										return 0;
									}
									config.antiCheatMode = m;
									config.save();
									ctx.getSource().sendSuccess(() -> Component.literal("§a[Anti-Cheat] เปลี่ยนโหมดเป็น §e" + m), true);
									return 1;
								})))
				.then(Commands.literal("xray")
						.then(Commands.argument("mode", IntegerArgumentType.integer(0, 1))
								.executes(ctx -> {
									int m = IntegerArgumentType.getInteger(ctx, "mode");
									config.antiXrayMode = m;
									config.antiXrayEnabled = m > 0;
									config.save();
									ctx.getSource().sendSuccess(() -> Component.literal("§a[Anti-Xray] เปลี่ยนโหมดเป็น §e" + m), true);
									return 1;
								})))
				.then(Commands.literal("probe").executes(ctx -> {
					ServerPlayer p = ctx.getSource().getPlayerOrException();
					var engine = studio.timeandtime.claimmap.ClaimMap.antiXray();
					if (engine == null || !config.antiXrayEnabled) {
						ctx.getSource().sendFailure(Component.literal("§cAnti-Xray ปิดอยู่"));
						return 0;
					}
					var level = p.level();
					int cx = p.getBlockX() >> 4;
					int cz = p.getBlockZ() >> 4;
					int total = 0;
					int chunks = 0;
					StringBuilder per = new StringBuilder();
					for (int dx = -1; dx <= 1; dx++) {
						for (int dz = -1; dz <= 1; dz++) {
							var chunk = engine.loadedChunk(level, cx + dx, cz + dz);
							if (chunk == null) continue;
							chunks++;
							int here = 0;
							var sections = chunk.getSections();
							for (int i = 0; i < sections.length; i++) {
								here += engine.countFillable(level, chunk, sections[i], i);
							}
							total += here;
							per.append(" §7(").append(dx).append(',').append(dz).append(")§e").append(here);
						}
					}
					int finalTotal = total;
					int finalChunks = chunks;
					ctx.getSource().sendSuccess(() -> Component.literal(
							"§6[Anti-Xray] §fจะอุด §e" + finalTotal + " §fบล็อกจาก §e" + finalChunks
									+ " §fchunk:" + per
									+ " §7| fill=§e" + config.antiXrayFillTunnels
									+ " §7budget=§e" + config.antiXrayFillTunnelsBudget), false);
					return 1;
				}))
				.then(Commands.literal("review")
						.then(Commands.argument("player", EntityArgument.player())
								.executes(ctx -> review(ctx.getSource(), ac,
										EntityArgument.getPlayer(ctx, "player"), 10))
								.then(Commands.argument("limit", IntegerArgumentType.integer(1, 100))
										.executes(ctx -> review(ctx.getSource(), ac,
												EntityArgument.getPlayer(ctx, "player"),
												IntegerArgumentType.getInteger(ctx, "limit"))))))
				.then(Commands.literal("stats")
						.executes(ctx -> stats(ctx.getSource(), ac, 24))
						.then(Commands.argument("hours", IntegerArgumentType.integer(1, 720))
								.executes(ctx -> stats(ctx.getSource(), ac,
										IntegerArgumentType.getInteger(ctx, "hours")))))
				.then(Commands.literal("shadow")
						.then(Commands.argument("check", StringArgumentType.word())
								.then(Commands.argument("state", StringArgumentType.word())
										.executes(ctx -> {
											String check = StringArgumentType.getString(ctx, "check");
											String state = StringArgumentType.getString(ctx, "state").toLowerCase();
											if (!state.equals("on") && !state.equals("off")) {
												ctx.getSource().sendFailure(Component.literal("§cใช้ได้เฉพาะ on | off"));
												return 0;
											}
											boolean ok = config.setByKey("antiCheat" + check + "Enabled",
													state.equals("on") ? "true" : "false");
											if (!ok) {
												ctx.getSource().sendFailure(Component.literal(
														"§cไม่รู้จัก check นี้: §e" + check
																+ " §7(ลอง Vehicle, FastPlace, Aim, Swap, Flood)"));
												return 0;
											}
											config.save();
											ctx.getSource().sendSuccess(() -> Component.literal(
													"§a[Anti-Cheat] §e" + check + " §a= " + state), true);
											return 1;
										}))))
				.then(Commands.literal("vl")
						.then(Commands.argument("player", EntityArgument.player())
								.executes(ctx -> {
									ServerPlayer p = EntityArgument.getPlayer(ctx, "player");
									int vl = ac.vlOf(p.getUUID());
									int dark = ac.fullbrightSuspicions(p.getUUID());
									ctx.getSource().sendSuccess(() -> Component.literal(
											"§6[Anti-Cheat] §f" + p.getScoreboardName() + " §7VL = §e" + vl
													+ " §8| §7Fullbright suspect = §e" + dark
													+ "§8/§e" + FullbrightPolicy.SUSPICIONS_TO_ALERT
													+ " §7(monitor only, never kicks)"), false);
									return 1;
								})))
				.then(Commands.literal("clear")
						.then(Commands.argument("player", EntityArgument.player())
								.executes(ctx -> {
									ServerPlayer p = EntityArgument.getPlayer(ctx, "player");
									ac.clearVl(p.getUUID());
									ctx.getSource().sendSuccess(() -> Component.literal(
											"§a[Anti-Cheat] ล้าง VL ของ §f" + p.getScoreboardName() + " §aแล้ว"), true);
									return 1;
								}))));
	}

	private static String flag(boolean on, String name) {
		String label = name.isEmpty() ? "" : name + "=";
		return "§e" + label + (on ? "on " : "off ");
	}

	/**
	 * Recent violations for one player, newest first. The store already keeps
	 * thirty days with the check, the VL at the time and the detail, so this is
	 * the view that makes every monitor-only check actionable by a human.
	 */
	private static int review(CommandSourceStack src, AntiCheatManager ac, ServerPlayer target, int limit) {
		String uuid = target.getUUID().toString();
		List<ViolationStore.Record> all = ac.store().readRecent(2_000);
		List<ViolationStore.Record> mine = new ArrayList<>();
		for (ViolationStore.Record r : all) {
			if (!uuid.equals(r.uuid())) continue;
			mine.add(r);
			if (mine.size() >= limit) break;
		}
		if (mine.isEmpty()) {
			src.sendSuccess(() -> Component.literal(
					"§6[Anti-Cheat] §f" + target.getScoreboardName() + " §7ไม่มีประวัติ"), false);
			return 1;
		}
		src.sendSuccess(() -> Component.literal("§6[Anti-Cheat] §fประวัติของ §e"
				+ target.getScoreboardName() + " §7(" + mine.size() + " รายการล่าสุด)"), false);
		for (ViolationStore.Record r : mine) {
			String time = java.time.format.DateTimeFormatter.ofPattern("MM-dd HH:mm")
					.withZone(java.time.ZoneId.systemDefault())
					.format(java.time.Instant.ofEpochMilli(r.t()));
			src.sendSuccess(() -> Component.literal("§8" + time + " §e" + r.check()
					+ " §7vl=" + r.vl() + " §8" + r.action() + " §7" + r.detail()), false);
		}
		return 1;
	}

	/** Flag counts per check over the last N hours, so tuning has numbers. */
	private static int stats(CommandSourceStack src, AntiCheatManager ac, int hours) {
		long cutoff = System.currentTimeMillis() - hours * 3_600_000L;
		Map<String, Integer> counts = new LinkedHashMap<>();
		java.util.Set<String> players = new java.util.HashSet<>();
		for (ViolationStore.Record r : ac.store().readRecent(10_000)) {
			if (r.t() < cutoff) continue;
			counts.merge(r.check(), 1, Integer::sum);
			players.add(r.uuid());
		}
		if (counts.isEmpty()) {
			src.sendSuccess(() -> Component.literal(
					"§6[Anti-Cheat] §7ไม่มีรายการใน " + hours + " ชั่วโมงที่ผ่านมา"), false);
			return 1;
		}
		int playerCount = players.size();
		src.sendSuccess(() -> Component.literal("§6[Anti-Cheat] §fสถิติ " + hours
				+ " ชม. §7| ผู้เล่น §e" + playerCount + " §7| check ทั้งหมด §e" + counts.size()), false);
		counts.entrySet().stream()
				.sorted((a, b) -> Integer.compare(b.getValue(), a.getValue()))
				.limit(10)
				.forEach(e -> src.sendSuccess(() -> Component.literal(
						"§8• §e" + e.getKey() + " §7= §f" + e.getValue()), false));
		return 1;
	}
}
