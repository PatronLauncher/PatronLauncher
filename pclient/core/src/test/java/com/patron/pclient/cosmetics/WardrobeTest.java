package com.patron.pclient.cosmetics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.patron.pclient.L;
import com.patron.pclient.gui.WardrobeScreen;
import com.patron.pclient.module.Module;
import com.patron.pclient.module.ModuleManager;
import com.patron.pclient.modules.CosmeticsModule;
import com.patron.pclient.platform.FakeGame;
import com.patron.pclient.platform.FakeTextures;
import com.patron.pclient.platform.Keys;
import com.patron.pclient.platform.Platform;
import com.patron.pclient.platform.RecordingGfx;
import com.patron.pclient.platform.ScreenRef;
import com.patron.pclient.platform.Screens;
import java.io.IOException;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Gardırop, sahte site ve launcher köprüsüyle: oyunda hemen takma, siteye yazma, siteden gelen değişiklik, ekran. */
class WardrobeTest {
	private static final UUID SELF = UUID.fromString("11111111-1111-4111-8111-111111111111");
	private final ConcurrentLinkedQueue<Runnable> mainThread = new ConcurrentLinkedQueue<>();
	private TestSite site;

	@BeforeEach
	void start() throws IOException {
		FakeGame game = new FakeGame() {
			@Override public void execute(Runnable task) { mainThread.add(task); }
		};
		game.character = SELF;
		Screens screens = new Screens() {
			@Override public void open(ScreenRef screen) {}
			@Override public ScreenRef current() { return null; }
			@Override public void close() {}
			@Override public ScreenRef vanilla(String which) { return null; }
			@Override public void playClick() {}
		};
		Platform.init(game, screens, new FakeTextures(), RecordingGfx.FONTS, Paths.get("build", "test-config"));
		ModuleManager.init(Arrays.<Module>asList(new CosmeticsModule()));
		ModuleManager.get(CosmeticsModule.class).setEnabled(true);
		Cosmetics.clear();
		Wardrobe.reset();
		site = new TestSite();
		System.setProperty("pclient.site", site.url);
	}

	@AfterEach
	void stop() {
		System.clearProperty("pclient.site");
		site.close();
		Wardrobe.reset();
	}

	private void await(BooleanSupplier done) {
		for (int i = 0; i < 250 && !done.getAsBoolean(); i++) {
			for (Runnable r; (r = mainThread.poll()) != null; ) r.run();
			try {
				Thread.sleep(10);
			} catch (InterruptedException e) {
				throw new IllegalStateException(e);
			}
		}
		assertTrue(done.getAsBoolean(), "süre doldu");
	}

	private void open() {
		Wardrobe.refresh();
		await(() -> Wardrobe.ready() && Wardrobe.entries().size() == 3);
	}

	private static List<String> drawn() {
		List<String> out = new ArrayList<>();
		Cosmetics.draw(SELF, false, false, false, false, 0, 0, (part, texture, v, glow) -> out.add(part + (glow ? "*" : "")));
		return out;
	}

	@Test
	void wearingIsInstantInTheGameAndReachesTheSite() {
		site.wardrobe.put("hat", false);
		open();
		assertTrue(drawn().isEmpty());
		Wardrobe.wear("hat");
		assertTrue(Wardrobe.wears("hat"), "site yanıt vermeden takılı görünür");
		await(() -> drawn().size() == 2 && !Wardrobe.busy());
		assertEquals(Arrays.asList("equip hat"), site.changes);
		Wardrobe.takeOff("hat");
		assertTrue(drawn().isEmpty(), "çıkarılan kozmetik aynı karede kaybolur");
		await(() -> !Wardrobe.busy());
		assertEquals(false, site.wardrobe.get("hat"));
	}

	@Test
	void aChangeOnTheSiteShowsUpInTheGame() {
		site.wardrobe.put("hat", false);
		open();
		site.wardrobe.put("hat", true);
		Wardrobe.changed();
		await(() -> Wardrobe.wears("hat") && drawn().size() == 2);
		site.wardrobe.clear();
		Wardrobe.changed();
		await(() -> !Wardrobe.owns("hat") && drawn().isEmpty());
	}

	@Test
	void quickChangesArriveInOrderAndTheLastOneStays() {
		site.wardrobe.put("hat", false);
		open();
		Wardrobe.wear("hat");
		Wardrobe.takeOff("hat");
		Wardrobe.wear("hat");
		await(() -> !Wardrobe.busy());
		assertEquals(Arrays.asList("equip hat", "unequip hat", "equip hat"), site.changes);
		assertTrue(Wardrobe.wears("hat"));
	}

	@Test
	void aRefusedChangeIsUndone() {
		site.wardrobe.put("hat", false);
		open();
		site.refuse = true;
		Wardrobe.wear("hat");
		await(() -> !Wardrobe.wears("hat"));
		assertEquals("wardrobe.err.unavailable", Wardrobe.takeError());
		assertNull(Wardrobe.takeError());
	}

	@Test
	void freeItemsCanBeTakenAndUnownedOnesCannotBeWorn() {
		open();
		Wardrobe.wear("hat");
		assertFalse(Wardrobe.wears("hat"));
		List<Boolean> done = new ArrayList<>();
		Wardrobe.claim("hat", done::add);
		assertTrue(Wardrobe.claiming("hat"));
		await(() -> !done.isEmpty());
		assertEquals(Arrays.asList(true), done);
		assertTrue(Wardrobe.owns("hat"));
		assertEquals(Arrays.asList("claim hat"), site.changes);
	}

