package studio.timeandtime.claimmap.mixin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.decoration.ItemFrame;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import studio.timeandtime.claimmap.world.WorldManager;

/**
 * A lobby item frame is fixed decoration: nothing may break it or knock its item
 * loose. {@code Protection} already refuses the player's own click and hit, but an
 * arrow, a splash potion or an explosion reaches {@link ItemFrame#hurtServer}
 * directly, which would drop the framed item on the floor for anyone to take.
 *
 * <p>Cancelling the hurt keeps the frame and its item exactly as the map placed
 * them, so the arrow that hit it simply stops there.
 */
@Mixin(ItemFrame.class)
public abstract class LobbyItemFrameMixin {

	@Inject(method = "hurtServer", at = @At("HEAD"), cancellable = true)
	private void timesmp$keepLobbyFrames(ServerLevel level, DamageSource source, float amount,
			CallbackInfoReturnable<Boolean> cir) {
		if (WorldManager.isLobby(level)) {
			cir.setReturnValue(false);
		}
	}
}
