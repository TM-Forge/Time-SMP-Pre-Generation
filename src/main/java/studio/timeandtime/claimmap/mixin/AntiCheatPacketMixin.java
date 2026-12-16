package studio.timeandtime.claimmap.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.protocol.game.ServerboundSignUpdatePacket;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import studio.timeandtime.claimmap.ClaimMap;
import studio.timeandtime.claimmap.anticheat.AntiCheatManager;

@Mixin(ServerGamePacketListenerImpl.class)
public abstract class AntiCheatPacketMixin {
	@Shadow public ServerPlayer player;

	@Inject(method = "handleMovePlayer", at = @At("HEAD"), cancellable = true)
	private void timesmp$onMovePlayer(ServerboundMovePlayerPacket packet, CallbackInfo ci) {
		// handleMovePlayer runs first on Netty IO thread before PacketUtils.ensureRunningOnSameThread
		// reschedules it to the Server thread — only inspect once on the Server thread!
		if (player == null || !player.level().getServer().isSameThread()) return;
		AntiCheatManager ac = ClaimMap.antiCheat();
		if (ac == null) return;
		if (ac.onMovePacket(player,
				packet.getX(player.getX()), packet.getY(player.getY()), packet.getZ(player.getZ()),
				packet.getYRot(player.getYRot()), packet.getXRot(player.getXRot()),
				packet.isOnGround(), packet.hasPosition(), packet.hasRotation())) {
			ci.cancel();
		}
	}

	@Inject(method = "handleInteract", at = @At("HEAD"), cancellable = true)
	private void timesmp$onInteract(ServerboundInteractPacket packet, CallbackInfo ci) {
		if (player == null || !player.level().getServer().isSameThread()) return;
		AntiCheatManager ac = ClaimMap.antiCheat();
		if (ac == null) return;
		// Interact packets had no ceiling at all: a client could keep the server
		// thread busy with attacks it never had to earn.
		ac.countNonMovePacket(player);
		Entity target = player.level().getEntityOrPart(packet.entityId());
		if (target != null && ac.onAttackEntity(player, target)) {
			ci.cancel();
		}
	}

	@Inject(method = "handleSignUpdate", at = @At("HEAD"), cancellable = true)
	private void timesmp$onSignUpdate(ServerboundSignUpdatePacket packet, CallbackInfo ci) {
		// Runs on the network thread: only thread-safe bookkeeping happens in
		// onSignReply, and vanilla handling is skipped only when the reply is
		// ours (the fake sign never existed server-side).
		AntiCheatManager ac = ClaimMap.antiCheat();
		if (ac == null) return;
		if (ac.onSignReply(player, packet.pos(), packet.lines())) {
			ci.cancel();
		}
	}

	@Inject(method = "handleUseItemOn", at = @At("HEAD"), cancellable = true)
	private void timesmp$onUseItemOn(ServerboundUseItemOnPacket packet, CallbackInfo ci) {
		if (player == null || !player.level().getServer().isSameThread()) return;
		AntiCheatManager ac = ClaimMap.antiCheat();
		if (ac == null) return;
		ac.countNonMovePacket(player);
		if (ac.onBlockUseAction(player, packet.hitResult().getBlockPos())) {
			ci.cancel();
		}
	}
}
