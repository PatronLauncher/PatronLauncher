package com.patron.pclient.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.patron.pclient.L;
import com.patron.pclient.bridge.Modrinth;
import com.patron.pclient.platform.FakeGame;
import com.patron.pclient.platform.FakeTextures;
import com.patron.pclient.platform.Platform;
import com.patron.pclient.platform.RecordingGfx;
import com.patron.pclient.util.Lists;
import java.nio.file.Paths;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Modlar sekmesi PClient'ta zaten olan modları ve performans paketini indirmeye sunmaz. */
class PClientModrinthScreenTest {
	@BeforeEach
	void setUp() {
		FakeGame game = FakeGame.install();
		Platform.init(game, new PcScreenTest.FakeScreens(), new FakeTextures(), RecordingGfx.FONTS, Paths.get("build", "test-config"));
	}

	private static Modrinth.Hit mod(String slug) {
		return new Modrinth.Hit("id-" + slug, slug, "author", "", "", 1, 1, Lists.of(), Modrinth.Kind.MOD, slug);
	}

	@Test
	void modsTabMarksZoomifyAsPClientZoom() {
		((FakeGame) Platform.game()).loadedMods.add("sodium");
		PClientModrinthScreen screen = new PClientModrinthScreen(null);
		assertEquals(L.t("mods.openModule"), screen.actionLabel(mod("zoomify")));
		assertEquals(L.t("mods.performancePack"), screen.actionLabel(mod("sodium")));
		assertEquals(L.t("modrinth.download"), screen.actionLabel(mod("appleskin")));
	}

	@Test
	void declinedPerformancePackModsCanBeDownloaded() {
		PClientModrinthScreen screen = new PClientModrinthScreen(null);
		assertEquals(L.t("modrinth.download"), screen.actionLabel(mod("sodium")));
		assertEquals(L.t("modrinth.download"), screen.actionLabel(mod("iris")));
	}
}
