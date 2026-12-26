package studio.timeandtime.pregen;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.server.players.NameAndId;

/**
 * Time SMP Pre-Generation - the standalone pregen mod.
 *
 * <p>Deliberately has no dependency on the timesmp mod: it registers the
 * {@code /pregen} command tree and the chunk-generation tick, and nothing
 * else. Both mods can therefore live in the same {@code mods/} folder
 * (ids {@code timesmp} and {@code timesmp-pregen} never collide).
 *
 * <p>The mod is {@code environment "*"} so the same jar runs on a dedicated
 * server and inside a client's integrated server (singleplayer): the command
 * tree and the tick only touch server-side classes, which exist in both.
 */
public class PregenMod implements ModInitializer {

	@Override
	public void onInitialize() {
		ServerTickEvents.END_SERVER_TICK.register(PregenManager.instance()::tick);

		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
				dispatcher.register(Commands.literal("pregen")
						.requires(PregenMod::canRun)
						.executes(ctx -> {
							PregenManager.instance().showStatus(null, ctx.getSource());
							return 1;
						})
						.then(Commands.literal("start")
								// /pregen start <radius> — the world the sender stands in.
								.then(Commands.argument("radius", IntegerArgumentType.integer(16, 50_000))
										.executes(PregenMod::startHere))
								// /pregen start <world> <radius>
								.then(Commands.argument("world", StringArgumentType.word())
										.then(Commands.argument("radius", IntegerArgumentType.integer(16, 50_000))
												.executes(PregenMod::startNamed)))
								// /pregen start nether|end|all <radius> — the shared
								// dimensions, whatever world the sender names or stands in.
								.then(Commands.literal("nether")
										.then(Commands.argument("radius", IntegerArgumentType.integer(16, 50_000))
												.executes(ctx -> startKind(ctx, "nether"))))
								.then(Commands.literal("end")
										.then(Commands.argument("radius", IntegerArgumentType.integer(16, 50_000))
												.executes(ctx -> startKind(ctx, "end"))))
								.then(Commands.literal("all")
										.then(Commands.argument("radius", IntegerArgumentType.integer(16, 50_000))
												.executes(PregenMod::startAll))))
						.then(Commands.literal("status")
								.executes(ctx -> {
									PregenManager.instance().showStatus(null, ctx.getSource());
									return 1;
								})
								.then(Commands.argument("world", StringArgumentType.word())
										.executes(ctx -> {
											PregenManager.instance().showStatus(
													StringArgumentType.getString(ctx, "world"), ctx.getSource());
											return 1;
										})))
						// pause|resume|cancel take the world only when there is more
						// than one job; alone they act on the one that is running.
						.then(Commands.literal("pause")
								.executes(ctx -> PregenManager.instance()
										.pauseTask(null, ctx.getSource()) ? 1 : 0)
								.then(Commands.argument("world", StringArgumentType.word())
										.executes(ctx -> PregenManager.instance().pauseTask(
												StringArgumentType.getString(ctx, "world"), ctx.getSource())
												? 1 : 0)))
						.then(Commands.literal("resume")
								.executes(ctx -> PregenManager.instance()
										.resumeTask(null, ctx.getSource()) ? 1 : 0)
								.then(Commands.argument("world", StringArgumentType.word())
										.executes(ctx -> PregenManager.instance().resumeTask(
												StringArgumentType.getString(ctx, "world"), ctx.getSource())
												? 1 : 0)))
						.then(Commands.literal("cancel")
								.executes(ctx -> PregenManager.instance()
										.cancelTask(null, ctx.getSource()) ? 1 : 0)
								.then(Commands.argument("world", StringArgumentType.word())
										.executes(ctx -> PregenManager.instance().cancelTask(
												StringArgumentType.getString(ctx, "world"), ctx.getSource())
												? 1 : 0)))));
	}

	/**
	 * Level 4 on a server; in singleplayer also the local player, so the
	 * commands work with cheats off (the integrated server's host has no ops
	 * entry of its own).
	 */
	private static boolean canRun(CommandSourceStack source) {
		if (source.permissions().hasPermission(Permissions.COMMANDS_ADMIN)) {
			return true;
		}
		ServerPlayer player = source.getPlayer();
		if (player == null) {
			return false;
		}
		MinecraftServer server = source.getServer();
		return server.isSingleplayer()
				&& server.isSingleplayerOwner(new NameAndId(player.getUUID(), player.getScoreboardName()));
	}

	/** {@code start <radius>} — the dimension the sender is standing in. */
	private static int startHere(CommandContext<CommandSourceStack> ctx) {
		return start(ctx, PregenManager.specForLevel(ctx.getSource().getLevel()));
	}

	/** {@code start <world> <radius>}. */
	private static int startNamed(CommandContext<CommandSourceStack> ctx) {
		return start(ctx, StringArgumentType.getString(ctx, "world"));
	}

	/** {@code start nether|end|all <radius>} for one shared dimension. */
	private static int startKind(CommandContext<CommandSourceStack> ctx, String kind) {
		return start(ctx, PregenManager.dimensionSpec(null, kind));
	}

	/** {@code start all <radius>} — overworld, Nether and End, each its own job. */
	private static int startAll(CommandContext<CommandSourceStack> ctx) {
		int radius = IntegerArgumentType.getInteger(ctx, "radius");
		CommandSourceStack source = ctx.getSource();
		ServerPlayer player = source.getPlayer();
		int cx = player != null ? player.getBlockX() : 0;
		int cz = player != null ? player.getBlockZ() : 0;
		int started = 0;
		for (String spec : new String[] {"overworld", "the_nether", "the_end"}) {
			if (PregenManager.instance().startTask(spec, cx, cz, radius, source)) {
				started++;
			}
		}
		return started > 0 ? 1 : 0;
	}

	/** One {@code start}: the sender's position is the centre of the square. */
	private static int start(CommandContext<CommandSourceStack> ctx, String spec) {
		int radius = IntegerArgumentType.getInteger(ctx, "radius");
		CommandSourceStack source = ctx.getSource();
		ServerPlayer player = source.getPlayer();
		int cx = player != null ? player.getBlockX() : 0;
		int cz = player != null ? player.getBlockZ() : 0;
		return PregenManager.instance().startTask(spec, cx, cz, radius, source) ? 1 : 0;
	}
}
