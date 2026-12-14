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
