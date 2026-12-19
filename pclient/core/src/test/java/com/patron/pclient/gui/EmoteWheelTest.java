package com.patron.pclient.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class EmoteWheelTest {
	@Test
	void theMouseDirectionPicksTheTile() {
		assertEquals(0, EmoteWheelScreen.pick(0, -80, 3, -1), "ilk emote üsttedir");
		assertEquals(1, EmoteWheelScreen.pick(80, 30, 3, -1));
		assertEquals(2, EmoteWheelScreen.pick(-80, 30, 3, -1));
		for (int n = 1; n <= 8; n++) for (int i = 0; i < n; i++) {
			double a = EmoteWheelScreen.angle(i, n);
			assertEquals(i, EmoteWheelScreen.pick(Math.cos(a) * 90, Math.sin(a) * 90, n, -1));
		}
		assertEquals(2, EmoteWheelScreen.pick(3, 4, 3, 2), "ortada önceki seçim kalır");
		assertEquals(-1, EmoteWheelScreen.pick(0, 0, 3, -1));
	}
}
