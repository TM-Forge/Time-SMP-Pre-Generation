package studio.timeandtime.claimmap.mixin;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Draws the vanilla join/leave lines in gray to match the Time SMP resource
 * pack's {@code §7}.
 *
 * <p>The pack's lang override alone cannot do it: vanilla builds the
 * translatable component and styles it {@link ChatFormatting#YELLOW}, which
 * wins over a {@code §7} inside the translation template (the template is
 * split into separate siblings, so a leading colour code only styles the empty
 * prefix). Recolouring the root style here makes the whole line gray for every
 * client, pack or not.
 *
 * <p>{@code multiplayer.player.joined.renamed} is not handled on purpose. This
 * server runs {@code online-mode=false}, so the server never receives the
 * Mojang profile that carries a player's previous name; vanilla cannot fire
 * that key here and overriding it would only advertise a feature that never
 * happens.
 */
@Mixin(PlayerList.class)
public abstract class JoinLeaveColorMixin {

	@ModifyVariable(
			method = "broadcastSystemMessage(Lnet/minecraft/network/chat/Component;Z)V",
			at = @At("HEAD"),
			argsOnly = true,
			index = 1)
	private Component timesmp$grayJoinLeave(Component message) {
		if (!(message.getContents() instanceof TranslatableContents contents)) return message;
		String key = contents.getKey();
		if (!"multiplayer.player.joined".equals(key)
				&& !"multiplayer.player.left".equals(key)) {
			return message;
		}
		MutableComponent gray = message.copy();
		gray.setStyle(gray.getStyle().withColor(ChatFormatting.GRAY));
		return gray;
	}
}