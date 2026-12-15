package studio.timeandtime.claimmap.mixin;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.PlayerChunkSender;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import studio.timeandtime.claimmap.antixray.AntiXrayUpdater;

/**
 * Remembers which player a chunk packet is being built for.
 *
 * <p>{@code PlayerChunkSender#sendChunk} is the only place a
 * {@code ClientboundLevelChunkWithLightPacket} is created, and it knows the
 * listener — therefore the player. The serializer needs that player to ask
 * "did <em>this</em> player already mine this block", because a reveal belongs
 * to one player only.
 *
 * <p>The value lives in a {@link ThreadLocal} so it can never leak between two
 * players whose packets are serialized on different threads, and it is cleared
 * on the way out even when the constructor throws.
 */
@Mixin(PlayerChunkSender.class)
public abstract class AntiXrayChunkTargetMixin {

	@Inject(method = "sendChunk", at = @At("HEAD"))
	private static void timesmp$rememberChunkTarget(ServerGamePacketListenerImpl listener,
			net.minecraft.server.level.ServerLevel level,
			net.minecraft.world.level.chunk.LevelChunk chunk, CallbackInfo ci) {
		ServerPlayer player = listener == null ? null : listener.player;
		AntiXrayUpdater.setCurrentPlayer(player == null ? null : player.getUUID());
	}

	@Inject(method = "sendChunk", at = @At("RETURN"))
	private static void timesmp$clearChunkTarget(ServerGamePacketListenerImpl listener,
			net.minecraft.server.level.ServerLevel level,
			net.minecraft.world.level.chunk.LevelChunk chunk, CallbackInfo ci) {
		AntiXrayUpdater.clearCurrentPlayer();
	}
}
