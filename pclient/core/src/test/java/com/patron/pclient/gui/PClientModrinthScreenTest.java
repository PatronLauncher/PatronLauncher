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

	/** "Aktif olanlar": açık paketler türüne göre başlıklarla; elle eklenenler de görünür, kapalı olanlar görünmez. */
	@Test
	void activeViewGroupsWhatIsEnabledByKind() throws Exception {
		java.nio.file.Path packs = Platform.game().gameDir().resolve("resourcepacks");
		java.nio.file.Files.createDirectories(packs);
		for (String n : new String[] { "Acik.zip", "Kapali.zip" }) java.nio.file.Files.write(packs.resolve(n), new byte[0]);
		((FakeGame) Platform.game()).activePacks.add("file/Acik.zip");
		PClientModrinthScreen screen = new PClientModrinthScreen(null);
		screen.resize(800, 450);
		RecordingGfx g = new RecordingGfx();
		screen.render(g, 0, 0);
		click(screen, g, L.t("modrinth.tab.installed"));
		g = new RecordingGfx();
		screen.render(g, 0, 0);
		assertEquals(true, drew(g, "Kapali"), g.calls.toString());
		click(screen, g, L.t("modrinth.show.active"));
		g = new RecordingGfx();
		screen.render(g, 0, 0);
		assertEquals(true, drew(g, "Acik"));
		assertEquals(false, drew(g, "Kapali"));
		// Tür adı sekmede, filtre çipinde ve (yalnızca bu görünümde) grup başlığında yazar.
		int headers = 0;
		for (String c : g.calls) if (c.startsWith("text " + L.t("modrinth.show.resource") + " ")) headers++;
		assertEquals(3, headers);
	}

	private static boolean drew(RecordingGfx g, String text) {
		for (String c : g.calls) if (c.startsWith("text " + text + " ")) return true;
		return false;
	}

	private static void click(PcScreen s, RecordingGfx g, String text) {
		for (String c : g.calls) if (c.startsWith("text " + text + " ")) {
			String[] p = c.substring(("text " + text + " ").length()).split(" ");
			s.mouseClicked(Integer.parseInt(p[0]) + 1, Integer.parseInt(p[1]) + 1, com.patron.pclient.platform.Keys.MOUSE_LEFT);
			return;
		}
		throw new AssertionError(text + " çizilmedi: " + g.calls);
	}

	@Test
	void declinedPerformancePackModsCanBeDownloaded() {
		PClientModrinthScreen screen = new PClientModrinthScreen(null);
		assertEquals(L.t("modrinth.download"), screen.actionLabel(mod("sodium")));
		assertEquals(L.t("modrinth.download"), screen.actionLabel(mod("iris")));
	}
}
