package com.patron.pclient.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.patron.pclient.module.HudModule;
import com.patron.pclient.module.ModuleManager;
import com.patron.pclient.modules.CoordinatesModule;
import com.patron.pclient.platform.FakeGame;
import com.patron.pclient.platform.Keys;
import com.patron.pclient.platform.Platform;
import com.patron.pclient.platform.RecordingGfx;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

/** HUD düzenleyicide öğenin köşesindeki kareyle boyutlandırma (ayarlara girmeden). */
class HudEditorResizeTest {
	@Test
	void draggingTheCornerHandleResizesAndUndoRestores() {
		Platform.init(FakeGame.install(), new PcScreenTest.FakeScreens(), null, RecordingGfx.FONTS, Platform.configDir());
		CoordinatesModule coords = new CoordinatesModule();
		ModuleManager.init(Arrays.asList(coords));
		HudModule m = coords;
		HudEditorScreen s = new HudEditorScreen(null);
		s.resize(640, 360);
		s.render(new RecordingGfx(), 0, 0);
		int x0 = m.x(640), y0 = m.y(360), w0 = m.scaledW(), h0 = m.scaledH();
		// Sol üstteki öğenin tutamacı sağ alt köşededir; fare öğenin üstüne, sonra tutamaca gelir.
		s.render(new RecordingGfx(), x0 + 2, y0 + 2);
		int hx = x0 + w0, hy = y0 + h0;
		s.render(new RecordingGfx(), hx, hy);
		assertTrue(s.mouseClicked(hx, hy, Keys.MOUSE_LEFT));
		s.mouseDragged(x0 + 2 * w0, y0 + 2 * h0, Keys.MOUSE_LEFT, 0, 0);
		s.mouseReleased(x0 + 2 * w0, y0 + 2 * h0, Keys.MOUSE_LEFT);
		assertEquals(2.0, m.scale.get(), 1e-9);
		assertEquals(x0, m.x(640), "sol üst köşe yerinde kalır");
		assertEquals(y0, m.y(360));

		s.keyPressed(Keys.Z, 0, Keys.MOD_CONTROL);
		assertEquals(1.0, m.scale.get(), 1e-9, "Ctrl+Z boyutu geri alır");
	}
}
