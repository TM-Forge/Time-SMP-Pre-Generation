package studio.timeandtime.claimmap;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The action-bar line shown for the held item. Pure string building, so no
 * live registry or Minecraft server is needed.
 */
class HeldItemPriceTest {
	@Test
	void showsOnlyTheSellPrice() {
		String line = HeldItemPriceTicker.format("Diamond", 1250, "Eria");
		assertTrue(line.contains("Diamond"), line);
		assertTrue(line.contains("ขาย"), line);
		assertTrue(line.contains("12.50"), line);
		assertFalse(line.contains("คลัง"), line);
	}

	@Test
	void lineNeverMentionsTheWarehouse() {
		String line = HeldItemPriceTicker.format("Cobblestone", 100, "Eria");
		assertFalse(line.contains("คลัง"), line);
		assertFalse(line.contains("×"), line);
	}

	@Test
	void currencyIsAppended() {
		String line = HeldItemPriceTicker.format("Dirt", 150, "Baht");
		assertTrue(line.contains("1.50 Baht"), line);
	}

	// ---- ShowState: show for 3s, then turn off ------------------------------

	private static final long SHOW_MS = 3_000L;

	@Test
	void showsOnceThenStaysOffUntilAnotherItem() {
		HeldItemPriceTicker.ShowState s = new HeldItemPriceTicker.ShowState();
		long t0 = 0;

		// Selecting a priced item shows its line.
		assertEquals("LINE-A", s.update("minecraft:diamond", "LINE-A", t0, SHOW_MS));
		// Still inside the window: no repeat.
		assertNull(s.update("minecraft:diamond", "LINE-A", t0 + 1_000, SHOW_MS));
		// 3 seconds over: turn off.
		assertEquals("", s.update("minecraft:diamond", "LINE-A", t0 + SHOW_MS, SHOW_MS));
		// Same item afterwards: stays off.
		assertNull(s.update("minecraft:diamond", "LINE-A", t0 + 10_000, SHOW_MS));
		// Selecting another item shows its price again.
		assertEquals("LINE-B", s.update("minecraft:stone", "LINE-B", t0 + 11_000, SHOW_MS));
	}

	@Test
	void emptyHandThenSameItemShowsAgain() {
		HeldItemPriceTicker.ShowState s = new HeldItemPriceTicker.ShowState();

		assertEquals("LINE-A", s.update("minecraft:diamond", "LINE-A", 0, SHOW_MS));
		// Hand emptied: the line goes away.
		assertEquals("", s.update(null, null, 1_000, SHOW_MS));
		// Back to the very same item: the price pops up again. Players read the
		// line as a lookup, so a missing repeat looked like a broken price.
		assertEquals("LINE-A", s.update("minecraft:diamond", "LINE-A", 2_000, SHOW_MS));
		// And it turns off on its own deadline again.
		assertEquals("", s.update("minecraft:diamond", "LINE-A", 2_000 + SHOW_MS, SHOW_MS));
	}

	@Test
	void swappingBackAndForthShowsThePriceEveryTime() {
		HeldItemPriceTicker.ShowState s = new HeldItemPriceTicker.ShowState();

		assertEquals("A", s.update("a:one", "A", 0, SHOW_MS));
		assertEquals("B", s.update("b:two", "B", 100, SHOW_MS));
		// Back to the first item: it must announce again, not stay silent.
		assertEquals("A", s.update("a:one", "A", 200, SHOW_MS));
	}

	@Test
	void emptyHandClearsOnlyWhenTheLineIsOn() {
		HeldItemPriceTicker.ShowState s = new HeldItemPriceTicker.ShowState();

		// Nothing selected yet: no send.
		assertNull(s.update(null, null, 0, SHOW_MS));

		s.update("minecraft:diamond", "LINE", 0, SHOW_MS);
		// Hand emptied while visible: clear immediately.
		assertEquals("", s.update(null, null, 1_000, SHOW_MS));
		// Hand stays empty: no repeat.
		assertNull(s.update(null, null, 2_000, SHOW_MS));
	}

	@Test
	void priceChangeWhileVisibleRefreshesTextButKeepsDeadline() {
		HeldItemPriceTicker.ShowState s = new HeldItemPriceTicker.ShowState();

		s.update("minecraft:diamond", "OLD", 0, SHOW_MS);
		// Price moved within the 3s window: new text, window not restarted.
		assertEquals("NEW", s.update("minecraft:diamond", "NEW", 2_000, SHOW_MS));
		// Deadline is still measured from the original selection.
		assertEquals("", s.update("minecraft:diamond", "NEW", 3_500, SHOW_MS));
	}

	@Test
	void turningOffTwiceSendsNothing() {
		HeldItemPriceTicker.ShowState s = new HeldItemPriceTicker.ShowState();
		s.update("minecraft:diamond", "LINE", 0, SHOW_MS);

		assertEquals("", s.clear());
		assertNull(s.clear());
	}

	// ---- probe cadence: instant on item change, throttled refresh -----------

	@Test
	void probesImmediatelyForANewItem() {
		// A freshly selected item is looked up on the same tick it is held.
		assertTrue(new HeldItemPriceTicker.ShowState().shouldProbe("minecraft:diamond", 0, 1_000));
	}

	@Test
	void doesNotReprobeTheSameVisibleItemEveryTick() {
		HeldItemPriceTicker.ShowState s = new HeldItemPriceTicker.ShowState();
		assertTrue(s.shouldProbe("minecraft:diamond", 0, 1_000));
		s.update("minecraft:diamond", "LINE", 0, SHOW_MS);
		// Still inside the refresh window: no extra price lookups.
		assertFalse(s.shouldProbe("minecraft:diamond", 500, 1_000));
	}

	@Test
	void refreshesAVisibleLineAfterTheInterval() {
		HeldItemPriceTicker.ShowState s = new HeldItemPriceTicker.ShowState();
		assertTrue(s.shouldProbe("minecraft:diamond", 0, 1_000));
		s.update("minecraft:diamond", "LINE", 0, SHOW_MS);
		assertTrue(s.shouldProbe("minecraft:diamond", 1_000, 1_000));
	}

	@Test
	void probesAgainWhenTheHeldItemChanges() {
		HeldItemPriceTicker.ShowState s = new HeldItemPriceTicker.ShowState();
		assertTrue(s.shouldProbe("minecraft:diamond", 0, 1_000));
		assertTrue(s.shouldProbe("minecraft:stone", 5, 1_000));
	}

	@Test
	void unpricedItemIsProbedOnceNotEveryTick() {
		HeldItemPriceTicker.ShowState s = new HeldItemPriceTicker.ShowState();
		assertTrue(s.shouldProbe("minecraft:dirt", 0, 1_000));
		// Unpriced: update() clears the line and keeps nothing visible.
		s.update("minecraft:dirt", null, 0, SHOW_MS);
		assertFalse(s.shouldProbe("minecraft:dirt", 1, 1_000));
	}

	@Test
	void emptyHandIsNeverProbed() {
		assertFalse(new HeldItemPriceTicker.ShowState().shouldProbe(null, 0, 1_000));
	}
}
