package studio.timeandtime.claimmap;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The mod does not implement the vanilla "Flying is not enabled" kick; it only
 * recognises that disconnect reason so it can post a Discord notice when
 * {@code allow-flight=false}.
 */
class KickNoticesTest {

	@Test
	void recognisesOnlyTheFlyingReason() {
		assertTrue(KickNotices.isFlyingKick("multiplayer.disconnect.flying"));
		assertFalse(KickNotices.isFlyingKick("multiplayer.disconnect.idling"));
		assertFalse(KickNotices.isFlyingKick("multiplayer.disconnect.generic"));
		assertFalse(KickNotices.isFlyingKick(null));
		assertFalse(KickNotices.isFlyingKick(""));
	}

	@Test
	void messageNamesThePlayerAndReason() {
		String message = KickNotices.flyingKickMessage("ray_");
		assertTrue(message.contains("ray_"), message);
		assertTrue(message.contains("Flying is not enabled"), message);
		assertTrue(message.contains("allow-flight=false"), message);
	}

	@Test
	void messageHasNoLegacyFormatting() {
		assertFalse(KickNotices.flyingKickMessage("ray_").indexOf('\u00a7') >= 0);
		assertEquals(-1, KickNotices.flyingKickMessage("ray_").indexOf('\u00a7'));
	}
}
