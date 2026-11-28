package com.patron.pclient.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.patron.pclient.L;
import com.patron.pclient.bridge.Accounts;
import com.patron.pclient.platform.FakeGame;
import com.patron.pclient.platform.FakeTextures;
import com.patron.pclient.platform.Gfx;
import com.patron.pclient.platform.Keys;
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

/** Hesap yönetimi: tek liste (gizliler soluk), sürükleyerek sıralama, satıra tıklayınca seçme, ekleme ve Microsoft girişi. */
class AccountsScreenTest {
	private static final Accounts.Entry A = new Accounts.Entry("a", "Alpha", UUID.randomUUID(), false, false);
	private static final Accounts.Entry B = new Accounts.Entry("b", "bravo", UUID.randomUUID(), true, true);
	private static final Accounts.Entry C = new Accounts.Entry("c", "Charlie", UUID.randomUUID(), false, false);
	private static final List<Accounts.Entry> ALL = Arrays.asList(A, B, C);

	/** Çağrıları kaydeden sahte hesap deposu. */
	static final class FakeStore implements PClientAccountsScreen.Store {
		final List<String> calls = new ArrayList<>();
		List<Accounts.Entry> list = ALL;
		boolean busy;
		@Override public List<Accounts.Entry> list() { return list; }
		@Override public boolean busy() { return busy; }
		@Override public String error() { return null; }
		@Override public int localCount() { return 2; }
		@Override public boolean reachable() { return true; }
		@Override public boolean loginActive() { return false; }
		@Override public void refresh() {}
		@Override public void move(String id, int to) { calls.add("move " + id + " " + to); }
		@Override public void setHidden(String id, boolean hidden) { calls.add("hidden " + id + " " + hidden); }
		@Override public void remove(String id) { calls.add("remove " + id); }
		@Override public void sort() { calls.add("sort"); }
		@Override public void select(String id) { calls.add("select " + id); }
		@Override public void addLocal(String name) { calls.add("add " + name); }
		@Override public void startMicrosoft() { calls.add("microsoft"); }
		@Override public void cancelMicrosoft() { calls.add("cancel"); }
	}

	private FakeStore store;
	private FakeGame game;
	private PcScreenTest.FakeScreens screens;

	@BeforeEach
	void setUp() {
		game = FakeGame.install();
		screens = new PcScreenTest.FakeScreens();
		Platform.init(game, screens, new FakeTextures(), RecordingGfx.FONTS, Paths.get("build", "test-config"));
		store = new FakeStore();
		PClientAccountsScreen.store = store;
	}

	private static List<String> names(List<Accounts.Entry> l) { return l.stream().map(Accounts.Entry::name).collect(Collectors.toList()); }

	/** RecordingGfx'teki "text <metin> x y" kaydının konumu. */
	private static int[] textAt(RecordingGfx g, String text) {
		for (String c : g.calls) {
			if (!c.startsWith("text " + text + " ")) continue;
			String[] p = c.substring(("text " + text + " ").length()).split(" ");
			if (p.length == 2) return new int[] { (int) Double.parseDouble(p[0]), (int) Double.parseDouble(p[1]) };
		}
		return null;
	}

	private PClientAccountsScreen shown() {
		PClientAccountsScreen s = new PClientAccountsScreen(null);
		s.resize(640, 360);
		s.render(new RecordingGfx(), 0, 0);
		return s;
	}

	/** Satırdaki adın konumu (sol üst; satırın üstü 8 piksel yukarıda). */
	private static int[] rowOf(PClientAccountsScreen s, String name) {
		RecordingGfx g = new RecordingGfx();
		s.render(g, 0, 0);
		int[] at = textAt(g, name);
		assertNotNull(at, name + " çizilmedi");
		return at;
	}

	private static void drag(PClientAccountsScreen s, int x, int fromY, int toY) {
		s.mouseClicked(x, fromY, Keys.MOUSE_LEFT);
		s.mouseDragged(x, (fromY + toY) / 2.0, Keys.MOUSE_LEFT, 0, (toY - fromY) / 2.0);
		s.mouseDragged(x, toY, Keys.MOUSE_LEFT, 0, (toY - fromY) / 2.0);
		s.mouseReleased(x, toY, Keys.MOUSE_LEFT);
	}

	@Test
	void listShowsEveryAccountAndSearchFilters() {
		assertEquals(Arrays.asList("Alpha", "bravo", "Charlie"), names(PClientAccountsScreen.visible(ALL, "")));
		assertEquals(Arrays.asList("Charlie"), names(PClientAccountsScreen.visible(ALL, "CHAR")));
	}

	@Test
	void draggingARowBelowAnotherMovesIt() {
		PClientAccountsScreen s = shown();
		int[] a = rowOf(s, "Alpha"), c = rowOf(s, "Charlie");
		// Charlie satırının alt yarısına bırakılır: Alpha listenin sonuna (2) geçer.
		drag(s, a[0] + 2, a[1] + 2, c[1] - 8 + 20);
		assertEquals(Arrays.asList("move a 2"), store.calls);
	}

