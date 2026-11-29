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

	private void writeResume(String target, String minecraft, long at) throws Exception {
		Files.createDirectories(resume().getParent());
		String json = "{" + target + ",\"minecraft\":\"" + minecraft + "\",\"at\":" + at + "}";
		Files.write(resume(), json.getBytes(StandardCharsets.UTF_8));
	}

	private static long now() { return System.currentTimeMillis() / 1000; }

	@Test
	void worldRestartTargetsTheWorld() throws Exception {
		assertEquals("{\"world\":\"New World\"}", QuickRestart.target("sp:New World").toString());
		assertEquals("{\"server\":\"play.example.net\"}", QuickRestart.target("mp:play.example.net").toString());
		game.worldKey = "sp:New World";
		try (FakeBridge bridge = new FakeBridge().on("/v1/restart", 200, "{\"ok\":true}")) {
			assertTrue(QuickRestart.restart());
			String body = bridge.bodies.get("/v1/restart");
			assertTrue(body.startsWith("{\"world\":\"New World\""), body);
			assertTrue(body.matches(".*\"pid\":[0-9]+.*"), body);
		}
		assertEquals(java.util.Arrays.asList("disconnect", "quit"), game.calls);
	}

	@Test
	void titleScreenRestartHasNoTarget() throws Exception {
		assertEquals("{}", QuickRestart.target(null).toString());
		try (FakeBridge bridge = new FakeBridge().on("/v1/restart", 200, "{\"ok\":true}")) {
			assertTrue(QuickRestart.restart());
			String body = bridge.bodies.get("/v1/restart");
			assertFalse(body.contains("world") || body.contains("server"), body);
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
		writeResume("\"world\":\"New World\"", "26.3", now());
		QuickRestart.resume(null);
		QuickRestart.resume(null);
		assertEquals(java.util.Arrays.asList("open New World"), game.calls);
		assertFalse(Files.exists(resume()));
	}

	@Test
	void resumeJoinsTheServer() throws Exception {
		writeResume("\"server\":\"play.example.net\"", "26.3", now());
		QuickRestart.resume(null);
		assertEquals(java.util.Arrays.asList("connect play.example.net"), game.calls);
	}

	@Test
	void staleResumeIsIgnored() throws Exception {
		writeResume("\"world\":\"New World\"", "26.3", now() - 3600);
		QuickRestart.resume(null);
		assertTrue(game.calls.isEmpty());
		assertFalse(Files.exists(resume()));
	}

	@Test
	void otherVersionResumeIsIgnored() throws Exception {
		writeResume("\"world\":\"New World\"", "1.21.11", now());
		QuickRestart.resume(null);
		assertTrue(game.calls.isEmpty());
		assertFalse(Files.exists(resume()));
	}
}
