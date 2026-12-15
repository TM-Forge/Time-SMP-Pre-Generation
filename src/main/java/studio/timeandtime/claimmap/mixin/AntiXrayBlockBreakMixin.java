package studio.timeandtime.claimmap.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import studio.timeandtime.claimmap.ClaimMap;
import studio.timeandtime.claimmap.anticheat.AntiCheatManager;
import studio.timeandtime.claimmap.antixray.AntiXrayUpdater;

@Mixin(ServerPlayerGameMode.class)
public abstract class AntiXrayBlockBreakMixin {
	@Shadow protected ServerLevel level;
	@Shadow @Final protected ServerPlayer player;

	@Unique private BlockState timesmp$lastBrokenState;

	@Inject(method = "handleBlockBreakAction", at = @At("HEAD"), cancellable = true)
	private void timesmp$onBreakAction(BlockPos pos, ServerboundPlayerActionPacket.Action action,
			Direction dir, int maxBuildHeight, int seq, CallbackInfo ci) {
		// Nothing is revealed here. `START_DESTROY_BLOCK` arrives for every click
		// on a block — including the clicks that never break one — so revealing
		// on it handed the ore around any targeted block to the client before the
		// block was gone. The real reveal happens in `destroyBlock` below, once
		// the block has actually left the world.
		AntiCheatManager ac = ClaimMap.antiCheat();
		if (ac != null && ac.onBlockBreakAction(player, level, pos, action)) {
			player.connection.send(new ClientboundBlockUpdatePacket(pos, level.getBlockState(pos)));
			ci.cancel();
		}
	}

	@Inject(method = "handleBlockBreakAction", at = @At("RETURN"))
	private void timesmp$resyncOnBreakReturn(BlockPos pos, ServerboundPlayerActionPacket.Action action,
			Direction dir, int maxBuildHeight, int seq, CallbackInfo ci) {
		// Prevent Ghost Blocks on high-jitter/mobile connections when STOP/ABORT_DESTROY_BLOCK
		// mismatches or fails server-side while the client predicted the block broken.
		if (action == ServerboundPlayerActionPacket.Action.STOP_DESTROY_BLOCK
				|| action == ServerboundPlayerActionPacket.Action.ABORT_DESTROY_BLOCK) {
			BlockState current = level.getBlockState(pos);
			if (!current.isAir()) {
				player.connection.send(new ClientboundBlockUpdatePacket(pos, current));
			}
		}
	}

	@Inject(method = "destroyBlock", at = @At("HEAD"))
	private void timesmp$captureBrokenState(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
		this.timesmp$lastBrokenState = level.getBlockState(pos);
	}

	@Inject(method = "destroyBlock", at = @At("RETURN"))
	private void timesmp$afterDestroyBlock(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
		if (Boolean.TRUE.equals(cir.getReturnValue())) {
			var cfg = ClaimMap.activeConfig();
			// Only the player who mined the block learns its real neighbours.
			// Broadcasting (the old ServerChunkCache#blockChanged call) handed
			// the ore around every mined block to everybody nearby, which is a
			// free x-ray for anyone standing next to a miner.
			if (cfg != null && cfg.antiXrayEnabled) AntiXrayUpdater.revealTo(player, level, pos);
			AntiCheatManager ac = ClaimMap.antiCheat();
			if (ac != null && timesmp$lastBrokenState != null) {
				ac.onBlockBroken(player, level, pos, timesmp$lastBrokenState);
			}
		}
		this.timesmp$lastBrokenState = null;
	}
}
