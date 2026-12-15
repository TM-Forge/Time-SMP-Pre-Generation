package studio.timeandtime.claimmap.antixray;

import org.junit.jupiter.api.Test;

import java.util.BitSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * "อุดช่องใต้ดินด้วยสโตนปลอม" — enclosed air is sent as stone, and air a player
 * can actually reach is never touched.
 *
 * <p>The flood fill is the reachability proof: a cell is filled only when it
 * cannot be reached from the section border, so no cave, corridor or dug tunnel
 * is ever closed.
 *
 * <p>Two masks are tested separately: {@code passable} is what the fill walks
 * through (sky, fluids, revealed blocks included) and {@code fillable} is the
 * subset that may be drawn over. A pocket beside the sky must still be filled;
 * the sky itself never is.
 */
class AntiXrayTunnelFillPolicyTest {

	/** A section that is solid rock with one sealed 1-block pocket. */
	private static boolean[][][] pocket(int px, int py, int pz) {
		boolean[][][] m = new boolean[16][16][16];
		m[px][py][pz] = true;
		return m;
	}

	private static boolean[][][] copy(boolean[][][] m) {
		boolean[][][] out = new boolean[16][16][16];
		for (int x = 0; x < 16; x++) {
			for (int y = 0; y < 16; y++) {
				for (int z = 0; z < 16; z++) {
					out[x][y][z] = m[x][y][z];
				}
			}
		}
		return out;
	}

	@Test
	void aFullyEnclosedPocketIsFilled() {
		boolean[][][] air = pocket(8, 8, 8);
		AntiXrayTunnelFillPolicy.Result r = AntiXrayTunnelFillPolicy.analyse(
				copy(air), copy(air), AntiXrayTunnelFillPolicy.DEFAULT_BUDGET, null);
		assertFalse(r.aborted());
		assertEquals(1, r.cells());
		assertTrue(r.fill().get(AntiXrayTunnelFillPolicy.index(8, 8, 8)));
	}

	@Test
	void airTouchingTheSectionBorderIsNeverFilled() {
		// Air on a face is reachable from outside the section: it is a cave mouth.
		boolean[][][] air = pocket(0, 8, 8);
		AntiXrayTunnelFillPolicy.Result r = AntiXrayTunnelFillPolicy.analyse(
				copy(air), copy(air), AntiXrayTunnelFillPolicy.DEFAULT_BUDGET, null);
		assertEquals(0, r.cells());
		assertTrue(r.isEmpty());
	}

	@Test
	void anAirCorridorReachingTheBorderKeepsEveryCellOpen() {
		// A tunnel that runs from one face to the other: a corridor, not a pocket.
		boolean[][][] air = new boolean[16][16][16];
		for (int x = 0; x < 16; x++) {
			air[x][8][8] = true;
		}
		AntiXrayTunnelFillPolicy.Result r = AntiXrayTunnelFillPolicy.analyse(
				copy(air), copy(air), AntiXrayTunnelFillPolicy.DEFAULT_BUDGET, null);
		assertEquals(0, r.cells(), "the whole corridor is reachable and stays air");
	}

	@Test
	void aPocketConnectedToACorridorIsNotFilled() {
		boolean[][][] air = new boolean[16][16][16];
		for (int x = 0; x < 16; x++) {
			air[x][8][8] = true;
		}
		// Side branch of the corridor: reachable, so it must stay open too.
		air[8][9][8] = true;
		air[8][10][8] = true;
		AntiXrayTunnelFillPolicy.Result r = AntiXrayTunnelFillPolicy.analyse(
				copy(air), copy(air), AntiXrayTunnelFillPolicy.DEFAULT_BUDGET, null);
		assertEquals(0, r.cells());
	}

	@Test
	void diagonallySeparatedPocketsAreBothFilled() {
		// Two pockets that touch only at a corner are not reachable from each
		// other: bodies cannot move diagonally through solid rock.
		boolean[][][] air = pocket(4, 4, 4);
		air[5][5][4] = true;
		AntiXrayTunnelFillPolicy.Result r = AntiXrayTunnelFillPolicy.analyse(
				copy(air), copy(air), AntiXrayTunnelFillPolicy.DEFAULT_BUDGET, null);
		assertEquals(2, r.cells(), "both pockets are enclosed, so both are filled");
	}

