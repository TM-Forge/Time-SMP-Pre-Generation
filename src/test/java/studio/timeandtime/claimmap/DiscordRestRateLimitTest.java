package studio.timeandtime.claimmap;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Rate-limit handling for the Discord REST client. A 429 must be retried after
 * the delay Discord asks for, otherwise the offline chat wipe fell back to
 * per-message deletes and left the channel half-empty.
 */
class DiscordRestRateLimitTest {

	@Test
	void nonRateLimitResponsesAreNotRetried() {
		assertEquals(-1L, DiscordRest.retryAfterMillis(200, null, ""));
		assertEquals(-1L, DiscordRest.retryAfterMillis(404, "1", "{\"retry_after\":2}"));
		assertEquals(-1L, DiscordRest.retryAfterMillis(500, null, null));
	}

	@Test
	void readsRetryAfterFromTheBody() {
		long ms = DiscordRest.retryAfterMillis(429, null,
				"{\"message\":\"You are being rate limited.\",\"retry_after\":2.0,\"global\":false}");
		assertTrue(ms >= 2_000 && ms <= 2_200, "got " + ms);
	}

	@Test
	void fallsBackToTheHeader() {
		long ms = DiscordRest.retryAfterMillis(429, "3", "");
		assertTrue(ms >= 3_000 && ms <= 3_200, "got " + ms);
	}

	@Test
	void defaultsToOneSecondWhenNoDelayIsGiven() {
		long ms = DiscordRest.retryAfterMillis(429, null, "");
		assertTrue(ms >= 1_000 && ms <= 1_200, "got " + ms);
	}

	@Test
	void capsVeryLongWaits() {
		long ms = DiscordRest.retryAfterMillis(429, null, "{\"retry_after\":120}");
		assertTrue(ms >= 6_000 && ms <= 6_100, "got " + ms);
	}

	@Test
	void neverWaitsBelowTheMinimum() {
		long ms = DiscordRest.retryAfterMillis(429, null, "{\"retry_after\":0}");
		assertTrue(ms >= 100 && ms <= 200, "got " + ms);
	}
}