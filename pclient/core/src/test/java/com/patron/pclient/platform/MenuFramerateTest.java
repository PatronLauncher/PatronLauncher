package com.patron.pclient.platform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** Menülerde Minecraft'ın sabit 60 sınırı yerine oyuncunun sınırı, ekran yenileme hızını geçmeden. */
class MenuFramerateTest {
	@Test
	void unlimitedFollowsTheDisplay() {
		assertEquals(144, Hooks.menuFramerate(260, 144));
	}

	@Test
	void playersLimitWinsWhenLower() {
		assertEquals(120, Hooks.menuFramerate(120, 144));
	}

	@Test
	void neverAboveTheDisplay() {
		assertEquals(60, Hooks.menuFramerate(240, 60));
	}

	@Test
	void unknownDisplayUsesASafeCap() {
		assertEquals(144, Hooks.menuFramerate(260, 0));
	}

	@Test
	void lowPlayerLimitIsKept() {
		assertEquals(30, Hooks.menuFramerate(30, 144));
	}
}
