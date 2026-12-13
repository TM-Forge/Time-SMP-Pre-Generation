package studio.timeandtime.claimmap.status;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Block-placement counters persisted to {@code places.json}. */
class PlacedTrackerTest {
	@TempDir
	Path tmp;

	@Test
	void countsPerPlayerAndRoundTripsThroughDisk() throws Exception {
		Path file = tmp.resolve("places.json");
		PlacedTracker tracker = new PlacedTracker(file);

		UUID alice = UUID.randomUUID();
		UUID bob = UUID.randomUUID();
		tracker.record(alice, "Alice");
		tracker.record(alice, "Alice");
		tracker.record(bob, "Bob");
		assertEquals(2L, tracker.placedOf(alice));
		assertEquals(1L, tracker.placedOf(bob));
		assertEquals(0L, tracker.placedOf(UUID.randomUUID()));

		tracker.save();
		assertTrue(Files.exists(file));
		String raw = Files.readString(file, StandardCharsets.UTF_8);
		assertTrue(raw.contains("Alice"), raw);
		assertTrue(raw.contains("\"placed\": 2"), raw);

		// A fresh tracker reads the same counts back.
		PlacedTracker reloaded = new PlacedTracker(file);
		assertEquals(2L, reloaded.placedOf(alice));
		assertEquals(1L, reloaded.placedOf(bob));
	}

	@Test
	void ignoresNullUuid() {
		PlacedTracker tracker = new PlacedTracker(tmp.resolve("places.json"));
		tracker.record((UUID) null, "Ghost");
		assertEquals(0L, tracker.placedOf(null));
	}
}
