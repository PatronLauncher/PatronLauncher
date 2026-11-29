package com.patron.pclient.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.patron.pclient.platform.FakeGame;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Oyun içi mod deposu launcher'daki listeyi ve bekleyen değişiklik sayısını okur. */
class ModStoreTest {
	private static final String LIST = "{\"mods\":[{\"id\":\"mOgUt4GM\",\"filename\":\"modmenu.jar\",\"enabled\":true,\"user_selected\":true}],\"pending\":1}";

	@BeforeEach
	void setUp() { FakeGame.install(); }

	@Test
	void refreshReadsModsAndPendingCount() throws Exception {
		try (FakeBridge bridge = new FakeBridge().on("/v1/mods", 200, LIST)) {
			ModStore.refresh().get();
			assertEquals(1, ModStore.pending());
			assertTrue(ModStore.installed("mOgUt4GM"));
			assertTrue(ModStore.enabled("mOgUt4GM"));
			assertFalse(ModStore.installed("other"));
			assertTrue(ModStore.reachable());
		}
	}

	@Test
	void installSendsProjectAndJava() throws Exception {
		try (FakeBridge bridge = new FakeBridge().on("/v1/mods/install", 200, LIST)) {
			ModStore.install("mOgUt4GM", null).get();
			String body = bridge.bodies.get("/v1/mods/install");
			assertTrue(body.contains("\"project\":\"mOgUt4GM\""), body);
			assertTrue(body.contains("\"java\":"), body);
			assertEquals(1, ModStore.pending());
		}
	}
}
