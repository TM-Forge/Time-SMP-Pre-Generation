package studio.timeandtime.claimmap.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.FarmlandBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import studio.timeandtime.claimmap.ClaimMap;
import studio.timeandtime.claimmap.FarmProtectionPolicy;
import studio.timeandtime.claimmap.RegionManager;

/**
 * Stops farmland inside a claim from being trampled by anything the claim's
 * owner did not allow.
 *
 * <p>Vanilla flattens farmland (and so breaks the crops standing on it)
 * whenever <em>any</em> entity lands on it: a falling block, a mob, a pet, an
 * armour stand or another player. That let anyone destroy a field in a claim
 * simply by walking over it, and made it look as if blocks vanished when an
 * NPC wandered past. Inside a claim only a player with access may do it.</p>
 */
@Mixin(FarmlandBlock.class)
public abstract class FarmlandTrampleMixin {

	@Inject(method = "turnToBaseBlock", at = @At("HEAD"), cancellable = true)
	private static void timesmp$protectClaimFarmland(Entity entity, BlockState state, Level level, BlockPos pos,
			CallbackInfo ci) {
		if (!(level instanceof net.minecraft.server.level.ServerLevel)) return;
		if (!RegionManager.isClaimableWorld(level)) return;
		ClaimMap map = ClaimMap.instance();
		if (map == null) return;
		RegionManager regions = map.regions();
		if (regions == null) return;
		RegionManager.CellData cell = regions.get(regions.cellIdAt(level, pos.getX(), pos.getZ()));
		boolean isPlayer = entity instanceof Player;
		String uuid = isPlayer ? entity.getUUID().toString() : null;
		boolean hasAccess = cell != null && uuid != null && cell.hasAccess(uuid);
		if (!FarmProtectionPolicy.mayTrample(true, cell != null, isPlayer, hasAccess)) {
			ci.cancel();
		}
	}
}
