package studio.timeandtime.claimmap.status;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Formatting of dashboard announcements: the optional leading label must read
 * cleanly both in game and in Discord, and whitespace/blank input must never
 * leave stray brackets or spaces.
 */
class AnnounceMessageTest {

	@Test
	void prefixesMessageWithBracketedLabel() {
		assertEquals("[ประกาศ] เซิร์ฟเวอร์จะปิดปรับปรุง 22:00",
				StatusHttpServer.announcementText("ประกาศ", "เซิร์ฟเวอร์จะปิดปรับปรุง 22:00"));
	}

	@Test
	void messageOnlyWhenNoPrefix() {
		assertEquals("hello world", StatusHttpServer.announcementText("", "hello world"));
		assertEquals("hello world", StatusHttpServer.announcementText(null, "  hello world  "));
	}

	@Test
	void trimsPrefixAndMessage() {
		assertEquals("[แจ้งเตือน] อย่าลืมกด Vote",
				StatusHttpServer.announcementText("  แจ้งเตือน ", "  อย่าลืมกด Vote "));
	}

	@Test
	void labelWithoutMessageHasNoTrailingSpace() {
		assertEquals("[อัปเดต]", StatusHttpServer.announcementText("อัปเดต", null));
		assertEquals("", StatusHttpServer.announcementText(null, null));
	}
}
