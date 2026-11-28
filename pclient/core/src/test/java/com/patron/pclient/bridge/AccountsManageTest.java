package com.patron.pclient.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.patron.pclient.platform.FakeGame;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Hesap yönetimi köprü üzerinden launcher'a gider; yanıt listesi oyundaki listeyi günceller. */
class AccountsManageTest {
	private static final String U = "00000000-0000-3000-8000-00000000000";

	private static String account(String id, String name, String kind, String hidden) {
		return "{\"id\":\"" + id + "\",\"name\":\"" + name + "\",\"uuid\":\"" + U + id.charAt(0) + "\",\"kind\":\"" + kind + "\""
			+ (hidden == null ? "" : ",\"hidden\":" + hidden) + "}";
	}

	private static final String LIST = "{\"accounts\":[" + account("a", "Alpha", "Local", "false") + ","
		+ account("b", "Bravo", "Microsoft", "true") + "],\"selected\":\"a\"}";

	@BeforeEach
	void setUp() { FakeGame.install(); }

	@Test
	void removePostsIdAndReadsReply() throws Exception {
		try (FakeBridge bridge = new FakeBridge().on("/v1/accounts/remove", 200, LIST)) {
			Accounts.remove("c");
			FakeBridge.await(() -> !Accounts.busy() && Accounts.list().size() == 2);
			assertEquals("{\"id\":\"c\"}", bridge.bodies.get("/v1/accounts/remove"));
			assertEquals(2, Accounts.list().size());
			assertTrue(Accounts.list().get(1).hidden());
			assertEquals("a", Accounts.selectedId());
			assertEquals(1, Accounts.localCount());
		}
	}

	@Test
	void moveSendsTheFullListIndex() throws Exception {
		try (FakeBridge bridge = new FakeBridge().on("/v1/accounts/move", 200, LIST)) {
			Accounts.move("b", 0);
			FakeBridge.await(() -> bridge.bodies.containsKey("/v1/accounts/move") && !Accounts.busy());
			assertEquals("{\"id\":\"b\",\"to\":0}", bridge.bodies.get("/v1/accounts/move"));
		}
	}

	@Test
	void hiddenAndSortReachTheLauncher() throws Exception {
		try (FakeBridge bridge = new FakeBridge().on("/v1/accounts/hidden", 200, LIST).on("/v1/accounts/sort", 200, LIST)) {
			Accounts.setHidden("b", true);
			FakeBridge.await(() -> bridge.bodies.containsKey("/v1/accounts/hidden") && !Accounts.busy());
			assertEquals("{\"id\":\"b\",\"hidden\":true}", bridge.bodies.get("/v1/accounts/hidden"));
			Accounts.sort();
			FakeBridge.await(() -> bridge.hits("/v1/accounts/sort") == 1 && !Accounts.busy());
			assertEquals(1, bridge.hits("/v1/accounts/sort"));
		}
	}

	@Test
	void missingHiddenFieldMeansVisible() throws Exception {
		String old = "{\"accounts\":[" + account("a", "Alpha", "Local", null) + "],\"selected\":\"a\"}";
		try (FakeBridge bridge = new FakeBridge().on("/v1/accounts", 200, old)) {
			Accounts.refresh();
			FakeBridge.await(() -> Accounts.list().size() == 1);
			assertFalse(Accounts.list().get(0).hidden());
		}
	}

	@Test
	void limitErrorIsShown() throws Exception {
		String refusal = "{\"error\":\"Hesap sınırına ulaştın (20). Kullanmadıklarını sil.\"}";
		try (FakeBridge bridge = new FakeBridge().on("/v1/accounts/local", 400, refusal)) {
			Accounts.addLocal("P21");
			FakeBridge.await(() -> Accounts.error() != null);
			assertNotNull(Accounts.error());
			assertTrue(Accounts.error().contains("20"), Accounts.error());
			assertFalse(Accounts.busy());
		}
	}
}
