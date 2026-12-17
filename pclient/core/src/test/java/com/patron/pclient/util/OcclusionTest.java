package com.patron.pclient.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Duvar arkası eleme: yalnızca kesinlikle görünmeyen kutular gizli sayılır. */
class OcclusionTest {
	/** z=5'te sonsuz duvar. */
	private static final Occlusion.Blocks WALL = (x, y, z) -> z == 5;
	private static final double[] PLAYER = { -0.3, 64, 9.7, 0.3, 65.8, 10.3 };

	private static boolean visible(Occlusion.Blocks b, double[] box) { return Occlusion.visible(b, 0.5, 65.6, 0.5, box[0], box[1], box[2], box[3], box[4], box[5]); }

	@Test
	void anEntityInTheOpenIsVisible() { assertTrue(visible((x, y, z) -> false, PLAYER)); }

	@Test
	void anEntityBehindAWallIsHidden() { assertFalse(visible(WALL, PLAYER)); }

	@Test
	void anEntityInFrontOfTheWallIsVisible() { assertTrue(visible(WALL, new double[] { 0, 64, 3, 0.6, 65.8, 3.6 })); }

	@Test
	void aHeadAboveTheWallIsEnoughToBeVisible() { assertTrue(visible((x, y, z) -> z == 5 && y < 65, PLAYER)); }

	/** Köşeden çıkan oyuncu geç görünmesin diye kutu yarım blok büyütülür. */
	@Test
	void anEntityAboutToStepOutIsAlreadyVisible() {
		Occlusion.Blocks corner = (x, y, z) -> z == 5 && x < 1;
		assertTrue(visible(corner, new double[] { 1.0, 64, 9.7, 1.6, 65.8, 10.3 }));
	}

	@Test
	void aCameraInsideABlockSeesEverything() { assertTrue(visible((x, y, z) -> true, PLAYER)); }

	@Test
	void aCameraInsideTheBoxSeesIt() { assertTrue(visible(WALL, new double[] { 0, 64, 0, 1, 67, 1 })); }

	@Test
	void coordinatesBelowZeroWork() {
		assertFalse(Occlusion.visible((x, y, z) -> z == -5, 0.5, 65.6, -0.5, -0.3, 64, -10.3, 0.3, 65.8, -9.7));
		assertTrue(Occlusion.visible((x, y, z) -> z == 5, 0.5, 65.6, -0.5, -0.3, 64, -10.3, 0.3, 65.8, -9.7));
	}

	@Test
	void theAnswerIsKeptForAShortTimeAndThenRefreshed() {
		int[] lookups = { 0 };
		boolean[] wall = { true };
		Occlusion.Blocks b = (x, y, z) -> {
			lookups[0]++;
			return wall[0] && z == 5;
		};
		Occlusion.State s = new Occlusion.State();
		assertTrue(s.hidden(1000, b, 0.5, 65.6, 0.5, PLAYER[0], PLAYER[1], PLAYER[2], PLAYER[3], PLAYER[4], PLAYER[5]));
		int first = lookups[0];
		wall[0] = false;
		assertTrue(s.hidden(1000 + Occlusion.HIDDEN_MS - 1, b, 0.5, 65.6, 0.5, PLAYER[0], PLAYER[1], PLAYER[2], PLAYER[3], PLAYER[4], PLAYER[5]));
		assertEquals(first, lookups[0]);
		assertFalse(s.hidden(1000 + Occlusion.HIDDEN_MS, b, 0.5, 65.6, 0.5, PLAYER[0], PLAYER[1], PLAYER[2], PLAYER[3], PLAYER[4], PLAYER[5]));
	}
}
