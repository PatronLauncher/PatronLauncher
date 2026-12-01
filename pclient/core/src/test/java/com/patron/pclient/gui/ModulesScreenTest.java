package com.patron.pclient.gui;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.patron.pclient.L;
import com.patron.pclient.config.PClientConfig;
import com.patron.pclient.module.Category;
import com.patron.pclient.module.Module;
import com.patron.pclient.module.ModuleManager;
import com.patron.pclient.platform.FakeGame;
import com.patron.pclient.platform.FakeTextures;
import com.patron.pclient.platform.Keys;
import com.patron.pclient.platform.Platform;
import com.patron.pclient.platform.RecordingGfx;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Comparator;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** Modüller ekranı: karta tıklamak modülü açar/kapatır; ayar dosyası ekran kapanınca bir kez yazılır. */
class ModulesScreenTest {
	static final class Zoom extends Module {
		Zoom() { super("zoom", Category.VISUAL, "zoom", false); }
	}

	private static Path freshDir() throws IOException {
		Path dir = Paths.get("build", "tmp", "modules-screen");
		if (Files.exists(dir)) try (Stream<Path> s = Files.walk(dir)) {
			s.sorted(Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
		}
		Files.createDirectories(dir);
		return dir;
	}

	/** Kayıtlı "text <s> x y" çağrısının koordinatları. */
	private static int[] textAt(RecordingGfx g, String s) {
		for (String c : g.calls) {
			if (!c.startsWith("text " + s + " ")) continue;
			String[] p = c.substring(("text " + s + " ").length()).split(" ");
			return new int[] { Integer.parseInt(p[0]), Integer.parseInt(p[1]) };
		}
		return null;
	}

	@Test
	void clickingACardTogglesTheModuleAndSavesOnClose() throws Exception {
		Path dir = freshDir();
		FakeGame game = FakeGame.install();
		Platform.init(game, new PcScreenTest.FakeScreens(), new FakeTextures(), RecordingGfx.FONTS, dir);
		Zoom zoom = new Zoom();
		ModuleManager.init(Arrays.<Module>asList(zoom));
		PClientConfig.load();
		// Yakınlaştırma varsayılan profilde açıktır (DefaultLayout); tıklamanın açtığını görmek için kapalı başlar.
		zoom.setEnabled(false);

		ModulesScreen s = new ModulesScreen(ModulesScreen.Tab.MODULES);
		s.resize(640, 360);
		RecordingGfx g = new RecordingGfx();
		s.render(g, 0, 0);
		int[] name = textAt(g, L.t(zoom.nameKey()));
		assertNotNull(name, "zoom kartı çizilmedi");

		s.mouseClicked(name[0] + 4, name[1] + 2, Keys.MOUSE_LEFT);
		assertTrue(zoom.isEnabled());
		Path profile = dir.resolve("pclient/profiles/default.json");
		assertFalse(Files.exists(profile), "kart tıklaması hemen kaydetmemeli");

		s.removed();
		JsonObject written = (JsonObject) new JsonParser().parse(new String(Files.readAllBytes(profile), StandardCharsets.UTF_8));
		assertTrue(written.getAsJsonObject("modules").getAsJsonObject("zoom").get("enabled").getAsBoolean());
	}

	@Test
	void performanceTabOffersTheRecommendedSettings() throws Exception {
		FakeGame game = FakeGame.install();
		Platform.init(game, new PcScreenTest.FakeScreens(), new FakeTextures(), RecordingGfx.FONTS, freshDir());
		// Modül kaydetmez: ModuleManager.init yalnızca ilk çağrıda kaydeder, diğer testlerin modüllerini gölgelemesin.
		PClientConfig.load();
		java.lang.reflect.Field sub = ModulesScreen.class.getDeclaredField("sub");
		sub.setAccessible(true);
		Object old = sub.get(null);
		try {
			sub.set(null, Enum.valueOf((Class) sub.getType(), "PERFORMANCE"));
			ModulesScreen s = new ModulesScreen(ModulesScreen.Tab.SETTINGS);
			s.resize(640, 360);
			RecordingGfx g = new RecordingGfx();
			s.render(g, 0, 0);
			assertNotNull(textAt(g, L.t("settings.recommended")), g.calls.toString());
			// Satırın açıklaması çevrilmiş olmalı (anahtar adı görünmemeli).
			assertFalse(String.join(" ", g.calls).contains("settings.recommended.desc"), g.calls.toString());
			s.removed();
		} finally {
			sub.set(null, old);
		}
	}
}
