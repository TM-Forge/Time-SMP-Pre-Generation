package studio.timeandtime.claimmap;

import org.junit.jupiter.api.Test;

import java.util.concurrent.ThreadFactory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The thread naming used everywhere in the mod: every thread must be a daemon
 * and carry a unique {@code <prefix>-<n>} name so log lines and thread dumps
 * say which subsystem produced them.
 */
class ThreadsTest {

	@Test
	void namesThreadsWithPrefixAndUniqueIndex() {
		ThreadFactory f = Threads.named("timesmp-unit");
		Thread a = f.newThread(() -> {
		});
		Thread b = f.newThread(() -> {
		});
		assertEquals("timesmp-unit-1", a.getName());
		assertEquals("timesmp-unit-2", b.getName());
		assertNotEquals(a.getName(), b.getName());
	}

	@Test
	void threadsAreDaemons() {
		Thread t = Threads.named("timesmp-unit").newThread(() -> {
		});
		assertTrue(t.isDaemon(), "mod threads must not keep the JVM alive");
	}

	@Test
	void eachFactoryCountsOnItsOwn() {
		assertEquals("timesmp-a-1", Threads.named("timesmp-a").newThread(() -> {
		}).getName());
		assertEquals("timesmp-b-1", Threads.named("timesmp-b").newThread(() -> {
		}).getName());
	}
}
