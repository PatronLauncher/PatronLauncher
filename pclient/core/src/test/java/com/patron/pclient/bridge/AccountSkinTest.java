package com.patron.pclient.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.patron.pclient.gui.AccountSkin;
import com.patron.pclient.platform.FakeGame;
import com.patron.pclient.platform.FakeTextures;
import com.patron.pclient.platform.Platform;
import com.patron.pclient.platform.RecordingGfx;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.Paths;
import java.util.Base64;
import java.util.UUID;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

/** 3D modelin skini: launcher'dan oyundaki hesap için istenir; hesap değişince yenisi alınır. */
class AccountSkinTest {
	private static FakeGame game() {
		FakeGame game = FakeGame.install();
		game.uuid = UUID.randomUUID();
		Platform.init(game, null, new FakeTextures(), RecordingGfx.FONTS, Paths.get("build", "test-config"));
		return game;
	}

	private static String png(int w, int h) throws Exception {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		ImageIO.write(new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB), "png", out);
		return Base64.getEncoder().encodeToString(out.toByteArray());
	}

	@Test
	void theAccountsSkinIsAskedOnceAndConvertedToTheModernLayout() throws Exception {
		FakeGame game = game();
		try (FakeBridge bridge = new FakeBridge().on("/v1/skin", 200, "{\"png\":\"" + png(64, 32) + "\",\"slim\":true}")) {
			assertNull(AccountSkin.current());
			FakeBridge.await(() -> AccountSkin.current() != null);
			AccountSkin.Skin skin = AccountSkin.current();
			assertNotNull(skin);
			assertTrue(skin.slim);
			assertEquals(64, skin.texture.height());
			assertTrue(bridge.bodies.get("/v1/skin").contains(game.uuid.toString()));
			assertTrue(bridge.bodies.get("/v1/skin").contains("\"Player\""));
			assertEquals(1, bridge.hits("/v1/skin"));
			// Başka hesaba geçilince eski skin gösterilmez, yenisi istenir.
			game.uuid = UUID.randomUUID();
			assertNull(AccountSkin.current());
			FakeBridge.await(() -> AccountSkin.current() != null);
			assertEquals(2, bridge.hits("/v1/skin"));
		}
	}

	@Test
	void anAccountWithoutASkinKeepsTheDefaultAndIsNotAskedAgain() throws Exception {
		game();
		try (FakeBridge bridge = new FakeBridge().on("/v1/skin", 200, "{\"png\":null,\"slim\":false}")) {
			assertNull(AccountSkin.current());
			FakeBridge.await(() -> bridge.hits("/v1/skin") > 0);
			Thread.sleep(200);
			assertNull(AccountSkin.current());
			assertEquals(1, bridge.hits("/v1/skin"));
		}
	}
}