	@Test
	void draggingARowAboveTheFirstMovesItToTheTop() {
		PClientAccountsScreen s = shown();
		int[] a = rowOf(s, "Alpha"), c = rowOf(s, "Charlie");
		drag(s, c[0] + 2, c[1] + 2, a[1] - 8 + 3);
		assertEquals(Arrays.asList("move c 0"), store.calls);
	}

	@Test
	void droppingARowInPlaceDoesNothing() {
		PClientAccountsScreen s = shown();
		int[] a = rowOf(s, "Alpha");
		drag(s, a[0] + 2, a[1] + 2, a[1] + 7);
		assertTrue(store.calls.isEmpty(), store.calls.toString());
	}

	@Test
	void clickingARowSelectsThatAccount() {
		PClientAccountsScreen s = shown();
		int[] c = rowOf(s, "Charlie");
		s.mouseClicked(c[0] + 2, c[1] + 2, Keys.MOUSE_LEFT);
		s.mouseReleased(c[0] + 2, c[1] + 2, Keys.MOUSE_LEFT);
		assertEquals(Arrays.asList("select c"), store.calls);
	}

	@Test
	void hiddenAccountsCanBeSelectedFromTheList() {
		PClientAccountsScreen s = shown();
		int[] b = rowOf(s, "bravo");
		s.mouseClicked(b[0] + 2, b[1] + 2, Keys.MOUSE_LEFT);
		s.mouseReleased(b[0] + 2, b[1] + 2, Keys.MOUSE_LEFT);
		assertEquals(Arrays.asList("select b"), store.calls);
	}

	@Test
	void draggingIsOffWhileSearching() {
		PClientAccountsScreen s = shown();
		s.search.set("a");
		int[] a = rowOf(s, "Alpha"), c = rowOf(s, "Charlie");
		drag(s, a[0] + 2, a[1] + 2, c[1] - 8 + 20);
		assertTrue(store.calls.isEmpty(), store.calls.toString());
	}

	@Test
	void selectedAccountCannotBeRemoved() {
		game.uuid = A.uuid();
		PClientAccountsScreen s = new PClientAccountsScreen(null);
		assertEquals(false, s.canRemove(A));
		assertEquals(true, s.canRemove(C));
	}

	@Test
	void selectedAccountIsMarkedSelected() {
		game.uuid = A.uuid();
		PClientAccountsScreen s = shown();
		RecordingGfx g = new RecordingGfx();
		s.render(g, 0, 0);
		assertTrue(String.join("\n", g.calls).contains(L.up("accounts.selected")), g.calls.toString());
	}

	@Test
	void rowsScrolledUnderTheToolbarDoNotTakeClicks() {
		List<Accounts.Entry> many = new ArrayList<>();
		for (int i = 0; i < 16; i++) many.add(new Accounts.Entry("x" + i, "Player" + i, UUID.randomUUID(), false, false));
		store.list = many;
		PClientAccountsScreen s = shown();
		// Liste 20 piksel aşağı kaydırılır: ilk satırın göz/sil düğmeleri araç çubuğunun altına girer.
		s.mouseScrolled((s.listX1 + s.listX2) / 2.0, s.listTop + 40, 0, -20 / 24.0);
		s.render(new RecordingGfx(), s.listX2 - 32, s.listTop - 12);
		s.mouseClicked(s.listX2 - 32, s.listTop - 12, Keys.MOUSE_LEFT);
		s.mouseReleased(s.listX2 - 32, s.listTop - 12, Keys.MOUSE_LEFT);
		assertEquals(Arrays.asList("microsoft"), store.calls);
	}

	@Test
	void localAccountsAreAddedFromTheManager() {
		PClientAccountsScreen s = shown();
		s.name.set("Delta");
		s.addLocal();
		assertEquals(Arrays.asList("add Delta"), store.calls);
		assertEquals("", s.name.value());
	}

	@Test
	void managerDrawsRowsAndCounter() {
		PClientAccountsScreen s = shown();
		RecordingGfx g = new RecordingGfx();
		s.render(g, 0, 0);
		String all = String.join("\n", g.calls);
		assertTrue(all.contains("Alpha") && all.contains("Charlie") && all.contains("bravo"), all);
		assertTrue(all.contains("2 / 50"), all);
	}

	@Test
	void plusButtonOpensTheManager() {
		PcScreen title = new PcScreen("title.accounts", null) {
			@Override protected void draw(Gfx g, int mx, int my) { accountWidget(g); }
		};
		title.resize(640, 360);
		title.render(new RecordingGfx(), 0, 0);
		int plusX = 8 + title.font().width(game.playerName()) + 38 + 3 + 10;
		title.mouseClicked(plusX, 18, Keys.MOUSE_LEFT);
		assertTrue(screens.last instanceof PClientAccountsScreen, String.valueOf(screens.last));
	}

	@Test
	void dropdownHidesHiddenAccounts() {
		assertEquals(Arrays.asList("Alpha", "Charlie"), names(PcScreen.menuAccounts(ALL)));
	}
}
