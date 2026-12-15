package com.patron.pclient.modules;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.patron.pclient.config.PClientConfig;
import com.patron.pclient.gui.PcScreenTest;
import com.patron.pclient.module.Module;
import com.patron.pclient.module.ModuleManager;
import com.patron.pclient.platform.FakeGame;
import com.patron.pclient.platform.FakePlayer;
import com.patron.pclient.platform.FakeTextures;
import com.patron.pclient.platform.ItemInfo;
import com.patron.pclient.platform.Platform;
import com.patron.pclient.platform.RecordingGfx;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Comparator;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** HUD modülleri oyunun durumunu PlayerView'dan okur; metinler bugünkü biçimle aynıdır. */
class HudModulesTest {
	private static FakeGame install(String dirName) throws IOException {
		Path dir = Paths.get("build", "tmp", dirName);
		if (Files.exists(dir)) try (Stream<Path> s = Files.walk(dir)) {
			s.sorted(Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
		}
		Files.createDirectories(dir);
		FakeGame game = FakeGame.install();
		Platform.init(game, new PcScreenTest.FakeScreens(), new FakeTextures(), RecordingGfx.FONTS, dir);
		return game;
	}

	private static boolean drew(RecordingGfx g, String text) {
		for (String c : g.calls) if (c.startsWith("text " + text + " ")) return true;
		return false;
	}

	@Test
	void coordinatesShowTheBlockPositionAndFacing() throws IOException {
		FakeGame game = install("hud-coords");
		game.inWorld = true;
		game.player = new FakePlayer(10.4, 64, -3.6);
		CoordinatesModule m = new CoordinatesModule();
		m.biome.set(false);
		RecordingGfx g = new RecordingGfx();
		m.render(g, false);
		assertTrue(drew(g, "X: 10"), g.calls.toString());
		assertTrue(drew(g, "Y: 64"));
		assertTrue(drew(g, "Z: -4"));
		assertTrue(drew(g, "Facing: North (-Z)"));
	}

	@Test
	void speedIsSmoothedAndRoundedToTwoDecimals() throws IOException {
		FakeGame game = install("hud-speed");
		game.inWorld = true;
		FakePlayer p = new FakePlayer(0, 64, 0);
		game.player = p;
		SpeedModule m = new SpeedModule();
		m.tick();
		p.x = 0.3;
		p.z = 0.4;
		m.tick();
		RecordingGfx g = new RecordingGfx();
		m.render(g, false);
		// 0,5 blok/tik = 10 blok/s; yarı yarıya yumuşatma: 5,00.
		assertTrue(drew(g, "5.00 blocks/s"), g.calls.toString());
	}

	@Test
	void toggleSprintSettingsSurviveSaveAndLoad() throws IOException {
		install("hud-sprint");
		ToggleSprintModule m = new ToggleSprintModule();
		ModuleManager.init(Arrays.<Module>asList(m));
		PClientConfig.load();
		m.setEnabled(true);
		m.toggleSneak.set(true);
		PClientConfig.save();
		m.setEnabled(false);
		m.toggleSneak.set(false);
		assertFalse(m.isEnabled());
		PClientConfig.load();
		assertTrue(m.isEnabled());
		assertTrue(m.toggleSneak.on());
	}

	private static ItemInfo item(String name, int durability) { return new ItemInfo(name, false, true, durability, 0, 1, name); }

	/** 1.8.9 ve 1.12.2'de netherit yoktur: HUD düzenleyicisindeki önizleme oyunu çökertiyordu. */
	@Test
	void armorPreviewUsesADiamondSwordWhereNetheriteDoesNotExist() throws IOException {
		FakeGame game = install("hud-armor");
		game.inWorld = true;
		game.items.put("minecraft:diamond_sword", item("sword", 1561));
		game.items.put("minecraft:diamond_helmet", item("helmet", 363));
		RecordingGfx g = new RecordingGfx();
		new ArmorModule().render(g, true);
		assertTrue(drew(g, "1561"), g.calls.toString());
		assertTrue(drew(g, "363"));
	}
}
