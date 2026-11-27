package com.patron.pclient.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.patron.pclient.module.Category;
import com.patron.pclient.module.HudModule;
import com.patron.pclient.module.Module;
import com.patron.pclient.module.ModuleManager;
import com.patron.pclient.module.setting.SliderSetting;
import com.patron.pclient.platform.FakeGame;
import com.patron.pclient.platform.Gfx;
import com.patron.pclient.platform.Platform;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

/** PClient 1.2.0'ın yazdığı ayar dosyaları çekirdekte aynen okunur ve yazılır. */
class PClientConfigTest {
	static final class Fps extends HudModule {
		Fps() { super("fps", Category.HUD, "fps", true, 0.5, 0.5); }

		@Override protected void draw(Gfx g, boolean preview) {}
	}

	static final class Zoom extends Module {
		final SliderSetting factor = add(new SliderSetting("factor", "setting.zoomFactor", 3.0, 1.5, 10.0, 0.5, "%.1fx"));

		Zoom() { super("zoom", Category.VISUAL, "zoom", false); }
	}

	private static Path fixture() throws Exception {
		Path dir = Paths.get("build", "tmp", "config-fixture");
		Files.createDirectories(dir.resolve("pclient").resolve("profiles"));
		for (String f : new String[] { "pclient.json", "pclient/profiles/default.json" })
			try (InputStream in = PClientConfigTest.class.getResourceAsStream("/fixtures/pclient-1.2.0/" + f)) {
				assertNotNull(in, f);
				Files.copy(in, dir.resolve(f), StandardCopyOption.REPLACE_EXISTING);
			}
		return dir;
	}

	@Test
	void loadsPClient120FilesAndRoundTrips() throws Exception {
		Path dir = fixture();
		FakeGame game = FakeGame.install();
		Platform.init(game, null, null, null, dir);
		Fps fps = new Fps();
		Zoom zoom = new Zoom();
		ModuleManager.init(Arrays.<Module>asList(fps, zoom));
		PClientConfig.load();

		assertEquals("red", PClientConfig.get().accent);
		assertEquals("crimson", PClientConfig.get().menuTheme);
		assertTrue(fps.isEnabled());
		assertEquals(0.2440677966101695, fps.fx, 1e-12);
		assertEquals(0.09593023255813954, fps.fy, 1e-12);
		assertTrue(zoom.isEnabled());
		assertEquals(4.0, zoom.factor.get(), 1e-12);

		PClientConfig.save();
		JsonObject written = (JsonObject) new JsonParser().parse(new String(Files.readAllBytes(dir.resolve("pclient/profiles/default.json")), StandardCharsets.UTF_8));
		JsonObject fpsJson = written.getAsJsonObject("modules").getAsJsonObject("fps");
		assertEquals(0.2440677966101695, fpsJson.get("x").getAsDouble(), 1e-12);
		assertTrue(fpsJson.get("enabled").getAsBoolean());
		JsonObject root = (JsonObject) new JsonParser().parse(new String(Files.readAllBytes(dir.resolve("pclient.json")), StandardCharsets.UTF_8));
		assertEquals("crimson", root.get("menuTheme").getAsString());
		assertEquals("red", root.get("accent").getAsString());
	}

	/**
	 * PClient 1.2.0 tuşları oyunun (26.3, SDL) koduyla yazdı; çekirdeğin Keys değerleri aynı uzayda olmalı ki ayarlar,
	 * profiller ve paylaşılan kodlar dönüştürmeden aynı tuşu göstersin (sağ Shift = 229, U = 24).
	 */
	@Test
	void keysFromPClient120MeanTheSameKeys() throws Exception {
		Path dir = fixture();
		FakeGame game = FakeGame.install();
		Platform.init(game, null, null, null, dir);
		// Modül listesi JVM'de bir kez kurulur; bu test modül gerektirmez (diğer testin listesini bozmasın).
		PClientConfig.load();
		assertEquals(com.patron.pclient.platform.Keys.RIGHT_SHIFT, PClientConfig.get().menuKey);
		assertEquals(com.patron.pclient.platform.Keys.U, PClientConfig.get().friendsKey);
		assertEquals("Right Shift", com.patron.pclient.platform.Keys.name(PClientConfig.get().menuKey));
		// 1.2.0 atanmamış tuşu 0 olarak yazdı (oyunun UNKNOWN değeri).
		assertEquals(0, com.patron.pclient.platform.Keys.UNKNOWN);
	}

	@Test
	void profileCodeRoundTripsATurkishName() {
		FakeGame.install();
		JsonObject modules = new JsonObject();
		JsonObject fps = new JsonObject();
		fps.addProperty("enabled", true);
		modules.add("fps", fps);
		String code = ProfileCodes.encode("Şampiyon İğde", modules);
		assertTrue(code.startsWith(ProfileCodes.PREFIX));
		ProfileCodes.Decoded decoded = ProfileCodes.decode(code);
		assertNotNull(decoded);
		assertEquals("Şampiyon İğde", decoded.name());
	}
}
