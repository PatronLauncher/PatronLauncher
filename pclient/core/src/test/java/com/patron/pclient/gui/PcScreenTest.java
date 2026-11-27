package com.patron.pclient.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.patron.pclient.platform.FakeGame;
import com.patron.pclient.platform.Gfx;
import com.patron.pclient.platform.Keys;
import com.patron.pclient.platform.Platform;
import com.patron.pclient.platform.RecordingGfx;
import com.patron.pclient.platform.ScreenRef;
import com.patron.pclient.platform.Screens;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

/** Çekirdek PcScreen: tıklama alanları, ESC sırası (önce menü, sonra ekran) ve yeniden boyutlandırma. */
public class PcScreenTest {
	public static final class FakeScreens implements Screens {
		int opened;

		@Override public void open(ScreenRef screen) { opened++; }
		@Override public ScreenRef current() { return null; }
		@Override public void close() {}
		@Override public ScreenRef vanilla(String which) { return null; }
		@Override public void playClick() {}
	}

	static final class OneButton extends PcScreen {
		int clicks, inits;

		OneButton() { super("title.modules", null); }

		@Override protected void init() { inits++; }

		@Override protected String dock() { return null; }

		@Override protected void draw(Gfx g, int mx, int my) {
			button(g, 10, 10, 60, 30, "OK", Style.PRIMARY, () -> clicks++);
		}

		void menu() { openMenu(5, 5, Arrays.asList(new MenuItem("user", "x", () -> {}, false))); }
	}

	private static FakeScreens install() {
		FakeGame game = FakeGame.install();
		FakeScreens screens = new FakeScreens();
		Platform.init(game, screens, null, RecordingGfx.FONTS, Platform.configDir());
		return screens;
	}

	@Test
	void clickRunsTheButtonOnlyInsideItsArea() {
		install();
		OneButton s = new OneButton();
		s.resize(640, 360);
		s.render(new RecordingGfx(), 0, 0);
		s.mouseClicked(20, 20, Keys.MOUSE_LEFT);
		assertEquals(1, s.clicks);
		s.render(new RecordingGfx(), 0, 0);
		s.mouseClicked(5, 5, Keys.MOUSE_LEFT);
		assertEquals(1, s.clicks);
	}

	@Test
	void escapeClosesTheMenuBeforeTheScreen() {
		FakeScreens screens = install();
		OneButton s = new OneButton();
		s.resize(640, 360);
		s.menu();
		s.keyPressed(Keys.ESCAPE, 0, 0);
		assertEquals(0, screens.opened);
		// İkinci ESC ekranı kapatır: üst ekran (burada yok, yani oyun) açılır.
		s.keyPressed(Keys.ESCAPE, 0, 0);
		assertEquals(1, screens.opened);
	}

	@Test
	void resizeSetsTheSizeAndInitsAgain() {
		install();
		OneButton s = new OneButton();
		s.resize(640, 360);
		s.resize(800, 600);
		assertEquals(800, s.width);
		assertEquals(600, s.height);
		assertEquals(2, s.inits);
	}
}
