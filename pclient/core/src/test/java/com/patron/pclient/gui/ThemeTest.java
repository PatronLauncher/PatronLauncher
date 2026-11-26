package com.patron.pclient.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.patron.pclient.platform.FakeGame;
import com.patron.pclient.platform.RecordingGfx;
import org.junit.jupiter.api.Test;

/** Tema yardımcıları çekirdekte de aynı sonucu verir (6 piksellik test yazı tipiyle). */
class ThemeTest {
	@Test
	void ellipsizeKeepsShortTextAndCutsLongText() {
		FakeGame.install();
		assertEquals("abc", Theme.ellipsize("abc", 30));
		// "…" 6 px; 30 px'e "abcd…" sığar (4×6 + 6).
		assertEquals("abcd…", Theme.ellipsize("abcdefgh", 30));
	}

	@Test
	void pixelIconsDrawOnlyFillsInsideTheirBox() {
		FakeGame.install();
		RecordingGfx g = new RecordingGfx();
		PixelIcons.drawCentered(g, "chat", 50, 50, 1, 0xFFFFFFFF);
		assertFalse(g.calls.isEmpty());
		for (String call : g.calls) {
			assertTrue(call.startsWith("fill "), call);
			String[] p = call.split(" ");
			int x1 = Integer.parseInt(p[1]), y1 = Integer.parseInt(p[2]), x2 = Integer.parseInt(p[3]), y2 = Integer.parseInt(p[4]);
			assertTrue(x1 >= 42 && x2 <= 58 && y1 >= 42 && y2 <= 58, call);
		}
	}

	@Test
	void notchedCutsTheCorners() {
		FakeGame.install();
		RecordingGfx g = new RecordingGfx();
		Theme.notched(g, 0, 0, 20, 10, 2, 0xFF000000);
		assertTrue(g.calls.size() > 1, "notched = several fills, not one rectangle");
	}
}
