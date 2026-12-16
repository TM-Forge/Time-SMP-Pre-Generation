package studio.timeandtime.claimmap.mixin;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import studio.timeandtime.claimmap.ClaimMap;

/**
 * Counts successfully placed blocks, since vanilla has no such statistic.
 *
 * <p>{@link ServerPlayerGameMode#useItemOn} runs only server-side and both the
 * item-use result and the player are in hand, so a returned
 * {@link InteractionResult#consumesAction() consuming} result with a
 * {@link BlockItem} in the main hand means a block was really placed. The count
 * feeds the {@code /sb} placed page via {@link studio.timeandtime.claimmap.status.PlacedTracker}.
 */
@Mixin(ServerPlayerGameMode.class)
public abstract class BlockPlaceCountMixin {

	@Inject(method = "useItemOn", at = @At("RETURN"))
	private void timesmp$countPlacement(ServerPlayer player, Level level, ItemStack stack, InteractionHand hand,
			BlockHitResult hit, CallbackInfoReturnable<InteractionResult> cir) {
		if (player == null || hand != InteractionHand.MAIN_HAND) return;
		if (stack == null || stack.isEmpty() || !(stack.getItem() instanceof BlockItem)) return;
		InteractionResult result = cir.getReturnValue();
		if (result == null || !result.consumesAction()) return;
		var tracker = ClaimMap.placed();
		if (tracker != null) tracker.record(player);
		// Only a placed block counts towards the rate/scaffold hints: a held
		// button sends a use packet every tick, most of which place nothing.
		var ac = ClaimMap.antiCheat();
		if (ac != null) ac.onBlockPlaced(player, hit.getBlockPos());
	}
}
