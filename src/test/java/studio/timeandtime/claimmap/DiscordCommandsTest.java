package studio.timeandtime.claimmap;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Discord's limits for a command payload: every command and option description is 1..100
 * characters. One that is too long makes Discord reject the whole guild-command PUT, and the
 * registered slash commands then stay whatever the last successful push left (silently stale).
 */
class DiscordCommandsTest {

	@Test
	void descriptionsFitDiscordLimits() {
		for (JsonElement element : DiscordCommands.guildCommands()) {
			JsonObject command = element.getAsJsonObject();
			String name = command.get("name").getAsString();
			checkDescription(command, name);
			if (command.has("options")) {
				checkOptions(command.getAsJsonArray("options"), name);
			}
		}
	}

	private static void checkOptions(JsonArray options, String parent) {
		for (JsonElement element : options) {
			JsonObject option = element.getAsJsonObject();
			String name = parent + "." + option.get("name").getAsString();
			checkDescription(option, name);
			if (option.has("options")) {
				checkOptions(option.getAsJsonArray("options"), name);
			}
		}
	}

	private static void checkDescription(JsonObject node, String where) {
		int length = node.get("description").getAsString().length();
		assertTrue(length >= 1 && length <= 100,
			where + " description must be 1..100 characters for Discord, but was " + length);
	}
}
