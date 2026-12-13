package studio.timeandtime.claimmap;

/**
 * Discord notices for vanilla kicks that the mod does not perform itself.
 *
 * <p>With {@code allow-flight=false} the vanilla server kicks anyone whose
 * client claims to be airborne for too long ({@code multiplayer.disconnect.flying},
 * "Flying is not enabled on this server"). That check is pure vanilla, so the
 * mod has no other hook into it; the {@code FlyingKickNoticeMixin} calls in
 * here when it fires.
 */
public final class KickNotices {
	/** Translation key of the vanilla "Flying is not enabled" disconnect. */
	public static final String FLYING_TRANSLATION_KEY = "multiplayer.disconnect.flying";

	private KickNotices() {
	}

	/** True when a disconnect reason is the vanilla "flying is not enabled" kick. */
	public static boolean isFlyingKick(String translationKey) {
		return FLYING_TRANSLATION_KEY.equals(translationKey);
	}

	/** The Discord line posted when someone is kicked for floating too long. */
	public static String flyingKickMessage(String playerName) {
		return "🚫 **[Vanilla Kick]** `" + playerName + "` ถูกเตะ: Flying is not enabled on this server"
				+ " (allow-flight=false — ลอยนานเกินไป)";
	}

	/**
	 * Posts a floating-kick notice to the anti-cheat Discord channel
	 * ({@code discordAnticheatChannelId}). No-op when Discord is off or offline.
	 */
	public static void notifyFlyingKick(String playerName) {
		ClaimMap instance = ClaimMap.instance();
		DiscordBridge bridge = instance == null ? null : instance.discordBridge();
		if (bridge != null) {
			bridge.sendAnticheat(flyingKickMessage(playerName));
		}
	}
}
