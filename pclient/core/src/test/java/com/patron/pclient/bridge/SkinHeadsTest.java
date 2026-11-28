package com.patron.pclient.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.patron.pclient.gui.SkinHeads;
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

/** Skin kafası köprüden bir kez istenir; skin yoksa kişi simgesi çizilir. */
class SkinHeadsTest {
	private static void install() {
		Platform.init(new FakeGame(), null, new FakeTextures(), RecordingGfx.FONTS, Paths.get("build", "test-config"));
	}

	private static Accounts.Entry entry(String id) {
		return new Accounts.Entry(id, "Steve", UUID.randomUUID(), false, false);
	}

	@Test
	void failedSkinIsNotRequestedAgain() throws Exception {
		install();
		try (FakeBridge bridge = new FakeBridge().on("/v1/skin", 200, "{\"png\":null}")) {
			Accounts.Entry e = entry("x1");
			RecordingGfx g = new RecordingGfx();
			SkinHeads.draw(g, e, 0, 0, 16);
			FakeBridge.await(() -> bridge.hits("/v1/skin") == 1);
			Thread.sleep(100);
			SkinHeads.draw(g, e, 0, 0, 16);
			SkinHeads.draw(g, e, 0, 0, 16);
			Thread.sleep(100);
			assertEquals(1, bridge.hits("/v1/skin"));
			assertEquals("{\"id\":\"x1\"}", bridge.bodies.get("/v1/skin"));
			assertFalse(g.calls.stream().anyMatch(c -> c.startsWith("blit")), g.calls.toString());
			assertFalse(g.calls.isEmpty());
		}
	}

	@Test
	void loadedSkinDrawsFaceAndHat() throws Exception {
		install();
		ByteArrayOutputStream png = new ByteArrayOutputStream();
		ImageIO.write(new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB), "png", png);
		String reply = "{\"png\":\"" + Base64.getEncoder().encodeToString(png.toByteArray()) + "\"}";
		try (FakeBridge bridge = new FakeBridge().on("/v1/skin", 200, reply)) {
			Accounts.Entry e = entry("x2");
			RecordingGfx g = new RecordingGfx();
			SkinHeads.draw(g, e, 4, 6, 16);
			FakeBridge.await(() -> {
				RecordingGfx probe = new RecordingGfx();
				SkinHeads.draw(probe, e, 4, 6, 16);
				return probe.calls.stream().anyMatch(c -> c.startsWith("blit"));
			});
			RecordingGfx after = new RecordingGfx();
			SkinHeads.draw(after, e, 4, 6, 16);
			assertEquals(2, after.calls.stream().filter(c -> c.startsWith("blit 4 6 16 16")).count(), after.calls.toString());
			assertTrue(bridge.hits("/v1/skin") == 1);
		}
	}
}
