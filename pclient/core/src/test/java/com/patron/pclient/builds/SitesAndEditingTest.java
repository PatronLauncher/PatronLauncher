package com.patron.pclient.builds;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.patron.pclient.PClientCore;
import com.patron.pclient.config.PClientConfig;
import com.patron.pclient.gui.BuildControls;
import com.patron.pclient.gui.BuildSettingsScreen;
import com.patron.pclient.gui.BuildSiteScreen;
import com.patron.pclient.gui.PcScreenTest;
import com.patron.pclient.module.Module;
import com.patron.pclient.modules.BuildsModule;
import com.patron.pclient.platform.FakeGame;
import com.patron.pclient.platform.FakeTextures;
import com.patron.pclient.platform.ItemInfo;
import com.patron.pclient.platform.Keys;
import com.patron.pclient.platform.Platform;
import com.patron.pclient.platform.RecordingGfx;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.concurrent.ConcurrentLinkedQueue;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Aynı dünyada birden çok yapı, kolay yerleştirmenin yeni halleri, yapının dünyada düzenlenmesi ve ayar ekranı. */
class SitesAndEditingTest {
	@TempDir Path dir;
	private final FakeWorld world = new FakeWorld();
	private final ConcurrentLinkedQueue<Runnable> tasks = new ConcurrentLinkedQueue<>();
	private FakeGame game;

	@BeforeEach
	void enter() {
		game = new FakeGame() {
			@Override public void execute(Runnable task) { tasks.add(task); }
		};
		game.gameDir = dir;
		game.inWorld = game.local = true;
		game.worldKey = "sp:" + dir.getFileName();
		Platform.init(game, new PcScreenTest.FakeScreens(), new FakeTextures(), RecordingGfx.FONTS, dir.resolve("config"));
		Platform.setWorld(world);
		PClientCore.init(Arrays.<Module>asList(new BuildsModule(), new com.patron.pclient.modules.BuildMaterialsModule()));
		PClientConfig.get().buildsEasyPlace = true;
		PClientConfig.get().buildsGuard = true;
		PClientConfig.get().buildsHold = true;
		PClientConfig.get().buildsAutoPick = true;
		PClientConfig.get().buildsHints = true;
		PClientConfig.get().buildsSpeed = 2;
		game.items.put("minecraft:stone", new ItemInfo("stone", false, false, 0, 0, 1, "Stone"));
		game.items.put("stone", game.items.get("minecraft:stone"));
		tick(1);
	}

	@AfterEach
	void leave() {
		game.inWorld = false;
		game.local = true;
		tick(1);
		Platform.setWorld(null);
	}

	private void tick(int n) {
		for (int i = 0; i < n; i++) {
			for (Runnable r; (r = tasks.poll()) != null; ) r.run();
			Workshop.tick();
			BuildControls.tick();
		}
	}

	private void waitFor(int count) throws InterruptedException {
		for (int i = 0; i < 300 && Workshop.sites().size() < count; i++) {
			tick(1);
			Thread.sleep(5);
		}
		assertEquals(count, Workshop.sites().size());
	}

	/** 5x3x5 taş oda (zemin ve dört duvar); ortası (2, 1, 2) boş kalmalı. */
	private static Blueprint room() {
		Blueprint.Builder b = new Blueprint.Builder(5, 3, 5);
		int stone = b.add(BlockDef.parse("stone"));
		for (int y = 0; y < 3; y++)
			for (int z = 0; z < 5; z++)
				for (int x = 0; x < 5; x++)
					if (x == 0 || x == 4 || z == 0 || z == 4 || y == 0) b.set(x, y, z, stone);
		return b.build();
	}

	/** Oda yerine konur ve onaylanır: köşesi (x, 64, z). */
	private Workshop.Site room(String name, int x, int z) {
		try {
			Files.createDirectories(dir.resolve("schematics"));
			Files.write(dir.resolve("schematics").resolve(name + ".schem"), SchemWriter.write(room()));
		} catch (java.io.IOException e) {
			throw new RuntimeException(e);
		}
		Workshop.place("file:" + name + ".schem", name, room());
		Workshop.drop();
		Workshop.moveTo(x + 2, 64, z + 2);
		Workshop.confirm();
		tick(3);
		return Workshop.site();
	}

	private static Eye eye(double x, double y, double z, double lx, double ly, double lz) {
		double n = Math.sqrt(lx * lx + ly * ly + lz * lz);
		return new Eye(x, y, z, lx / n, ly / n, lz / n, 0, 1, 0, 1, 1280 / 720.0);
	}

	private static void look(Eye e) { Workshop.ghost().visible(e); }

