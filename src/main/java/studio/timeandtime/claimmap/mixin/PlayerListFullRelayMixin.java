package studio.timeandtime.claimmap.mixin;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.players.NameAndId;
import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import studio.timeandtime.claimmap.ClaimMap;

/**
 * Lets a player past vanilla's "server is full" refusal.
 *
 * <p>Vanilla decides in {@code canPlayerLogin}, before the configuration phase,
 * that the 26th player cannot join. The queue needs that connection to survive
 * so it can hold the player in a dialog and admit them when a slot frees up, so
 * the full-server answer is dropped here. Every other refusal (ban, whitelist,
 * IP ban) is left untouched, and with the queue switched off this mixin does
 * nothing at all.
 */
@Mixin(PlayerList.class)
public abstract class PlayerListFullRelayMixin {

	@Inject(method = "canPlayerLogin", at = @At("RETURN"), cancellable = true)
	private void timesmp$deferFullServerToQueue(java.net.SocketAddress address, NameAndId nameAndId,
			CallbackInfoReturnable<Component> cir) {
		Component reason = cir.getReturnValue();
		if (reason == null) return;
		if (!(reason.getContents() instanceof TranslatableContents translatable)) return;
		if (!"multiplayer.disconnect.server_full".equals(translatable.getKey())) return;
		ClaimMap mod = ClaimMap.instance();
		if (mod == null || mod.config() == null || !mod.config().loginQueueEnabled) return;
		// The queue decides; the player is admitted after a slot frees up.
		cir.setReturnValue(null);
	}
}
