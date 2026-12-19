package com.patron.pclient.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.patron.pclient.PClientCore;
import com.patron.pclient.module.Module;
import com.patron.pclient.modules.CosmeticsModule;
import com.patron.pclient.modules.SoonModule;
import com.patron.pclient.platform.FakeGame;
import com.patron.pclient.platform.FakeTextures;
import com.patron.pclient.platform.Gfx;
import com.patron.pclient.platform.Keys;
import com.patron.pclient.platform.Platform;
import com.patron.pclient.platform.RecordingGfx;
import com.patron.pclient.platform.ScreenRef;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Alt çubuk: yalnızca PClientCore.init çağrılmışken (sürüm katmanından ek kayıt olmadan) her düğme bir ekran açar. */
class NavTest {
	private static final class Plain extends PcScreen {
		Plain() { super("title.modules", null); }

		@Override protected void draw(Gfx g, int mx, int my) {}
	}

	private static final class Vanilla implements ScreenRef {}

	private static final class Screens extends PcScreenTest.FakeScreens {
		@Override public ScreenRef vanilla(String which) { return new Vanilla(); }
	}

	/** Çubuğun bulunduğu satır boyunca tıklar; açılan ekran türlerini döner. */
	private static Set<String> clickDock(boolean inWorld) {
		FakeGame game = FakeGame.install();
		game.inWorld = inWorld;
		Screens screens = new Screens();
		Platform.init(game, screens, new FakeTextures(), RecordingGfx.FONTS, Paths.get("build", "test-nav"));
		PClientCore.init(Arrays.<Module>asList(new SoonModule("schematics", "house", true), new SoonModule("replay", "rewind", false),
			new CosmeticsModule()));
		Plain s = new Plain();
		s.resize(640, 360);
		Set<String> opened = new LinkedHashSet<>();
		for (int x = 0; x < 640; x += 13) {
			screens.last = null;
			s.render(new RecordingGfx(), 0, 0);
			boolean hit = s.mouseClicked(x, 360 - 22, Keys.MOUSE_LEFT);
			assertEquals(hit, screens.last != null, "x=" + x + ": tıklanan düğme ekran açmadı");
			if (screens.last != null) opened.add(screens.last.getClass().getSimpleName());
		}
		return opened;
	}

	@Test
	void everyDockButtonOpensItsScreenInTheMenu() {
		assertEquals(new LinkedHashSet<>(Arrays.asList("PClientTitleScreen", "HudEditorScreen", "PClientMusicScreen", "PClientThemesScreen",
			"PClientModsScreen", "PClientModrinthScreen", "ComingSoonScreen", "Vanilla", "ModulesScreen")), clickDock(false));
	}

	@Test
	void everyDockButtonOpensItsScreenInTheGame() {
		Set<String> opened = clickDock(true);
		assertTrue(opened.containsAll(Arrays.asList("PClientHomeScreen", "ModulesScreen", "HudEditorScreen", "PClientFriendsScreen", "WardrobeScreen")), opened.toString());
	}
}
