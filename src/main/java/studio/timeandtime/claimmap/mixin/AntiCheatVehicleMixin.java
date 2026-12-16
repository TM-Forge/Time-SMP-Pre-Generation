package studio.timeandtime.claimmap.mixin;

import net.minecraft.network.protocol.game.ServerboundMoveVehiclePacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import studio.timeandtime.claimmap.ClaimMap;
import studio.timeandtime.claimmap.anticheat.AntiCheatManager;

/**
 * Watches the position a client claims for the vehicle it is riding.
 *
 * <p>While riding, the client is authoritative over the mount: the packet never
 * passes through {@code handleMovePlayer}, and the movement checks were skipped
 * entirely for passengers, so a boat could be sent anywhere at all. This is the
 * only hook that sees it.</p>
 */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class AntiCheatVehicleMixin {
	@Shadow public ServerPlayer player;

	@Inject(method = "handleMoveVehicle", at = @At("HEAD"), cancellable = true)
	private void timesmp$onMoveVehicle(ServerboundMoveVehiclePacket packet, CallbackInfo ci) {
		// Same reason as AntiCheatPacketMixin: the handler runs on the Netty IO
		// thread before PacketUtils reschedules it to the server thread. The
		// anti-cheat state is not thread-safe, so inspect it exactly once.
		if (player == null || !player.level().getServer().isSameThread()) return;
		AntiCheatManager ac = ClaimMap.antiCheat();
		if (ac == null) return;
		if (ac.onVehicleMove(player, packet.movingTo(), packet.onGround())) ci.cancel();
	}
}