	@Test
	void severalBuildsStayAndTheSelectedOneIsManaged() throws Exception {
		Workshop.Site a = room("a", -2, 3);
		Workshop.Site b = room("b", 20, 3);
		assertEquals(2, Workshop.sites().size());
		assertEquals(2, Ghost.all().size());
		assertSame(b, Workshop.site());
		// Yalnızca seçili yapı taşınır; diğerinin yeri değişmez.
		String at = a.ghost().x + " " + a.ghost().z;
		Workshop.replace();
		Workshop.move(3, 0, 0);
		Workshop.confirm();
		assertEquals(at, a.ghost().x + " " + a.ghost().z);
		Workshop.selectNext(1);
		assertSame(a, Workshop.site());
		// Bakılan yapı seçilir (H): oyuncu b'ye bakıyor.
		look(eye(0.5, 65.6, 0.5, 23, 0, 5));
		assertSame(b, Workshop.aimed());
		BuildsModule.open();
		assertSame(b, Workshop.site());
		// Sıradaki yapı tuşu atanınca seçer.
		BuildsModule.get().nextKey.set(Keys.J);
		assertTrue(BuildControls.key(Keys.J));
		assertSame(a, Workshop.site());
		BuildsModule.get().nextKey.set(Keys.UNKNOWN);
		// Dünyadan çıkıp girince ikisi de döner, seçili olan seçili kalır.
		Workshop.select(b);
		game.inWorld = false;
		tick(1);
		assertTrue(Workshop.sites().isEmpty());
		assertTrue(Ghost.all().isEmpty());
		game.inWorld = true;
		waitFor(2);
		assertEquals("b", Workshop.site().name);
		// Kaldırınca kalan seçilir.
		Workshop.remove();
		assertEquals(1, Workshop.sites().size());
		assertEquals("a", Workshop.site().name);
		assertEquals(1, Ghost.all().size());
	}

	@Test
	void aBuildPlacedBeforeTheSavedOnesReturnIsKeptWithThem() throws Exception {
		room("a", -2, 3);
		game.inWorld = false;
		tick(1);
		game.inWorld = true;
		tick(2);
		// Dünyaya girer girmez (kayıttakiler gelmeden) yeni yapı konur: kayıttaki silinmez, ikisi de kalır.
		room("b", 20, 3);
		waitFor(2);
		assertEquals("b", Workshop.site().name);
	}

	@Test
	void easyPlacePicksTheBlockBlocksWrongOnesAndRepeatsWhileHeld() {
		Workshop.Site s = room("a", -2, 3);
		world.creative = true;
		// Duvarın eksik hücresine bakılır: blok ele alınır, konur.
		look(eye(0.5, 65.6, 0.5, 0, -0.3, 1));
		assertTrue(BuildControls.click(Keys.MOUSE_RIGHT));
		assertEquals(1, world.placed.size());
		assertFalse(world.picked.isEmpty());
		assertTrue(BuildControls.holding());
		// Basılı tutarken bakış gezer: birkaç tikte bir sıradaki eksik hücre konur, aynı hücreye ikinci kez konmaz.
		for (int i = 0; i < 8; i++) {
			look(eye(0.5, 65.6, 0.5, 0.2 * (i + 1), -0.3, 1));
			tick(1);
		}
		int afterHold = world.placed.size();
		assertTrue(afterHold > 1, world.placed.toString());
		assertEquals(afterHold, new java.util.HashSet<>(world.placed).size(), world.placed.toString());
		BuildControls.release(Keys.MOUSE_RIGHT);
		assertFalse(BuildControls.holding());
		tick(6);
		assertEquals(afterHold, world.placed.size());
		// Zemin konmuşken odanın boş kalması gereken ortasına blok konamaz; elde blok yokken tıklama oyuna kalır.
		for (int x = -2; x <= 2; x++) for (int z = 3; z <= 7; z++) world.set(x, 64, z, "stone");
		tick(3);
		look(eye(0.5, 66.5, 5.5, 0.001, -1, 0.001));
		world.held = BlockDef.parse("dirt");
		int before = world.placed.size();
		assertTrue(BuildControls.click(Keys.MOUSE_RIGHT));
		assertEquals(before, world.placed.size());
		world.held = null;
		assertFalse(BuildControls.click(Keys.MOUSE_RIGHT));
		PClientConfig.get().buildsGuard = false;
		world.held = BlockDef.parse("dirt");
		assertFalse(BuildControls.click(Keys.MOUSE_RIGHT));
		assertNotNull(s.ghost());
	}

