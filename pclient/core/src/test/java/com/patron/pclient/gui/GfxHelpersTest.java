package com.patron.pclient.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.patron.pclient.platform.RecordingGfx;
import org.junit.jupiter.api.Test;

class GfxHelpersTest {
	@Test
	void centeredTextIsShiftedByHalfItsWidth() {
		RecordingGfx g = new RecordingGfx();
		Draw.centeredText(g, "abcd", 100, 10, 0xFFFFFFFF, false);
		assertEquals(RecordingGfx.list("text abcd 88 10"), g.calls);
	}

	@Test
	void scaledTextWrapsTheTextInATransform() {
		RecordingGfx g = new RecordingGfx();
		Draw.scaledText(g, "x", 10, 20, 0.5f, -1, false);
		assertEquals(RecordingGfx.list("push", "translate 10.0 20.0", "scale 0.5 0.5", "text x 0 0", "pop"), g.calls);
	}
}