	/**
	 * The reason passable and fillable are separate: a pocket under the surface is
	 * surrounded by rock on six sides, but the sky above the surface is one block
	 * away. The sky must let the fill travel past it (it is open air), yet the sky
	 * itself must never be turned into stone.
	 */
	@Test
	void theSkyIsWalkedThroughButNeverTurnedIntoStone() {
		// passable: a big sky box at the top of the section, plus one isolated
		// underground pocket. The sky is open air to the flood fill, but it is not
		// fillable, so only the pocket gets masked.
		boolean[][][] passable = new boolean[16][16][16];
		for (int y = 8; y < 16; y++) {
			for (int x = 0; x < 16; x++) {
				for (int z = 0; z < 16; z++) {
					passable[x][y][z] = true;
				}
			}
		}
		passable[3][3][3] = true;
		boolean[][][] fillable = pocket(3, 3, 3);
		AntiXrayTunnelFillPolicy.Result r = AntiXrayTunnelFillPolicy.analyse(
				passable, fillable, AntiXrayTunnelFillPolicy.DEFAULT_BUDGET, null);
		assertEquals(1, r.cells());
		assertTrue(r.fill().get(AntiXrayTunnelFillPolicy.index(3, 3, 3)));
		assertFalse(r.fill().get(AntiXrayTunnelFillPolicy.index(4, 10, 4)),
				"sky cells are passable but never filled");
	}

	@Test
	void theProtectedBubbleAroundAPlayerIsNeverFilled() {
		boolean[][][] air = pocket(8, 8, 8);
		boolean[][][] protect = new boolean[16][16][16];
		protect[8][8][8] = true;
		AntiXrayTunnelFillPolicy.Result r = AntiXrayTunnelFillPolicy.analyse(
				copy(air), copy(air), AntiXrayTunnelFillPolicy.DEFAULT_BUDGET, protect);
		assertEquals(0, r.cells());
	}

	@Test
	void theBudgetAbortsAWholeSectionInsteadOfFillingHalfOfIt() {
		// A huge open area: the flood fill would visit many cells. Aborting must
		// leave the section completely untouched, never partially masked.
		boolean[][][] air = new boolean[16][16][16];
		for (int x = 0; x < 16; x++) {
			for (int y = 0; y < 16; y++) {
				for (int z = 0; z < 16; z++) {
					air[x][y][z] = true;
				}
			}
		}
		AntiXrayTunnelFillPolicy.Result r = AntiXrayTunnelFillPolicy.analyse(
				copy(air), copy(air), 32, null);
		assertTrue(r.aborted());
		assertEquals(0, r.cells());
	}

	@Test
	void aLowerBudgetStillFillsASmallSealedPocket() {
		boolean[][][] air = pocket(8, 8, 8);
		AntiXrayTunnelFillPolicy.Result r = AntiXrayTunnelFillPolicy.analyse(
				copy(air), copy(air), 64, null);
		assertFalse(r.aborted());
		assertEquals(1, r.cells());
	}

	@Test
	void anEmptySectionDoesNothing() {
		boolean[][][] none = new boolean[16][16][16];
		AntiXrayTunnelFillPolicy.Result r = AntiXrayTunnelFillPolicy.analyse(
				none, none, AntiXrayTunnelFillPolicy.DEFAULT_BUDGET, null);
		assertTrue(r.isEmpty());
		assertFalse(r.aborted());
	}

	@Test
	void cellOrderMatchesTheMaskBitLayout() {
		// The filler decodes the mask as x | y<<4 | z<<8; a mismatch here would
		// write stone into the wrong block.
		assertEquals(0, AntiXrayTunnelFillPolicy.index(0, 0, 0));
		assertEquals(1, AntiXrayTunnelFillPolicy.index(1, 0, 0));
		assertEquals(16, AntiXrayTunnelFillPolicy.index(0, 1, 0));
		assertEquals(256, AntiXrayTunnelFillPolicy.index(0, 0, 1));
		BitSet mask = new BitSet(4096);
		mask.set(AntiXrayTunnelFillPolicy.index(15, 15, 15));
		int i = mask.nextSetBit(0);
		assertEquals(15, i & 15);
		assertEquals(15, (i >> 4) & 15);
		assertEquals(15, (i >> 8) & 15);
	}
}
