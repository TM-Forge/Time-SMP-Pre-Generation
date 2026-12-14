package studio.timeandtime.claimmap.antixray;

import net.minecraft.server.level.ServerPlayer;

/**
 * Carries the recipient player across the per-player chunk-packet build.
 *
 * <p>Minecraft builds one {@code ClientboundLevelChunkWithLightPacket} per
 * player inside {@code PlayerChunkSender.sendChunk}, which is the only point
 * where the player the chunk is meant for is known. A thread-local bridges that
 * call to the anti-xray hook that rewrites the chunk's block data.
 */
public final class ChunkSendContext {
	private static final ThreadLocal<ServerPlayer> VIEWER = new ThreadLocal<>();

	private ChunkSendContext() {
	}

	public static void begin(ServerPlayer player) {
		VIEWER.set(player);
	}

	public static void end() {
		VIEWER.remove();
	}

	public static ServerPlayer viewer() {
		return VIEWER.get();
	}
}
