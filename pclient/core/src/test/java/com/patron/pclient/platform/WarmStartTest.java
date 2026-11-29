package com.patron.pclient.platform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Hazır bekleyen oyun: launcher "SHOW" diyene kadar gizli kalır; launcher kaybolursa kendini kapatır. */
class WarmStartTest {
	private FakeGame game;

	@BeforeEach
	void setUp() {
		game = FakeGame.install();
		WarmStart.begin(true);
	}

	@Test
	void showRevealsWindowAndEndsHidden() {
		assertTrue(WarmStart.hidden());
		WarmStart.handle("SHOW");
		assertFalse(WarmStart.hidden());
		assertEquals(Collections.singletonList("show"), game.calls);
	}

	@Test
	void showServerConnects() {
		WarmStart.readyMarker();
		WarmStart.handle("SHOW server play.example.net:25565");
		assertEquals(Arrays.asList("show", "connect play.example.net:25565"), game.calls);
	}

	@Test
	void showServerBeforeMenuConnectsOnceMenuIsReached() {
		WarmStart.handle("SHOW server play.example.net");
		assertEquals(Collections.singletonList("show"), game.calls);
		assertEquals(Hooks.READY_MARKER, WarmStart.readyMarker());
		WarmStart.connectPending();
		assertEquals(Arrays.asList("show", "connect play.example.net"), game.calls);
		WarmStart.connectPending();
		assertEquals(2, game.calls.size());
	}

	@Test
	void quitLineQuits() {
		WarmStart.handle("QUIT");
		assertTrue(game.calls.contains("quit"));
	}

	@Test
	void endOfInputWhileHiddenQuits() {
		WarmStart.endOfInput();
		assertEquals(Collections.singletonList("quit"), game.calls);
	}

	@Test
	void endOfInputAfterShowKeepsPlaying() {
		WarmStart.handle("SHOW");
		game.calls.clear();
		WarmStart.endOfInput();
		assertTrue(game.calls.isEmpty());
	}

	@Test
	void unknownLineIsIgnored() {
		WarmStart.handle("HELLO");
		assertTrue(game.calls.isEmpty());
		assertTrue(WarmStart.hidden());
	}

	@Test
	void coldStartIsNeverHidden() {
		WarmStart.begin(false);
		assertFalse(WarmStart.hidden());
		WarmStart.handle("SHOW");
		WarmStart.endOfInput();
		assertTrue(game.calls.isEmpty());
	}

	@Test
	void warmGameAnnouncesWarmReadyThenReadyAfterShow() {
		assertEquals(WarmStart.READY_MARKER, WarmStart.readyMarker());
		assertNull(WarmStart.readyMarker());
		WarmStart.handle("SHOW");
		assertEquals(Hooks.READY_MARKER, WarmStart.readyMarker());
		assertNull(WarmStart.readyMarker());
	}

	@Test
	void coldGameAnnouncesReadyOnce() {
		WarmStart.begin(false);
		assertEquals(Hooks.READY_MARKER, WarmStart.readyMarker());
		assertNull(WarmStart.readyMarker());
	}

	@Test
	void readerHandlesLinesThenEndOfInput() {
		WarmStart.read(new ByteArrayInputStream("SHOW\n".getBytes(StandardCharsets.UTF_8)));
		assertEquals(Collections.singletonList("show"), game.calls);
		assertFalse(WarmStart.hidden());
	}
}
