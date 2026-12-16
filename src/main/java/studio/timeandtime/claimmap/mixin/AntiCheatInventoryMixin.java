package studio.timeandtime.claimmap.mixin;

import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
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
 * Inventory and hotbar packets: the two that were never inspected.
 *
 * <p>Two jobs here. First, they are counted towards the connection-level packet
 * ceiling, which otherwise only saw movement packets — a client could flood
 * clicks without ever tripping it. Second, they feed the auto-totem and
 * auto-armor hints, which need to know when something arrived in a slot.</p>
 *
 * <p>Neither handler cancels: a swap is a legitimate player action even when
 * the timing looks automated, so an operator decides.</p>
 */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class AntiCheatInventoryMixin {
	@Shadow public ServerPlayer player;

	@Inject(method = "handleContainerClick", at = @At("HEAD"), cancellable = true)
	private void timesmp$onContainerClick(ServerboundContainerClickPacket packet, CallbackInfo ci) {
		if (player == null || !player.level().getServer().isSameThread()) return;
		AntiCheatManager ac = ClaimMap.antiCheat();
		if (ac == null) return;
		ac.countNonMovePacket(player);
		if (ac.onContainerClick(player, packet)) ci.cancel();
	}

	@Inject(method = "handleSetCarriedItem", at = @At("HEAD"), cancellable = true)
	private void timesmp$onSetCarriedItem(ServerboundSetCarriedItemPacket packet, CallbackInfo ci) {
		if (player == null || !player.level().getServer().isSameThread()) return;
		AntiCheatManager ac = ClaimMap.antiCheat();
		if (ac == null) return;
		if (ac.onSlotChange(player, packet.getSlot())) ci.cancel();
	}
}
