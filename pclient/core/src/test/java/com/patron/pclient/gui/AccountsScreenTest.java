package com.patron.pclient.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.patron.pclient.bridge.Accounts;
import com.patron.pclient.platform.FakeGame;
import com.patron.pclient.platform.FakeTextures;
import com.patron.pclient.platform.Platform;
import com.patron.pclient.platform.RecordingGfx;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Hesap yönetimi: sekmeler/arama, taşıma tam listede olur, oyundaki hesap silinemez, menüde gizliler görünmez. */
class AccountsScreenTest {
	private static final Accounts.Entry A = new Accounts.Entry("a", "Alpha", UUID.randomUUID(), false, false);
	private static final Accounts.Entry B = new Accounts.Entry("b", "bravo", UUID.randomUUID(), true, true);
	private static final Accounts.Entry C = new Accounts.Entry("c", "Charlie", UUID.randomUUID(), false, false);
	private static final List<Accounts.Entry> ALL = Arrays.asList(A, B, C);

	/** Çağrıları kaydeden sahte hesap deposu. */
	static final class FakeStore implements PClientAccountsScreen.Store {
		final List<String> calls = new ArrayList<>();
		List<Accounts.Entry> list = ALL;
		@Override public List<Accounts.Entry> list() { return list; }
		@Override public boolean busy() { return false; }
		@Override public String error() { return null; }
		@Override public int localCount() { return 2; }
		@Override public void refresh() {}
		@Override public void move(String id, int to) { calls.add("move " + id + " " + to); }
		@Override public void setHidden(String id, boolean hidden) { calls.add("hidden " + id + " " + hidden); }
		@Override public void remove(String id) { calls.add("remove " + id); }
		@Override public void sort() { calls.add("sort"); }
		@Override public void select(String id) { calls.add("select " + id); }
	}

	private FakeStore store;
	private FakeGame game;

	@BeforeEach
	void setUp() {
		game = FakeGame.install();
		Platform.init(game, new PcScreenTest.FakeScreens(), new FakeTextures(), RecordingGfx.FONTS, Paths.get("build", "test-config"));
		store = new FakeStore();
		PClientAccountsScreen.store = store;
	}

	private static List<String> names(List<Accounts.Entry> l) { return l.stream().map(Accounts.Entry::name).collect(Collectors.toList()); }

	@Test
	void tabsAndSearchFilterTheList() {
		assertEquals(Arrays.asList("Alpha", "Charlie"), names(PClientAccountsScreen.visible(ALL, PClientAccountsScreen.Tab.ALL, "")));
		assertEquals(Arrays.asList("bravo"), names(PClientAccountsScreen.visible(ALL, PClientAccountsScreen.Tab.HIDDEN, "")));
		assertEquals(Arrays.asList(), names(PClientAccountsScreen.visible(ALL, PClientAccountsScreen.Tab.MICROSOFT, "")));
		assertEquals(Arrays.asList("Alpha", "Charlie"), names(PClientAccountsScreen.visible(ALL, PClientAccountsScreen.Tab.LOCAL, "")));
		assertEquals(Arrays.asList("Charlie"), names(PClientAccountsScreen.visible(ALL, PClientAccountsScreen.Tab.ALL, "CHAR")));
	}

	@Test
	void moveUsesTheFullListIndex() {
		PClientAccountsScreen s = new PClientAccountsScreen(null);
		// Görünen liste [Alpha, Charlie] (bravo gizli): Charlie yukarı → Alpha'nın tam listedeki yeri (0).
		s.moveUp(C);
		s.moveDown(A);
		assertEquals(Arrays.asList("move c 0", "move a 2"), store.calls);
	}

	@Test
	void firstAndLastInTheViewDoNotMove() {
		PClientAccountsScreen s = new PClientAccountsScreen(null);
		s.moveUp(A);
		s.moveDown(C);
		assertTrue(store.calls.isEmpty(), store.calls.toString());
	}

	@Test
	void selectedAccountCannotBeRemoved() {
		game.uuid = A.uuid();
		PClientAccountsScreen s = new PClientAccountsScreen(null);
		assertEquals(false, s.canRemove(A));
		assertEquals(true, s.canRemove(C));
	}

	/** RecordingGfx'teki "text <metin> x y" kaydının konumu. */
	private static int[] textAt(RecordingGfx g, String text) {
		for (String c : g.calls) {
			if (!c.startsWith("text " + text + " ")) continue;
			String[] p = c.substring(("text " + text + " ").length()).split(" ");
			if (p.length == 2) return new int[] { (int) Double.parseDouble(p[0]), (int) Double.parseDouble(p[1]) };
		}
		return null;
	}

	@Test
	void rowsScrolledUnderTheTabsDoNotTakeClicks() {
		List<Accounts.Entry> many = new ArrayList<>();
		for (int i = 0; i < 16; i++) many.add(new Accounts.Entry("x" + i, "Player" + i, UUID.randomUUID(), false, false));
		many.add(new Accounts.Entry("h", "Ghost", UUID.randomUUID(), false, true));
		store.list = many;
		PClientAccountsScreen s = new PClientAccountsScreen(null);
		s.resize(640, 360);
		RecordingGfx g = new RecordingGfx();
		s.render(g, 0, 0);
		int[] hidden = textAt(g, com.patron.pclient.L.t("accounts.tab.hidden"));
		// Liste 20 piksel aşağı kaydırılır: ilk satırın düğmeleri sekmelerin altına girer.
		s.mouseScrolled(320, hidden[1] + 60, 0, -20 / 24.0);
		g = new RecordingGfx();
		s.render(g, hidden[0] + 2, hidden[1] + 9);
		s.mouseClicked(hidden[0] + 2, hidden[1] + 9, com.patron.pclient.platform.Keys.MOUSE_LEFT);
		assertTrue(store.calls.isEmpty(), store.calls.toString());
		g = new RecordingGfx();
		s.render(g, 0, 0);
		assertTrue(textAt(g, "Ghost") != null, "Gizli sekmesine geçmeliydi");
	}

	@Test
	void clickingARowSelectsThatAccount() {
		PClientAccountsScreen s = new PClientAccountsScreen(null);
		s.resize(640, 360);
		RecordingGfx g = new RecordingGfx();
		s.render(g, 0, 0);
		int[] c = textAt(g, "Charlie");
		s.mouseClicked(c[0] + 2, c[1] + 2, com.patron.pclient.platform.Keys.MOUSE_LEFT);
		assertEquals(Arrays.asList("select c"), store.calls);
	}

	@Test
	void dropdownHidesHiddenAccounts() {
		assertEquals(Arrays.asList("Alpha", "Charlie"), names(PcScreen.menuAccounts(ALL)));
	}

	@Test
	void managerDrawsRowsAndCounter() {
		PClientAccountsScreen s = new PClientAccountsScreen(null);
		s.resize(640, 360);
		RecordingGfx g = new RecordingGfx();
		s.render(g, 0, 0);
		String all = String.join("\n", g.calls);
		assertTrue(all.contains("Alpha") && all.contains("Charlie") && !all.contains("bravo"), all);
		assertTrue(all.contains("2 / 20"), all);
	}
}
