package studio.timeandtime.claimmap;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Discord notices for vanilla kicks that the mod does not perform itself.
 *
 * <p>With {@code allow-flight=false} the vanilla server kicks anyone whose
 * client claims to be airborne for too long ({@code multiplayer.disconnect.flying},
 * "Flying is not enabled on this server"). That check is pure vanilla, so the
 * mod has no other hook into it; the {@code FlyingKickNoticeMixin} calls in
 * here when it fires.
 *
 * <p>The same player can be kicked several times in a row (a laggy link or a
 * vehicle often produces a false "flying" kick, and a reconnecting client is
 * kicked again immediately). Posting every one of those would flood the
 * anti-cheat channel, so notices are throttled per player and globally.
 */
public final class KickNotices {
	/** Translation key of the vanilla "Flying is not enabled" disconnect. */
	public static final String FLYING_TRANSLATION_KEY = "multiplayer.disconnect.flying";

	/** At most one flying-kick notice per player in this window. */
	private static final long PLAYER_COOLDOWN_MS = 30L * 60_000L;
	/** Never post two flying-kick notices closer together than this. */
	private static final long GLOBAL_MIN_INTERVAL_MS = 10_000L;
	/** Drop per-player entries once they are older than the cooldown. */
	private static final int CLEANUP_THRESHOLD = 512;

	private static final Map<String, Long> LAST_BY_PLAYER = new ConcurrentHashMap<>();
	private static final AtomicLong LAST_ANY_MS = new AtomicLong(0L);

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
	 * ({@code discordAnticheatChannelId}). No-op when Discord is off, offline,
	 * or when this player/source fired a notice too recently.
	 */
	public static void notifyFlyingKick(String playerName) {
		long now = System.currentTimeMillis();
		String key = playerName == null || playerName.isBlank() ? "?" : playerName;

		// Same player repeatedly kicked (often a false positive on a laggy link
		// or while riding a vehicle): report them at most once per window.
		Long lastForPlayer = LAST_BY_PLAYER.get(key);
		if (lastForPlayer != null && now - lastForPlayer < PLAYER_COOLDOWN_MS) {
			return;
		}
		// A burst of different players must not flood the channel either.
		long lastAny = LAST_ANY_MS.get();
		if (now - lastAny < GLOBAL_MIN_INTERVAL_MS) {
			return;
		}

		LAST_ANY_MS.set(now);
		LAST_BY_PLAYER.put(key, now);
		if (LAST_BY_PLAYER.size() > CLEANUP_THRESHOLD) {
			LAST_BY_PLAYER.entrySet().removeIf(e -> now - e.getValue() > PLAYER_COOLDOWN_MS);
		}

		ClaimMap instance = ClaimMap.instance();
		DiscordBridge bridge = instance == null ? null : instance.discordBridge();
		if (bridge != null) {
			bridge.sendAnticheat(flyingKickMessage(playerName));
		}
	}
}
