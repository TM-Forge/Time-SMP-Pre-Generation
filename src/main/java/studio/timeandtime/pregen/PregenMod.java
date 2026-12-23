package studio.timeandtime.pregen;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.server.level.ServerPlayer;

/**
 * Time SMP Pre-Generation - the standalone pregen mod.
 *
 * <p>Deliberately has no dependency on the timesmp mod: it registers the
 * {@code /pregen} command tree and the chunk-generation tick, and nothing
 * else. Both mods can therefore live in the same {@code mods/} folder
 * (ids {@code timesmp} and {@code timesmp-pregen} never collide).
 */
public class PregenMod implements ModInitializer {

	@Override
	public void onInitialize() {
		ServerTickEvents.END_SERVER_TICK.register(PregenManager.instance()::tick);

		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
				dispatcher.register(Commands.literal("pregen")
						.requires(src -> src.permissions().hasPermission(Permissions.COMMANDS_ADMIN))
						.executes(ctx -> {
							PregenManager.instance().showStatus(null, ctx.getSource());
							return 1;
						})
						.then(Commands.literal("start")
								.then(Commands.argument("world", StringArgumentType.word())
										.then(Commands.argument("radius", IntegerArgumentType.integer(16, 50_000))
												.executes(ctx -> startPregen(ctx, "overworld")))
										.then(Commands.literal("nether")
												.then(Commands.argument("radius", IntegerArgumentType.integer(16, 50_000))
														.executes(ctx -> startPregen(ctx, "nether"))))
										.then(Commands.literal("end")
												.then(Commands.argument("radius", IntegerArgumentType.integer(16, 50_000))
														.executes(ctx -> startPregen(ctx, "end"))))
										.then(Commands.literal("all")
												.then(Commands.argument("radius", IntegerArgumentType.integer(16, 50_000))
														.executes(ctx -> {
															startPregen(ctx, "overworld");
															startPregen(ctx, "nether");
															startPregen(ctx, "end");
															return 1;
														})))))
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
						.then(Commands.literal("pause")
								.then(Commands.argument("world", StringArgumentType.word())
										.executes(ctx -> PregenManager.instance().pauseTask(
												StringArgumentType.getString(ctx, "world"), ctx.getSource()) ? 1 : 0)))
						.then(Commands.literal("resume")
								.then(Commands.argument("world", StringArgumentType.word())
										.executes(ctx -> PregenManager.instance().resumeTask(
												StringArgumentType.getString(ctx, "world"), ctx.getSource()) ? 1 : 0)))
						.then(Commands.literal("cancel")
								.then(Commands.argument("world", StringArgumentType.word())
										.executes(ctx -> PregenManager.instance().cancelTask(
												StringArgumentType.getString(ctx, "world"), ctx.getSource()) ? 1 : 0)))));
	}

	/** {@code start <world> <radius>} (plus nether/end/all) - ported from timesmp's ClaimCommands. */
	private static int startPregen(CommandContext<CommandSourceStack> ctx, String kind) {
		String base = StringArgumentType.getString(ctx, "world");
		int radius = IntegerArgumentType.getInteger(ctx, "radius");
		ServerPlayer player = ctx.getSource().getPlayer();
		int cx = player != null ? player.getBlockX() : 0;
		int cz = player != null ? player.getBlockZ() : 0;
		String spec = PregenManager.dimensionSpec(base, kind);
		return PregenManager.instance().startTask(spec, cx, cz, radius, ctx.getSource()) ? 1 : 0;
	}
}
