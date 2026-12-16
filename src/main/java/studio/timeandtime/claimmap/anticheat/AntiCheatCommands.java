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
}
