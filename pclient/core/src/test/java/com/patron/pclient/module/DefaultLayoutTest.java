package com.patron.pclient.module;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.patron.pclient.modules.ClockModule;
import com.patron.pclient.modules.CoordinatesModule;
import com.patron.pclient.modules.ExtraHudModules;
import com.patron.pclient.modules.FullbrightModule;
import org.junit.jupiter.api.Test;

/** Yeni oyuncunun varsayılan profili: oyuncunun hazırladığı HUD düzeni (2026-12-01), gereksiz modüller kapalı. */
class DefaultLayoutTest {
	@Test
	void hudModulesStartOnAtTheirLayoutPositions() {
		CoordinatesModule coords = new CoordinatesModule();
		assertTrue(coords.enabledByDefault());
		assertEquals(0.0046, coords.defaultX(), 1e-9);
		assertEquals(0.0537, coords.defaultY(), 1e-9);
		ClockModule clock = new ClockModule();
		assertTrue(clock.enabledByDefault(), "saat düzende açık");
		assertEquals(0.3853, clock.fx, 1e-9);
		assertArrayEquals(new double[] {0.9954, 0.009}, DefaultLayout.position("minimap"), 1e-9);
	}

	@Test
	void modulesOutsideTheLayoutStartOff() {
		assertFalse(new ExtraHudModules.Light().enabledByDefault());
		assertFalse(new FullbrightModule().enabledByDefault());
		assertNull(DefaultLayout.position("light"));
		assertEquals(23, DefaultLayout.hudCount());
		assertTrue(DefaultLayout.enabled("zoom") && DefaultLayout.enabled("waypoints") && DefaultLayout.enabled("pclientbadge"));
	}
}
