package studio.timeandtime.claimmap;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;

class LandPriceServiceTest {

	@Test
	void testFloorPriceAndIncrease(@TempDir Path tmp) {
		Path file = tmp.resolve("land-price.json");
		LandPriceService service = new LandPriceService(file, 0, () -> 1_000_000L);

		assertEquals(LandPriceService.MIN_PRICE, service.currentPrice());
		assertEquals(Money.fromEria(100_000L), service.currentPrice());

		// Purchase increments price
		service.onCellPurchased();
		assertEquals(Money.fromEria(130_000L), service.currentPrice());

		service.onCellPurchased();
		assertEquals(Money.fromEria(160_000L), service.currentPrice());
	}

	@Test
	void testMaxPriceCeiling(@TempDir Path tmp) {
		Path file = tmp.resolve("land-price.json");
		LandPriceService service = new LandPriceService(file, 0, () -> 1_000_000L);

		for (int i = 0; i < 50; i++) {
			service.onCellPurchased();
		}
		assertEquals(LandPriceService.MAX_PRICE, service.currentPrice());
		assertEquals(Money.fromEria(1_000_000L), service.currentPrice());
	}

	@Test
	void testPersistenceAndDecayFloor(@TempDir Path tmp) {
		Path file = tmp.resolve("land-price.json");
		// A frozen clock: the reload must not decay between the two reads.
		LandPriceService service = new LandPriceService(file, 0, () -> 1_000_000L);

		service.onCellPurchased();
		service.onCellPurchased();
		long p1 = service.currentPrice();
		assertTrue(p1 > LandPriceService.MIN_PRICE);

		// Reload from file
		LandPriceService reloaded = new LandPriceService(file, 0, () -> 1_000_000L);
		assertEquals(p1, reloaded.currentPrice());
	}

	@Test
	void priceDecaysByFifteenThousandEriaPerHour(@TempDir Path tmp) {
		Path file = tmp.resolve("land-price.json");
		AtomicLong clock = new AtomicLong(0L);
		LandPriceService service = new LandPriceService(file, 0, clock::get);

		service.onCellPurchased(); // 130,000 eria at t=0
		// One idle hour passes without a purchase.
		clock.addAndGet(60L * 60L * 1000L);
		assertEquals(Money.fromEria(115_000L), service.currentPrice());
	}

	@Test
	void legacyWholeEriaPriceIsMigrated(@TempDir Path tmp) throws Exception {
		Path file = tmp.resolve("land-price.json");
		long t = 1_700_000_000_000L;
		java.nio.file.Files.writeString(file, "{\"price\":100000,\"lastUpdateTime\":" + t + "}");

		LandPriceService service = new LandPriceService(file, 0, () -> t);

		assertEquals(Money.fromEria(100_000L), service.currentPrice());
		assertTrue(java.nio.file.Files.readString(file).contains("\"scale\":100"));
	}
}
