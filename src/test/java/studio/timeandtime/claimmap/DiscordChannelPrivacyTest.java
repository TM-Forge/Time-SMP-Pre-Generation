package studio.timeandtime.claimmap;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The permission rewrite used to hide the chat channel while the server is offline. */
class DiscordChannelPrivacyTest {
	private static JsonArray parse(String json) {
		return JsonParser.parseString(json).getAsJsonArray();
	}

	@Test
	void deniesViewAndSendOnTheEveryoneOverwrite() {
		// @everyone currently *allows* view (1024); every other overwrite is kept.
		JsonArray current = parse("["
				+ "{\"id\":\"guild\",\"type\":0,\"allow\":\"1024\",\"deny\":\"0\"},"
				+ "{\"id\":\"role-a\",\"type\":0,\"allow\":\"2048\",\"deny\":\"0\"}]");
		JsonArray out = DiscordRest.privateOverwrites(current, "guild");

		assertEquals(2, out.size());
		JsonObject everyone = out.get(0).getAsJsonObject();
		assertEquals("guild", everyone.get("id").getAsString());
		long allow = DiscordRest.permBits(everyone.get("allow").getAsString());
		long deny = DiscordRest.permBits(everyone.get("deny").getAsString());
		assertEquals(0L, allow & DiscordRest.PERM_VIEW_CHANNEL, "view must no longer be allowed");
		assertTrue((deny & DiscordRest.PERM_VIEW_CHANNEL) != 0, "view must be denied");
		assertTrue((deny & DiscordRest.PERM_SEND_MESSAGES) != 0, "send must be denied");
		// The unrelated role overwrite is left exactly as it was.
		assertEquals("role-a", out.get(1).getAsJsonObject().get("id").getAsString());
		assertEquals("2048", out.get(1).getAsJsonObject().get("allow").getAsString());
	}

	@Test
	void addsAnEveryoneOverwriteWhenThereIsNone() {
		JsonArray current = parse("[{\"id\":\"role-b\",\"type\":0,\"allow\":\"0\",\"deny\":\"0\"}]");
		JsonArray out = DiscordRest.privateOverwrites(current, "guild");
		assertEquals(2, out.size());
		JsonObject everyone = out.get(1).getAsJsonObject();
		assertEquals("guild", everyone.get("id").getAsString());
		assertEquals(0, everyone.get("type").getAsInt());
		long deny = DiscordRest.permBits(everyone.get("deny").getAsString());
		assertTrue((deny & DiscordRest.PERM_VIEW_CHANNEL) != 0);
	}

	@Test
	void keepsExistingDeniedBits() {
		// An overwrite that already denies some other permission must not lose it.
		JsonArray current = parse("[{\"id\":\"guild\",\"type\":0,\"allow\":\"0\",\"deny\":\"8\"}]");
		JsonArray out = DiscordRest.privateOverwrites(current, "guild");
		long deny = DiscordRest.permBits(out.get(0).getAsJsonObject().get("deny").getAsString());
		assertEquals(8L, deny & 8L, "pre-existing deny bits are preserved");
		assertTrue((deny & DiscordRest.PERM_VIEW_CHANNEL) != 0);
	}
}
