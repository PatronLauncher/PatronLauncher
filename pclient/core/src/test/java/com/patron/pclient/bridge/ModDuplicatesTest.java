package com.patron.pclient.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** PClient'ta zaten olan özellikleri ve performans paketini kuran modlar tanınır. */
class ModDuplicatesTest {
	@Test
	void zoomifyIsTheZoomModule() {
		assertEquals("zoom", ModDuplicates.moduleFor("zoomify"));
		assertEquals("zoom", ModDuplicates.moduleFor("ok-zoomer"));
	}

	@Test
	void appleSkinIsNoDuplicate() {
		assertNull(ModDuplicates.moduleFor("appleskin"));
		assertFalse(ModDuplicates.performancePack("appleskin"));
	}

	@Test
	void sodiumIsInThePerformancePack() {
		assertTrue(ModDuplicates.performancePack("sodium"));
		assertTrue(ModDuplicates.performancePack("iris"));
		assertNull(ModDuplicates.moduleFor("sodium"));
	}
}
