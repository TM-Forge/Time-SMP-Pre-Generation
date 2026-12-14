package studio.timeandtime.claimmap;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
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
		// NOTE: do NOT use player.playSound(...). Connecting to a Player, the
		// vanilla override routes through Level.playSound(this, ...), which passes
		// the player as the "except" entity of the broadcast — so the player never
		// hears their own notification. Send the packet to this one connection
		// instead, so the sound is always audible to its target.
		if (player.connection == null) return;
		player.connection.send(new ClientboundSoundPacket(
				BuiltInRegistries.SOUND_EVENT.wrapAsHolder(sound),
				SoundSource.PLAYERS,
				player.getX(), player.getY(), player.getZ(),
				volume, pitch, player.getRandom().nextLong()));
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

	/**
	 * One tick of the combat-tag countdown. A short note-block "hat" click whose
	 * pitch climbs as the tag nears expiry; only the final ten seconds chirp so a
	 * long tag is not a constant drone.
	 */
	public static void combatCountdown(ServerPlayer player, long secondsLeft) {
		if (secondsLeft < 0 || secondsLeft > 10) return;
		ClaimMapConfig cfg = ClaimMap.activeConfig();
		if (cfg != null && !cfg.combatCountdownSound) return;
		float pitch = 0.7f + (float) (10 - Math.max(0, (int) secondsLeft)) * 0.08f;
		play(player, SoundEvents.NOTE_BLOCK_HAT.value(), 0.6f, pitch);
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

	/**
	 * Money received (a /pay transfer, sale proceeds, an order payout): the bright
	 * experience-orb chime, the classic "coins arrived" cue.
	 */
	public static void moneyIn(ServerPlayer player) {
		play(player, SoundEvents.EXPERIENCE_ORB_PICKUP, 0.7f, 1.2f);
	}

	/** Someone bought the player's goods (market / auction / warehouse sale). */
	public static void sale(ServerPlayer player) {
		play(player, SoundEvents.NOTE_BLOCK_BELL.value(), 0.7f, 1.2f);
	}

	/** An order was posted or a delivery landed (order board activity). */
	public static void orderUpdate(ServerPlayer player) {
		play(player, SoundEvents.NOTE_BLOCK_PLING.value(), 0.7f, 1.4f);
	}

	/** A purchase completed successfully (buyer side of a shop/market trade). */
	public static void purchase(ServerPlayer player) {
		play(player, SoundEvents.EXPERIENCE_ORB_PICKUP, 0.6f, 1.5f);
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
