package studio.timeandtime.claimmap;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import studio.timeandtime.claimmap.anticheat.AntiCheatManager;
import studio.timeandtime.claimmap.anticheat.ViolationStore;
import studio.timeandtime.claimmap.antixray.AntiXrayUpdater;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AntiCheatAndXrayTest {
	@Test
	void vclipOnlyFlagsBlockedOrImpossibleJumps() {
		// The reported false positives: a small upward burst (slime/bed/knockback)
		// in open air must never be a VClip.
		assertFalse(AntiCheatManager.isVclip(2.42, 43, false, false));
		assertFalse(AntiCheatManager.isVclip(3.13, 73, false, false));
		// Real VClip: moving up through a solid block.
		assertTrue(AntiCheatManager.isVclip(2.5, 0, true, false));
		// So large no survival mechanic produces it.
		assertTrue(AntiCheatManager.isVclip(8.0, 0, false, false));
		// Jump Boost explains a big jump.
		assertFalse(AntiCheatManager.isVclip(8.0, 0, false, true));
		// A tiny delta is left alone even when the path looked blocked.
		assertFalse(AntiCheatManager.isVclip(1.2, 0, true, false));
	}

	@Test
	void distanceToBoxMeasuresExactGap() {
		AABB box = new AABB(0, 0, 0, 1, 2, 1);
		assertEquals(0.0, AntiCheatManager.distanceToBox(new Vec3(0.5, 1.0, 0.5), box), 1e-6);
		assertEquals(3.0, AntiCheatManager.distanceToBox(new Vec3(4.0, 1.0, 0.5), box), 1e-6);
	}

	@Test
	void desyncCeilingTreatsImpossibleDistancesAsStale() {
		// 35 blocks (the "Alone" kick) is impossible for a real client and must
		// be re-synced, never flagged.
		assertTrue(AntiCheatManager.isDesync(35.93));
		assertFalse(AntiCheatManager.isDesync(AntiCheatManager.DESYNC_CEILING));
		assertFalse(AntiCheatManager.isDesync(4.0));
	}

	@Test
	void pingAwareReachLimits() {
		// No lag: the vanilla-ish thresholds are exact, and an equal distance is
		// never "beyond".
		assertFalse(AntiCheatManager.beyondAttackReach(3.85, 0));
		assertTrue(AntiCheatManager.beyondAttackReach(3.86, 0));
		assertFalse(AntiCheatManager.beyondBreakReach(5.6, 0));
		assertTrue(AntiCheatManager.beyondBreakReach(5.61, 0));

		// High ping widens the allowance, so a distance that would be flagged on
		// a clean connection is allowed for a laggy player.
		// ping=500 → +0.7 attack reach (limit 4.55) and +1.0 break reach (limit 6.6).
		assertFalse(AntiCheatManager.beyondAttackReach(4.5, 500));
		assertTrue(AntiCheatManager.beyondAttackReach(4.56, 500));
		assertFalse(AntiCheatManager.beyondBreakReach(6.5, 500));
		assertTrue(AntiCheatManager.beyondBreakReach(6.61, 500));
	}

	@Test
	void freecamHoverNeedsAnUnsupportedFrozenBodyStillAiming() {
		// The real signal: floating, motionless past the window, client alive.
		assertTrue(AntiCheatManager.isFreecamHover(false, false, false, 10, 500, 10));
		// Not frozen long enough yet.
		assertFalse(AntiCheatManager.isFreecamHover(false, false, false, 9, 500, 10));
		// Standing on something = an honest player looking around.
		assertFalse(AntiCheatManager.isFreecamHover(true, false, false, 60, 500, 10));
		// Riding, swimming or sleeping keep a body in place legitimately.
		assertFalse(AntiCheatManager.isFreecamHover(false, true, false, 60, 500, 10));
		// Grace after a lag spike or teleport.
		assertFalse(AntiCheatManager.isFreecamHover(false, false, true, 60, 500, 10));
		// A dead or stalled connection stops sending look packets — never flag.
		assertFalse(AntiCheatManager.isFreecamHover(false, false, false, 60,
				AntiCheatManager.ROTATION_ALIVE_MS + 1, 10));
		// No rotation packet at all since join.
		assertFalse(AntiCheatManager.isFreecamHover(false, false, false, 60,
				Long.MAX_VALUE, 10));
	}

	@Test
	void freecamIdleLookIsLogOnlyAndWindowGated() {
		assertTrue(AntiCheatManager.isFreecamIdleLook(60, 200, 60));
		assertFalse(AntiCheatManager.isFreecamIdleLook(59, 200, 60));
		// 0 disables the monitor entirely.
		assertFalse(AntiCheatManager.isFreecamIdleLook(600, 200, 0));
		// Stalled connection: rotation stopped, so this is not a look-around.
		assertFalse(AntiCheatManager.isFreecamIdleLook(60, 10_000, 60));
	}

	@Test
	void supportProbeChecksTheSlabDirectlyUnderTheFeet() {
		// A body resting exactly on a block top (feet at y=64) checks y=63.
		assertTrue(AntiCheatManager.anySupport(8.5, 64.0, 8.5, pos -> pos.getY() == 63));
		// Floating even half a block higher finds nothing under the feet.
		assertFalse(AntiCheatManager.anySupport(8.5, 64.5, 8.5, pos -> pos.getY() == 63));
		// Nothing anywhere in the slab under the feet.
		assertFalse(AntiCheatManager.anySupport(8.5, 64.0, 8.5, pos -> false));
		// A support anywhere in the 0.6-wide footprint counts (edge of a block).
		assertTrue(AntiCheatManager.anySupport(8.5, 64.0, 8.5, pos ->
				pos.getX() == 8 && pos.getZ() == 8 && pos.getY() == 63));
	}

	@Test
	void revealAroundSkipsPositionsOutsideBuildHeight() {
		// Overworld range is -64..319. Breaking a block at y=-63 used to scan
		// down to y=-66 and crash ChunkHolder.blockChanged with
		// "Index -1 out of bounds for length 24".
		assertTrue(AntiXrayUpdater.withinBuildHeight(-64, -64, 320));
		assertTrue(AntiXrayUpdater.withinBuildHeight(319, -64, 320));
		assertFalse(AntiXrayUpdater.withinBuildHeight(-65, -64, 320));
		assertFalse(AntiXrayUpdater.withinBuildHeight(320, -64, 320));
	}

	@Test
	void violationStoreAppendsAndExports(@TempDir Path tempDir) {
		ViolationStore store = new ViolationStore(tempDir, 30);
		long now = System.currentTimeMillis();
		store.append(new ViolationStore.Record(now, "u1", "Tester", "Reach", 10, "cancel", "dist=4.50"));
		var list = store.readRecent(10);
		assertEquals(1, list.size());
		assertEquals("Reach", list.get(0).check());
		assertTrue(store.toJson(10).contains("Tester"));
		assertTrue(store.toCsv(10).contains("dist=4.50"));
	}
}