	@Test
	void onServersTheBlockIsPickedAndTheGamePlacesIt() {
		room("a", -2, 3);
		game.local = false;
		world.carried = 3;
		look(eye(0.5, 65.6, 0.5, 0, -0.3, 1));
		assertTrue(BuildControls.click(Keys.MOUSE_RIGHT));
		assertTrue(world.placed.isEmpty());
		assertEquals(1, world.used.size(), world.used.toString());
		// Envanterde yoksa söylenir, oyuna bir şey gitmez.
		world.carried = 0;
		look(eye(0.5, 65.6, 0.5, 0.4, -0.3, 1));
		assertTrue(BuildControls.click(Keys.MOUSE_RIGHT));
		assertEquals(1, world.used.size());
		assertTrue(game.calls.stream().anyMatch(c -> c.startsWith("actionbar ")));
	}

	@Test
	void theBuildIsEditedInTheWorldAndKeepsItsEdits() throws Exception {
		Workshop.Site s = room("a", -2, 3);
		Workshop.startEdit();
		assertTrue(s.editing());
		int blocks = s.ghost().build.count();
		// Duvara bakıp sol tık: blok yapıdan çıkar.
		look(eye(0.5, 65.6, 0.5, 0, -0.3, 1));
		assertTrue(BuildControls.click(Keys.MOUSE_LEFT));
		assertEquals(blocks - 1, Workshop.ghost().build.count());
		// Elde blok yokken ve bir şey kopyalanmamışken sağ tık söyler; orta tık kopyalar, sağ tık onu ekler.
		look(eye(0.5, 65.6, 0.5, 0, -0.3, 1));
		assertTrue(BuildControls.click(Keys.MOUSE_RIGHT));
		assertEquals(blocks - 1, Workshop.ghost().build.count());
		look(eye(0.5, 65.6, 0.5, 0.3, -0.3, 1));
		assertTrue(BuildControls.click(Keys.MOUSE_MIDDLE));
		assertEquals("stone", Workshop.brush().name);
		look(eye(0.5, 65.6, 0.5, 0, -0.3, 1));
		assertTrue(BuildControls.click(Keys.MOUSE_RIGHT));
		assertEquals(blocks, Workshop.ghost().build.count());
		// Geri al (Backspace), sonra Enter bitirir: yapı yeniden rehber olur, düzenlemesi kayıtlı kalır.
		assertTrue(BuildControls.key(Keys.BACKSPACE));
		assertEquals(blocks - 1, Workshop.ghost().build.count());
		assertTrue(BuildControls.key(Keys.ENTER));
		assertFalse(s.editing());
		assertTrue(s.modified());
		assertNotNull(Workshop.ghost().progress());
		Path edits = dir.resolve("pclient").resolve("builds").resolve("edits");
		assertEquals(1, Files.list(edits).count());
		// Dosya olarak dışarı yazılır ve okunabilir.
		String file = Workshop.export();
		assertNotNull(file);
		Blueprint back = BuildFile.read(Files.readAllBytes(dir.resolve("schematics").resolve(file)));
		assertEquals(blocks - 1, back.count());
		// Dünyadan çıkıp girince düzenlenmiş hali gelir.
		game.inWorld = false;
		tick(1);
		game.inWorld = true;
		waitFor(1);
		assertEquals(blocks - 1, Workshop.ghost().build.count());
		// Kaldırınca düzenleme dosyası da silinir.
		Workshop.remove();
		assertEquals(0, Files.list(edits).count());
	}

	@Test
	void aTamperedSaveCannotReachFilesOutsideTheEditsFolder() throws Exception {
		room("a", -2, 3);
		Workshop.startEdit();
		look(eye(0.5, 65.6, 0.5, 0, -0.3, 1));
		assertTrue(BuildControls.click(Keys.MOUSE_LEFT));
		Workshop.finishEdit();
		game.inWorld = false;
		tick(1);
		// Kayıt elle bozulur: düzenleme dosyası edits/ dışını gösterir.
		Path save = dir.resolve("pclient").resolve("builds").resolve("sites.json");
		Path victim = dir.resolve("pclient").resolve("victim.schem");
		Files.write(victim, new byte[] { 1 });
		String json = new String(Files.readAllBytes(save), java.nio.charset.StandardCharsets.UTF_8);
		assertTrue(json.matches("(?s).*\"edit\":\"[0-9a-f]{16}\\.schem\".*"));
		Files.write(save, json.replaceAll("\"edit\":\"[0-9a-f]{16}\\.schem\"", "\"edit\":\"../../victim.schem\"").getBytes(java.nio.charset.StandardCharsets.UTF_8));
		game.inWorld = true;
		waitFor(1);
		// Bozuk ad yok sayılır: yapı aslından açılır, kaldırınca dışarıdaki dosya silinmez.
		Workshop.remove();
		assertTrue(Files.exists(victim));
	}

