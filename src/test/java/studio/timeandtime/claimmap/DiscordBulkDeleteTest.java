package studio.timeandtime.claimmap;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The chat wipe that ran on every restart posted a one-id bulk delete, which
 * Discord rejects with HTTP 400 BASE_TYPE_BAD_LENGTH ("Must be between 2 and
 * 100 in length"). The error filled the log on every shutdown and left the last
 * message in the channel.
 */
class DiscordBulkDeleteTest {

	@Test
	void anEmptyBatchIsNeverBulkDeleted() {
		assertFalse(DiscordBridge.canBulkDelete(0));
	}

	@Test
	void aSingleMessageIsDeletedOneByOne() {
		assertFalse(DiscordBridge.canBulkDelete(1), "Discord requires 2..100 ids");
	}

	@Test
	void twoOrMoreUseTheBulkEndpoint() {
		assertTrue(DiscordBridge.canBulkDelete(2));
		assertTrue(DiscordBridge.canBulkDelete(100));
	}
}
