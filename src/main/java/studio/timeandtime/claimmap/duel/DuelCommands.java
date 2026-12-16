package studio.timeandtime.claimmap.duel;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/**
 * Player commands for the duel arena:
 * <ul>
 *   <li>{@code /duel}            - open the duel GUI</li>
 *   <li>{@code /duel open}       - open a challenge to everyone</li>
 *   <li>{@code /duel a <player>} - accept someone's challenge (short form; {@code accept} also works)</li>
 *   <li>{@code /duel cancel}     - cancel your own open challenge</li>
 *   <li>{@code /pl}              - (winner only) return to your pre-duel spot</li>
 * </ul>
 */
public final class DuelCommands {
	private final DuelManager duels;

	public DuelCommands(DuelManager duels) {
		this.duels = duels;
	}

	public void register() {
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
			dispatcher.register(Commands.literal("duel")
					.executes(ctx -> {
						ServerPlayer player = ctx.getSource().getPlayer();
						if (player == null) {
							ctx.getSource().sendFailure(Component.literal("คำสั่งนี้ใช้ได้เฉพาะผู้เล่นในเกม"));
							return 0;
						}
						DuelGui.open(player, duels);
						return 1;
					})
					.then(Commands.literal("open").executes(ctx -> {
						ServerPlayer player = ctx.getSource().getPlayer();
						if (player == null) return 0;
						duels.openChallenge(player);
						return 1;
					}))
					.then(Commands.literal("cancel").executes(ctx -> {
						ServerPlayer player = ctx.getSource().getPlayer();
						if (player == null) return 0;
						return duels.cancelChallenge(player) ? 1 : 0;
					}))
					.then(acceptCommand("accept"))
					.then(acceptCommand("a")));

			dispatcher.register(Commands.literal("pl").executes(ctx -> {
				ServerPlayer player = ctx.getSource().getPlayer();
				if (player == null) {
					ctx.getSource().sendFailure(Component.literal("คำสั่งนี้ใช้ได้เฉพาะผู้เล่นในเกม"));
					return 0;
				}
				duels.returnNow(player);
				return 1;
			}));
		});
	}

	/** {@code /duel <name> <player>}: accept the given player's open challenge. */
	private LiteralArgumentBuilder<CommandSourceStack> acceptCommand(String literal) {
		return Commands.literal(literal)
				.then(Commands.argument("player", StringArgumentType.word())
						.executes(ctx -> {
							ServerPlayer player = ctx.getSource().getPlayer();
							if (player == null) return 0;
							String name = StringArgumentType.getString(ctx, "player");
							return duels.accept(player, name) ? 1 : 0;
						}));
	}
}
