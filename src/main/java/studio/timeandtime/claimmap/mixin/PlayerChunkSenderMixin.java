package studio.timeandtime.claimmap.mixin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.network.PlayerChunkSender;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import studio.timeandtime.claimmap.antixray.ChunkSendContext;

/**
 * Publishes the recipient player for the duration of a per-player chunk packet
 * build, so the anti-xray engine can hide blocks the player cannot see.
 */
@Mixin(PlayerChunkSender.class)
public abstract class PlayerChunkSenderMixin {
	@Inject(method = "sendChunk", at = @At("HEAD"))
	private static void timesmp$beginChunkSend(ServerGamePacketListenerImpl connection, ServerLevel level,
			LevelChunk chunk, CallbackInfo ci) {
		if (connection != null) ChunkSendContext.begin(connection.player);
	}

	@Inject(method = "sendChunk", at = @At("RETURN"))
	private static void timesmp$endChunkSend(ServerGamePacketListenerImpl connection, ServerLevel level,
			LevelChunk chunk, CallbackInfo ci) {
		ChunkSendContext.end();
	}
}
