package studio.timeandtime.claimmap.mixin;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import studio.timeandtime.claimmap.KickNotices;

/**
 * Reports the vanilla anti-fly kick to Discord.
 *
 * <p>With {@code allow-flight=false} vanilla kicks a player whose client
 * claims to float for ~80 ticks, disconnecting with the translatable reason
 * {@code multiplayer.disconnect.flying}. The mod runs none of that logic, so
 * we watch the disconnect reason and post a notice to the anti-cheat Discord
 * channel ({@code discordAnticheatChannelId}) when it matches.
 */
@Mixin(ServerCommonPacketListenerImpl.class)
public abstract class FlyingKickNoticeMixin {

	@Inject(method = "disconnect(Lnet/minecraft/network/chat/Component;)V", at = @At("HEAD"))
	private void timesmp$notifyFlyingKick(Component reason, CallbackInfo ci) {
		if (reason == null
				|| !(reason.getContents() instanceof TranslatableContents contents)) {
			return;
		}
		if (!KickNotices.isFlyingKick(contents.getKey())) return;
		if (!((Object) this instanceof ServerGamePacketListenerImpl game)) return;
		ServerPlayer player = game.player;
		if (player == null) return;
		KickNotices.notifyFlyingKick(player.getScoreboardName());
	}
}
