package studio.timeandtime.claimmap.status;

import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The order/auction notification feed behind the web dashboard. */
class BoardFeedTest {
	@TempDir
	Path tmp;

	private static JsonObject embed(String title) {
		JsonObject o = new JsonObject();
		o.addProperty("title", title);
		o.addProperty("color", 0x5865F2);
		return o;
	}

	@Test
	void recordsNewestFirstAndFiltersByKind() {
		BoardFeed feed = new BoardFeed(tmp.resolve("feed.jsonl"));
		feed.record("order", "o1", embed("first"));
		feed.record("auction", "a1", embed("second"));

		JsonObject all = com.google.gson.JsonParser.parseString(feed.toJson(10, null)).getAsJsonObject();
		assertEquals(2, all.get("feed").getAsJsonArray().size());
		assertEquals("second", all.get("feed").getAsJsonArray().get(0)
				.getAsJsonObject().getAsJsonObject("embed").get("title").getAsString());

		JsonObject onlyOrder = com.google.gson.JsonParser.parseString(feed.toJson(10, "order")).getAsJsonObject();
		assertEquals(1, onlyOrder.get("feed").getAsJsonArray().size());
		assertEquals("order", onlyOrder.get("feed").getAsJsonArray().get(0)
				.getAsJsonObject().get("kind").getAsString());
	}

	@Test
	void limitsTheNumberOfEntriesReturned() {
		BoardFeed feed = new BoardFeed(tmp.resolve("feed.jsonl"));
		for (int i = 0; i < 5; i++) feed.record("order", "o" + i, embed("t" + i));
		JsonObject one = com.google.gson.JsonParser.parseString(feed.toJson(1, null)).getAsJsonObject();
		assertEquals(1, one.get("feed").getAsJsonArray().size());
		assertEquals("t4", one.get("feed").getAsJsonArray().get(0)
				.getAsJsonObject().getAsJsonObject("embed").get("title").getAsString());
	}

	@Test
	void survivesAReloadFromDisk() {
		Path file = tmp.resolve("feed.jsonl");
		BoardFeed first = new BoardFeed(file);
		first.record("order", "o1", embed("hello"));
		first.record("auction", "a1", embed("world"));

		BoardFeed reloaded = new BoardFeed(file);
		JsonObject all = com.google.gson.JsonParser.parseString(reloaded.toJson(10, null)).getAsJsonObject();
		assertEquals(2, all.get("feed").getAsJsonArray().size());
		assertEquals("world", all.get("feed").getAsJsonArray().get(0)
				.getAsJsonObject().getAsJsonObject("embed").get("title").getAsString());
		assertTrue(java.nio.file.Files.exists(file));
	}
}