	@Test
	void withoutAnAccountTheMarketIsStillOpen() {
		site.signedIn = false;
		Wardrobe.refresh();
		await(() -> Wardrobe.signedOut() && Wardrobe.entries().size() == 3);
		assertFalse(Wardrobe.ready());
	}

	// --- Ekran ---

	private static List<String> frame(WardrobeScreen s) {
		RecordingGfx g = new RecordingGfx();
		s.render(g, 0, 0);
		return g.calls;
	}

	/** Karta tıklar: adın son çizildiği yer (öncekiler vitrin başlığıdır). */
	private static void click(WardrobeScreen s, String name) {
		String found = null;
		for (String c : frame(s)) if (c.startsWith("text " + name + " ")) found = c.substring(("text " + name + " ").length());
		if (found == null) throw new AssertionError("ekranda yok: " + name);
		String[] at = found.split(" ");
		assertTrue(s.mouseClicked(Integer.parseInt(at[0]) + 2, Integer.parseInt(at[1]) + 2, Keys.MOUSE_LEFT), name);
	}

	/** Ekranda ilk çizilen düğmeye basar; düğme yazısı harf harf çizilir. */
	private static void press(WardrobeScreen s, String key) {
		String label = L.up(key);
		StringBuilder letters = new StringBuilder();
		List<String[]> at = new ArrayList<>();
		for (String c : frame(s)) {
			String[] p = c.split(" ");
			if (!p[0].equals("text") || p[1].length() != 1) continue;
			letters.append(p[1]);
			at.add(p);
		}
		int i = letters.indexOf(label.replace(" ", ""));
		assertTrue(i >= 0, "düğme yok: " + label + " / " + letters);
		assertTrue(s.mouseClicked(Integer.parseInt(at.get(i)[2]) + 1, Integer.parseInt(at.get(i)[3]) + 2, Keys.MOUSE_LEFT), label);
	}

	private WardrobeScreen screen(int w, int h) {
		WardrobeScreen s = new WardrobeScreen(null);
		s.resize(w, h);
		await(() -> Wardrobe.ready() && Wardrobe.entries().size() == 3);
		// Kartların giriş kayması bitene kadar.
		long end = System.currentTimeMillis() + 400;
		await(() -> System.currentTimeMillis() > end);
		return s;
	}

	@Test
	void clickingACardOnlyPreviewsAndTheButtonWears() {
		site.wardrobe.put("cape", false);
		WardrobeScreen s = screen(960, 540);
		click(s, "The cape");
		click(s, "The cape");
		click(s, "The wings");
		assertFalse(Wardrobe.wears("cape"), "karta basmak takmaz");
		assertTrue(site.changes.isEmpty() && drawn().isEmpty());
		press(s, "wardrobe.wear");
		assertTrue(Wardrobe.wears("cape"));
		// Takılı olanın kartı da yalnızca önizler, çıkarmaz.
		click(s, "The cape");
		assertTrue(Wardrobe.wears("cape"));
		press(s, "wardrobe.takeOff");
		assertFalse(Wardrobe.wears("cape"));
		await(() -> !Wardrobe.busy());
		assertEquals(Arrays.asList("equip cape", "unequip cape"), site.changes);
	}

	private static boolean shows(WardrobeScreen s, String key) {
		for (String c : frame(s)) if (c.startsWith("text " + L.t(key) + " ")) return true;
		return false;
	}

	@Test
	void thePreviewOpensSwitchesToThePlayerAndClosesAgain() {
		WardrobeScreen s = screen(960, 540);
		assertFalse(shows(s, "wardrobe.tryOn"));
		click(s, "The wings");
		assertTrue(shows(s, "wardrobe.tryOn"));
		click(s, L.t("wardrobe.tryOn"));
		assertTrue(shows(s, "wardrobe.tryOn"));
		// Aynı karta ikinci basış kapatır.
		click(s, "The wings");
		assertFalse(shows(s, "wardrobe.tryOn"));
		// Başka karta geçmek kapatmaz; ESC önce önizlemeyi kapatır.
		click(s, "The wings");
		click(s, "The cape");
		assertTrue(shows(s, "wardrobe.tryOn"));
		assertTrue(s.keyPressed(Keys.ESCAPE, 0, 0));
		assertFalse(shows(s, "wardrobe.tryOn"));
		assertTrue(site.changes.isEmpty());
	}

	@Test
	void aFreeItemIsNotWornUntilTheButtonIsPressed() {
		WardrobeScreen s = screen(960, 540);
		press(s, "wardrobe.free");
		await(() -> Wardrobe.owns("cape") && !Wardrobe.busy());
		assertFalse(Wardrobe.wears("cape"));
		press(s, "wardrobe.wear");
		await(() -> !Wardrobe.busy());
		assertEquals(Arrays.asList("claim cape", "equip cape"), site.changes);
	}

	@Test
	void theScreenDrawsAtEverySizeAndState() {
		for (int[] size : new int[][] { { 1920, 1080 }, { 960, 540 }, { 640, 360 }, { 427, 240 }, { 320, 240 } }) {
			WardrobeScreen s = screen(size[0], size[1]);
			for (int x = 4; x < size[0]; x += size[0] / 12) for (int y = 4; y < size[1] - 50; y += size[1] / 8) s.render(new RecordingGfx(), x, y);
			click(s, "The cape");
			for (int x = 4; x < size[0]; x += size[0] / 12) for (int y = 4; y < size[1] - 50; y += size[1] / 8) s.render(new RecordingGfx(), x, y);
			Wardrobe.reset();
		}
		site.signedIn = false;
		WardrobeScreen s = new WardrobeScreen(null);
		s.resize(960, 540);
		await(() -> Wardrobe.signedOut());
		assertTrue(frame(s).size() > 50);
	}
}
