package studio.timeandtime.claimmap.mixin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import studio.timeandtime.claimmap.ClaimMap;
import studio.timeandtime.claimmap.perf.SilverfishSoftCap;

/**
 * Throttles the silverfish that {@code Infested} spawns instead of letting a
 * farm grow without bound.
 *
 * <p>{@code InfestedMobEffect#onMobHurt} does nothing but spawn the swarm, so
 * cancelling it at the head skips the spawn batch and changes nothing else — the
 * hit that triggered it has already dealt its damage. The decision lives in
 * {@link SilverfishSoftCap} and depends on how many silverfish are already near
 * the farm and on the server's tick time.</p>
 *
 * <p>The effect class itself is package-private, so the mixin names it by
 * string rather than by a type reference.</p>
 */
@Mixin(targets = "net.minecraft.world.effect.InfestedMobEffect")
public abstract class InfestedSpawnCapMixin {

	@Inject(method = "onMobHurt", at = @At("HEAD"), cancellable = true)
	private void timesmp$capInfestedSpawn(ServerLevel level, LivingEntity entity, int amplifier,
			DamageSource source, float amount, CallbackInfo ci) {
		ClaimMap map = ClaimMap.instance();
		if (map == null || ClaimMap.activeConfig() == null) return;
		if (!ClaimMap.activeConfig().silverfishSoftCapEnabled) return;

		ServerPlayer owner = source != null && source.getEntity() instanceof ServerPlayer player
				? player : null;
		SilverfishSoftCap cap = ClaimMap.silverfishCap();
		if (cap != null && !cap.shouldSpawn(level, owner, entity.getX(), entity.getY(), entity.getZ())) {
			ci.cancel();
		}
	}
}
