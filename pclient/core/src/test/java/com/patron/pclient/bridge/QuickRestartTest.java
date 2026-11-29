package com.patron.pclient.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.patron.pclient.platform.FakeGame;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Hızlı yeniden başlatma: hedef launcher'a gider, oyun kapanır, açılışta oyuncu aynı yere döner. */
class QuickRestartTest {
	private FakeGame game;

	@BeforeEach
	void setUp() throws Exception {
		game = FakeGame.install();
		Files.deleteIfExists(resume());
		Files.deleteIfExists(game.gameDir().resolve("pclient").resolve("bridge.json"));
	}

	private Path resume() { return game.gameDir().resolve("pclient").resolve("resume.json"); }

	@Test
	void worldRestartTargetsTheWorld() throws Exception {
		assertEquals("{\"world\":\"New World\"}", QuickRestart.target("sp:New World").toString());
		assertEquals("{\"server\":\"play.example.net\"}", QuickRestart.target("mp:play.example.net").toString());
		game.worldKey = "sp:New World";
		try (FakeBridge bridge = new FakeBridge().on("/v1/restart", 200, "{\"ok\":true}")) {
			assertTrue(QuickRestart.restart());
			assertEquals("{\"world\":\"New World\"}", bridge.bodies.get("/v1/restart"));
		}
		assertEquals(java.util.Arrays.asList("disconnect", "quit"), game.calls);
	}

	@Test
	void titleScreenRestartHasNoTarget() throws Exception {
		assertEquals("{}", QuickRestart.target(null).toString());
		try (FakeBridge bridge = new FakeBridge().on("/v1/restart", 200, "{\"ok\":true}")) {
			assertTrue(QuickRestart.restart());
			assertEquals("{}", bridge.bodies.get("/v1/restart"));
		}
		assertEquals(java.util.Arrays.asList("quit"), game.calls);
	}

	@Test
	void restartWithoutBridgeQuitsOnly() {
		game.worldKey = "sp:New World";
		assertFalse(QuickRestart.restart());
		assertEquals(java.util.Arrays.asList("disconnect", "quit"), game.calls);
	}

	@Test
	void resumeOpensTheWorldOnce() throws Exception {
		Files.createDirectories(resume().getParent());
		Files.write(resume(), "{\"world\":\"New World\"}".getBytes(StandardCharsets.UTF_8));
		QuickRestart.resume(null);
		QuickRestart.resume(null);
		assertEquals(java.util.Arrays.asList("open New World"), game.calls);
		assertFalse(Files.exists(resume()));
	}

	@Test
	void resumeJoinsTheServer() throws Exception {
		Files.createDirectories(resume().getParent());
		Files.write(resume(), "{\"server\":\"play.example.net\"}".getBytes(StandardCharsets.UTF_8));
		QuickRestart.resume(null);
		assertEquals(java.util.Arrays.asList("connect play.example.net"), game.calls);
	}
}
