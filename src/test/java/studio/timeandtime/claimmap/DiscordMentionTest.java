package studio.timeandtime.claimmap;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Discord → game chat bridge only mirrors plain text. Discord mentions are
 * markup the game cannot render (players would see a raw {@code <@id>}), so
 * they are detected and rejected exactly like attachments.
 */
class DiscordMentionTest {

	@Test
	void detectsUserMentions() {
		assertTrue(DiscordBridge.containsMention("<@123456789012345678> สวัสดี"));
		assertTrue(DiscordBridge.containsMention("<@!123456789012345678>"));
	}

	@Test
	void detectsRoleAndChannelMentions() {
		assertTrue(DiscordBridge.containsMention("<@&987654321098765432>"));
		assertTrue(DiscordBridge.containsMention("ดู <#123456789012345678> ด้วย"));
	}

	@Test
	void detectsEveryoneAndHere() {
		assertTrue(DiscordBridge.containsMention("@everyone มาด่วน"));
		assertTrue(DiscordBridge.containsMention("hey @here"));
	}

	@Test
	void plainTextIsNotAMention() {
		assertFalse(DiscordBridge.containsMention("สวัสดีครับ"));
		assertFalse(DiscordBridge.containsMention("mail me: a@b.com"));
		assertFalse(DiscordBridge.containsMention("a < b and c > d"));
	}

	@Test
	void nullAndBlankAreNotMentions() {
		assertFalse(DiscordBridge.containsMention(null));
		assertFalse(DiscordBridge.containsMention(""));
	}
}