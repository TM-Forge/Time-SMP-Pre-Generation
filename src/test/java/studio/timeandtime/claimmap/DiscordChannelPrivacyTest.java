package studio.timeandtime.claimmap;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The permission rewrite used to hide the chat channel from a role while offline. */
class DiscordChannelPrivacyTest {
	private static JsonArray parse(String json) {
		return JsonParser.parseString(json).getAsJsonArray();
	}

	@Test
	void deniesViewAndSendOnTheTargetRole() {
		// The Time SMP role currently *allows* view (1024); @everyone stays private.
		JsonArray current = parse("["
				+ "{\"id\":\"guild\",\"type\":0,\"allow\":\"0\",\"deny\":\"1024\"},"
				+ "{\"id\":\"role-time\",\"type\":0,\"allow\":\"1024\",\"deny\":\"0\"},"
				+ "{\"id\":\"role-other\",\"type\":0,\"allow\":\"2048\",\"deny\":\"0\"}]");
		JsonArray out = DiscordRest.privateOverwrites(current, "role-time");

		assertEquals(3, out.size());
		JsonObject role = out.get(1).getAsJsonObject();
		assertEquals("role-time", role.get("id").getAsString());
		long allow = DiscordRest.permBits(role.get("allow").getAsString());
		long deny = DiscordRest.permBits(role.get("deny").getAsString());
		assertEquals(0L, allow & DiscordRest.PERM_VIEW_CHANNEL, "view must no longer be allowed");
		assertTrue((deny & DiscordRest.PERM_VIEW_CHANNEL) != 0, "view must be denied");
		assertTrue((deny & DiscordRest.PERM_SEND_MESSAGES) != 0, "send must be denied");
	}

	@Test
	void leavesEveryoneAndOtherRolesUntouched() {
		JsonArray current = parse("["
				+ "{\"id\":\"guild\",\"type\":0,\"allow\":\"0\",\"deny\":\"1024\"},"
				+ "{\"id\":\"role-other\",\"type\":0,\"allow\":\"2048\",\"deny\":\"0\"}]");
		JsonArray out = DiscordRest.privateOverwrites(current, "role-time");

		// A new overwrite is appended for the target; @everyone and the other role
		// keep their exact values (the channel is already private for @everyone).
		assertEquals(3, out.size());
		assertEquals("0", out.get(0).getAsJsonObject().get("allow").getAsString());
		assertEquals("1024", out.get(0).getAsJsonObject().get("deny").getAsString());
		assertEquals("2048", out.get(1).getAsJsonObject().get("allow").getAsString());
		JsonObject added = out.get(2).getAsJsonObject();
		assertEquals("role-time", added.get("id").getAsString());
		assertEquals(0, added.get("type").getAsInt());
		long deny = DiscordRest.permBits(added.get("deny").getAsString());
		assertTrue((deny & DiscordRest.PERM_VIEW_CHANNEL) != 0);
	}

	@Test
	void keepsExistingDeniedBits() {
		// An overwrite that already denies some other permission must not lose it.
		JsonArray current = parse("[{\"id\":\"role-time\",\"type\":0,\"allow\":\"0\",\"deny\":\"8\"}]");
		JsonArray out = DiscordRest.privateOverwrites(current, "role-time");
		long deny = DiscordRest.permBits(out.get(0).getAsJsonObject().get("deny").getAsString());
		assertEquals(8L, deny & 8L, "pre-existing deny bits are preserved");
		assertTrue((deny & DiscordRest.PERM_VIEW_CHANNEL) != 0);
	}
}