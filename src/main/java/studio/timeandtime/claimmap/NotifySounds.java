package studio.timeandtime.claimmap;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

/**
 * Central place for the mod's short vanilla notification sounds.
 *
 * <p>Only vanilla {@link SoundEvents} are used (no resource-pack assets), and
 * everything is gated behind {@link ClaimMapConfig#notifySoundsEnabled} so the
 * owner can turn all of them off with one config key. Sounds are played as
 * {@link SoundSource#PLAYERS} so they mix with the normal game mix.
 */
public final class NotifySounds {

	private NotifySounds() {
	}

	/** True when notification sounds are enabled in the active config. */
	private static boolean enabled() {
		ClaimMapConfig cfg = ClaimMap.activeConfig();
		return cfg == null || cfg.notifySoundsEnabled;
	}

	private static void play(ServerPlayer player, SoundEvent sound, float volume, float pitch) {
		if (player == null || sound == null) return;
		if (!enabled()) return;
		player.playSound(sound, volume, pitch);
	}

	/**
	 * A single countdown tick for teleport warmups: a note-block pling whose
	 * pitch rises as the remaining seconds shrink, so the last second is the
	 * highest and most urgent.
	 */
	public static void teleportCountdown(ServerPlayer player, int secondsLeft) {
		ClaimMapConfig cfg = ClaimMap.activeConfig();
		if (cfg != null && !cfg.teleportCountdownSound) return;
		int total = Math.max(1, TeleportManager.WARMUP_SECONDS);
		int clamped = Math.max(1, Math.min(secondsLeft, total));
		// total -> 0.8 (low), 1 second -> 1.7 (high)
		float pitch = 0.8f + (total - clamped) * (0.9f / Math.max(1, total - 1));
		play(player, SoundEvents.NOTE_BLOCK_PLING.value(), 0.7f, pitch);
	}

	/** Teleport finished successfully. */
	public static void teleportSuccess(ServerPlayer player) {
		play(player, SoundEvents.EXPERIENCE_ORB_PICKUP, 0.6f, 1.4f);
	}

	/** Teleport (or another action) was cancelled / denied. */
	public static void cancelled(ServerPlayer player) {
		play(player, SoundEvents.VILLAGER_NO, 0.6f, 1.0f);
	}

	/** Generic soft attention alert (bell note). */
	public static void alert(ServerPlayer player) {
		alert(player, 1.0f);
	}

	/** Generic attention alert with a custom pitch. */
	public static void alert(ServerPlayer player, float pitch) {
		play(player, SoundEvents.NOTE_BLOCK_BELL.value(), 0.7f, pitch);
	}

	/** A quiet UI click for confirmations. */
	public static void click(ServerPlayer player) {
		play(player, SoundEvents.UI_BUTTON_CLICK.value(), 0.5f, 1.0f);
	}

	/** Convenience for the shared {@link SoundSource} used by notifications. */
	public static SoundSource source() {
		return SoundSource.PLAYERS;
	}
}
