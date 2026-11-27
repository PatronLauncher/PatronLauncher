package com.patron.pclient.platform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** GLFW kullanan sürüm katmanları (1.14–1.21) tuşları çekirdeğin SDL koduna bununla çevirir; ayarlar ortak kalır. */
class KeyCodesTest {
	@Test
	void lettersDigitsAndSpecialKeys() {
		assertEquals(Keys.A, KeyCodes.fromGlfw('A'));
		assertEquals(Keys.Z, KeyCodes.fromGlfw('Z'));
		assertEquals(30, KeyCodes.fromGlfw('1'));
		assertEquals(39, KeyCodes.fromGlfw('0'));
		assertEquals(Keys.ESCAPE, KeyCodes.fromGlfw(256));
		assertEquals(Keys.ENTER, KeyCodes.fromGlfw(257));
		assertEquals(Keys.BACKSPACE, KeyCodes.fromGlfw(259));
		assertEquals(Keys.RIGHT, KeyCodes.fromGlfw(262));
		assertEquals(Keys.LEFT, KeyCodes.fromGlfw(263));
		assertEquals(Keys.DOWN, KeyCodes.fromGlfw(264));
		assertEquals(Keys.UP, KeyCodes.fromGlfw(265));
		assertEquals(Keys.RIGHT_SHIFT, KeyCodes.fromGlfw(344));
		assertEquals(Keys.F1, KeyCodes.fromGlfw(290));
		assertEquals(Keys.F12, KeyCodes.fromGlfw(301));
		assertEquals(Keys.UNKNOWN, KeyCodes.fromGlfw(999));
		assertEquals(Keys.UNKNOWN, KeyCodes.fromGlfw(-1));
	}

	@Test
	void everyKnownKeyRoundTrips() {
		int known = 0;
		for (int glfw = 0; glfw < 400; glfw++) {
			int sdl = KeyCodes.fromGlfw(glfw);
			if (sdl == Keys.UNKNOWN) continue;
			known++;
			assertEquals(glfw, KeyCodes.toGlfw(sdl), "GLFW " + glfw);
		}
		assertEquals(-1, KeyCodes.toGlfw(Keys.UNKNOWN));
		// Harfler, rakamlar, noktalama, F1–F24, tuş takımı, gezinme ve değiştiriciler.
		assertEquals(118, known);
	}

	@Test
	void mouseButtons() {
		assertEquals(Keys.MOUSE_LEFT, KeyCodes.mouseFromGlfw(0));
		assertEquals(Keys.MOUSE_RIGHT, KeyCodes.mouseFromGlfw(1));
		assertEquals(Keys.MOUSE_MIDDLE, KeyCodes.mouseFromGlfw(2));
		assertEquals(0, KeyCodes.mouseToGlfw(Keys.MOUSE_LEFT));
		assertEquals(1, KeyCodes.mouseToGlfw(Keys.MOUSE_RIGHT));
	}
}
