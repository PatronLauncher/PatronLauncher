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
	public static class FakeScreens implements Screens {
		int opened;
		ScreenRef last;

		@Override public void open(ScreenRef screen) {
			opened++;
			last = screen;
		}
		@Override public ScreenRef current() { return last; }
		@Override public void close() {}
		@Override public ScreenRef vanilla(String which) { return null; }
		@Override public void playClick() {}
	}

	static class OneButton extends PcScreen {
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

	/** Ana menü gibi ESC ile kapanmayan ekran ESC'yi tüketir; sürüm katmanı onu vanilla'ya (kapat → yeniden kur) iletmez. */
	@Test
	void escapeOnAScreenThatStaysOpenIsConsumed() {
		FakeScreens screens = install();
		PcScreen title = new OneButton() {
			@Override protected boolean shouldCloseOnEsc() { return false; }
		};
		title.resize(640, 360);
		assertEquals(true, title.keyPressed(Keys.ESCAPE, 0, 0));
		assertEquals(0, screens.opened);
	}

	/** Arkadaş tuşu (U) PClient menülerinde de mesajları açar; metin kutusuna yazarken harf olarak kalır. */
	@Test
	void friendsKeyOpensMessagesUnlessTyping() {
		FakeScreens screens = install();
		com.patron.pclient.config.PClientConfig.get().friendsKey = Keys.U;
		OneButton s = new OneButton();
		s.resize(640, 360);
		s.keyPressed(Keys.U, 0, 0);
		assertEquals(PClientFriendsScreen.class, screens.last.getClass());

		final PcTextField field = new PcTextField(16, "");
		PcScreen typing = new OneButton() {
			@Override protected void init() { focus(field); }
		};
		typing.resize(640, 360);
		screens.last = null;
		typing.keyPressed(Keys.U, 0, 0);
		assertEquals(null, screens.last);
	}

	/** 1.8.9/1.12.2 tuşu ve karakteri birlikte verir: noktalama ve AltGr karakterleri de kutuya yazılır. */
	@Test
	void keyTypedWritesPunctuationIntoTheFocusedField() {
		FakeGame game = FakeGame.install();
		Platform.init(game, new FakeScreens(), null, RecordingGfx.FONTS, Platform.configDir());
		final PcTextField field = new PcTextField(32, "");
		PcScreen s = new OneButton() {
			@Override protected void init() { focus(field); }
		};
		s.resize(640, 360);
		// SDL kodları: a 4, nokta 55, tire 45 (Shift ile _), bölü 56, boşluk 44, q 20.
		s.keyTyped('a', 4, 0, 0);
		s.keyTyped('.', 55, 0, 0);
		s.keyTyped('_', 45, 0, Keys.MOD_SHIFT);
		s.keyTyped('/', 56, 0, 0);
		s.keyTyped(' ', 44, 0, 0);
		s.keyTyped('@', 20, 0, Keys.MOD_CONTROL | Keys.MOD_ALT);
		assertEquals("a._/ @", field.value());
		// Ctrl kısayolu harf yazmaz; Shift tek başına karakter üretmez.
		s.keyTyped((char) 3, Keys.C, 0, Keys.MOD_CONTROL);
		s.keyTyped((char) 0, Keys.RIGHT_SHIFT, 0, Keys.MOD_SHIFT);
		assertEquals("a._/ @", field.value());
		assertEquals("a._/ @", game.clipboard);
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