	@Test
	void movingAPlacedBuildKeepsItWhereItIs() {
		Workshop.Site s = room("a", -2, 3);
		String at = s.ghost().x + " " + s.ghost().y + " " + s.ghost().z;
		// "Taşı": yapı yerinde kalır, nişangaha bağlanmaz; oyuncu başka yere baksa da kıpırdamaz.
		Workshop.replace();
		assertTrue(s.placing());
		assertFalse(s.carried());
		look(eye(0.5, 65.6, 0.5, 1, -0.5, 0));
		tick(5);
		assertEquals(at, s.ghost().x + " " + s.ghost().y + " " + s.ghost().z);
		// Okla bir blok kayar, döner; vazgeçince eski yerine ve yönüne döner.
		Workshop.move(1, 0, 0);
		Workshop.turn();
		assertTrue(Workshop.cancel());
		assertFalse(s.placing());
		assertEquals(at, s.ghost().x + " " + s.ghost().y + " " + s.ghost().z);
		assertEquals(0, s.turns);
	}

	@Test
	void captureTakesWhatIsInTheWorld() {
		room("a", -2, 3);
		world.set(0, 65, 5, "oak_planks");
		assertTrue(Workshop.capture());
		Blueprint b = Workshop.ghost().build;
		assertEquals("oak_planks", b.at(2, 1, 2).name);
		// Dünyada olmayan duvarlar yapıdan çıkar: yapı dünyadaki hali olur, geri alınabilir.
		assertEquals(1, b.count());
		assertTrue(Workshop.undoEdit());
		assertEquals(room().count(), Workshop.ghost().build.count());
	}

	@Test
	void schematicsAreWrittenAndReadBack() throws Exception {
		Blueprint.Builder b = new Blueprint.Builder(3, 2, 4);
		b.set(0, 0, 0, b.add(BlockDef.parse("stone")));
		b.set(2, 1, 3, b.add(BlockDef.parse("oak_stairs[facing=east,half=top]")));
		b.set(1, 0, 2, b.add(BlockDef.parse("glass")));
		Blueprint out = BuildFile.read(SchemWriter.write(b.build()));
		assertEquals("3 2 4", out.sx + " " + out.sy + " " + out.sz);
		assertEquals(3, out.count());
		assertEquals("stone", out.at(0, 0, 0).name);
		assertEquals("east", out.at(2, 1, 3).get("facing"));
		assertEquals("top", out.at(2, 1, 3).get("half"));
		assertEquals("glass", out.at(1, 0, 2).name);
	}

	@Test
	void glassTexturesKeepTheirFrameFarAway() {
		// Kesik doku: çerçeve dolu, ortası boş; küçülünce de çerçeve dolu kalır.
		BufferedImage glass = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
		for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) glass.setRGB(x, y, x == 0 || y == 0 || x == 15 || y == 15 ? 0xFFDDEEFF : 0);
		BlockTextures.Face f = BlockTextures.decode(glass, -1);
		assertEquals(0xFF, f.mips[2][0] >>> 24);
		assertEquals(0, f.mips[2][5] >>> 24);
		// Yarı saydam doku (renkli cam): çok küçülmez, çerçeve görünür kalır.
		BufferedImage stained = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
		for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) stained.setRGB(x, y, x == 0 || y == 0 ? 0xE0802020 : 0x80C04040);
		assertEquals(2, BlockTextures.decode(stained, -1).mips.length);
	}

	@Test
	void theSettingsScreenRebindsKeysAndFlipsOptions() {
		room("a", -2, 3);
		BuildSettingsScreen s = new BuildSettingsScreen(new BuildSiteScreen());
		s.resize(640, 360);
		s.render(new RecordingGfx(), 0, 0);
		// Döndürme tuşu değiştirilir; yerleştirirken yeni tuş döndürür, eskisi döndürmez.
		BuildsModule.get().rotateKey.set(Keys.T);
		Workshop.replace();
		int turns = Workshop.turns();
		assertFalse(BuildControls.key(Keys.R));
		assertTrue(BuildControls.key(Keys.T));
		assertEquals((turns + 1) % 4, Workshop.turns());
		// İpuçları kapatılınca çubuk çizilmez.
		PClientConfig.get().buildsHints = false;
		RecordingGfx g = new RecordingGfx();
		BuildControls.render(g);
		assertTrue(g.calls().isEmpty(), g.calls().toString());
		PClientConfig.get().buildsHints = true;
		BuildsModule.get().rotateKey.set(Keys.R);
	}
}
