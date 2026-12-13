package studio.timeandtime.claimmap;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The plan behind the offline privacy pass ({@link DiscordBridge}). The chat
 * channel is emptied and hidden; the order and auction boards are only hidden so
 * their cards survive.
 */
class OfflineChannelPlanTest {

	@Test
	void wipesTheChatChannelAndOnlyHidesTheBoards() {
		List<DiscordBridge.OfflineChannel> plan = DiscordBridge.offlineChannelPlan(
				"chat", "image", "order", "auction");
		assertEquals(4, plan.size());
		assertEquals(new DiscordBridge.OfflineChannel("chat", true, true), plan.get(0));
		assertEquals(new DiscordBridge.OfflineChannel("image", true, true), plan.get(1));
		assertEquals(new DiscordBridge.OfflineChannel("order", false, true), plan.get(2));
		assertEquals(new DiscordBridge.OfflineChannel("auction", false, true), plan.get(3));
	}

	@Test
	void collapsesTheImageChannelIntoChat() {
		// The live config points both keys at the same channel.
		List<DiscordBridge.OfflineChannel> plan = DiscordBridge.offlineChannelPlan(
				"same", "same", "order", "auction");
		assertEquals(3, plan.size());
		assertEquals(new DiscordBridge.OfflineChannel("same", true, true), plan.get(0));
		assertEquals(new DiscordBridge.OfflineChannel("order", false, true), plan.get(1));
		assertEquals(new DiscordBridge.OfflineChannel("auction", false, true), plan.get(2));
	}

	@Test
	void aWipeWinsWhenTwoRolesShareAChannel() {
		// Order board pointed at the chat channel: it must still be emptied.
		List<DiscordBridge.OfflineChannel> plan = DiscordBridge.offlineChannelPlan(
				"shared", "", "shared", "");
		assertEquals(1, plan.size());
		assertEquals(new DiscordBridge.OfflineChannel("shared", true, true), plan.get(0));
	}

	@Test
	void dropsBlankAndNullIds() {
		List<DiscordBridge.OfflineChannel> plan = DiscordBridge.offlineChannelPlan(
				"chat", null, "  ", "");
		assertEquals(1, plan.size());
		DiscordBridge.OfflineChannel only = plan.get(0);
		assertEquals("chat", only.id());
		assertTrue(only.wipe());
		assertTrue(only.hide());
	}

	@Test
	void everythingDisablesWhenNoChannelIsConfigured() {
		assertTrue(DiscordBridge.offlineChannelPlan(null, null, null, null).isEmpty());
		assertTrue(DiscordBridge.offlineChannelPlan("", "", "", "").isEmpty());
	}
}
