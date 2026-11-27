package com.patron.pclient.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import com.patron.pclient.L;
import com.patron.pclient.platform.FakeGame;
import com.patron.pclient.platform.FakeTextures;
import com.patron.pclient.platform.Keys;
import com.patron.pclient.platform.NewWorld;
import com.patron.pclient.platform.Platform;
import com.patron.pclient.platform.RecordingGfx;
import java.nio.file.Paths;
import org.junit.jupiter.api.Test;

/** Yeni dünya formu: yazılan ad ve tohum, seçilen mod ve hile ayarı Game.createWorld'e olduğu gibi gider. */
class CreateWorldTest {
	private static FakeGame install() {
		FakeGame game = FakeGame.install();
		Platform.init(game, new PcScreenTest.FakeScreens(), new FakeTextures(), RecordingGfx.FONTS, Paths.get("build", "test-config"));
		return game;
	}

	private static void type(PcScreen s, String text) {
		for (int i = 0; i < text.length(); i++) s.charTyped(text.charAt(i), 0);
	}

	/** Düz (tek parça) çizilen metnin konumu; en son çizilen eşleşme. */
	private static int[] textAt(RecordingGfx g, String s) {
		int[] at = null;
		for (String c : g.calls) {
			if (!c.startsWith("text " + s + " ")) continue;
			String[] p = c.substring(("text " + s + " ").length()).split(" ");
			if (p.length != 2 || !p[0].matches("-?\\d+")) continue; // daha uzun bir metnin başı
			at = new int[] { Integer.parseInt(p[0]), Integer.parseInt(p[1]) };
		}
		return at;
	}

	private static void clickText(PcScreen s, String text, boolean spaced) {
		RecordingGfx g = new RecordingGfx();
		s.render(g, 0, 0);
		int[] at = spaced ? g.spacedAt(text) : textAt(g, text);
		assertNotNull(at, text + " çizilmedi");
		s.mouseClicked(at[0] + 1, at[1] + 2, Keys.MOUSE_LEFT);
	}

	@Test
	void createSendsTheTypedName() {
		FakeGame game = install();
		PClientCreateWorldScreen s = new PClientCreateWorldScreen(null);
		s.resize(640, 360);
		type(s, "Şehir 2");
		clickText(s, L.up("create.create"), true);

		NewWorld w = game.createdWorld;
		assertNotNull(w, "createWorld çağrılmadı");
		assertEquals("Şehir 2", w.name);
		assertEquals("", w.seed);
		assertEquals("survival", w.mode);
		assertEquals("normal", w.difficulty);
		assertEquals("normal", w.type);
		assertFalse(w.cheats);
	}

	@Test
	void seedAndCreativeModeAreSent() {
		FakeGame game = install();
		PClientCreateWorldScreen s = new PClientCreateWorldScreen(null);
		s.resize(640, 360);
		clickText(s, L.t("create.seedHint"), false);
		type(s, "12345");
		// Mod satırı iki kez tıklanır: hayatta kalma → zor mod → yaratıcı.
		clickText(s, game.gameModeName("survival"), false);
		clickText(s, L.t("worlds.hardcore"), false);
		clickText(s, L.up("create.create"), true);

		NewWorld w = game.createdWorld;
		assertNotNull(w, "createWorld çağrılmadı");
		assertEquals("12345", w.seed);
		assertEquals("creative", w.mode);
	}
}
