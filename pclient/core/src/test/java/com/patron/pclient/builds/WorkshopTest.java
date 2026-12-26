package com.patron.pclient.builds;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.patron.pclient.config.PClientConfig;
import com.patron.pclient.gui.BuildControls;
import com.patron.pclient.gui.BuildEditScreen;
import com.patron.pclient.gui.BuildSiteScreen;
import com.patron.pclient.platform.Keys;
import com.patron.pclient.gui.PcScreen;
import com.patron.pclient.gui.PcScreenTest;
import com.patron.pclient.module.Module;
import com.patron.pclient.PClientCore;
import com.patron.pclient.modules.BuildsModule;
import com.patron.pclient.platform.FakeGame;
import com.patron.pclient.platform.FakeTextures;
import com.patron.pclient.platform.Platform;
import com.patron.pclient.platform.RecordingGfx;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class WorkshopTest {
	@TempDir Path dir;
	private final FakeWorld world = new FakeWorld();
	/** Arka plandan gelen işler oyundaki gibi tik başında çalışır. */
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
		tick(1);
	}

	@AfterEach
	void leave() {
		game.inWorld = false;
		tick(1);
		Platform.setWorld(null);
	}

	private void tick(int n) {
		for (int i = 0; i < n; i++) {
			for (Runnable r; (r = tasks.poll()) != null; ) r.run();
			Workshop.tick();
		}
	}

	private void finish() throws InterruptedException {
		for (int i = 0; i < 500 && Workshop.working() >= 0; i++) {
			tick(1);
			Thread.sleep(4);
		}
		assertEquals(-1, Workshop.working());
	}

	/** 5x4x5 taş oda, içinde doğuya bakan bir merdiven; kapı yerinde boşluk. */
	private static Blueprint room(String extra) {
		Blueprint.Builder b = new Blueprint.Builder(5, 4, 5);
		for (int y = 0; y < 4; y++)
			for (int z = 0; z < 5; z++)
				for (int x = 0; x < 5; x++)
					if (x == 0 || x == 4 || z == 0 || z == 4 || y == 0 || y == 3) b.set(x, y, z, b.add(BlockDef.parse("stone")));
		b.set(1, 1, 1, b.add(BlockDef.parse("oak_stairs[facing=east,half=bottom]")));
		if (extra != null) b.set(2, 1, 2, b.add(BlockDef.parse(extra)));
		return b.build();
	}

	private Ghost placeRoom(String extra) {
		Workshop.place("file:oda.schem", "Oda", room(extra));
		return Workshop.ghost();
	}

	@Test
	void placedInFrontOnTheGroundAndMovedWithinTheWorld() {
		game.player = null;
		Ghost g = placeRoom(null);
		assertEquals("-2 64 3", g.x + " " + g.y + " " + g.z);
		Workshop.move(2, -500, 1);
		assertEquals("0 0 4", g.x + " " + g.y + " " + g.z);
		Workshop.move(0, 900, 0);
		assertEquals(252, g.y);
		Workshop.moveTo(10, 70, 20);
		assertEquals("8 70 18", g.x + " " + g.y + " " + g.z);
		assertEquals(0, Workshop.outside());
	}

	@Test
	void buildAndUndoLeaveTheWorldExactlyAsItWas() throws Exception {
		Ghost g = placeRoom(null);
		// Yapının yerinde dolu bir sandık, içinde kalacak bir ağaç ve değişmeyecek bir blok.
		world.set(g.x, g.y + 1, g.z, "chest");
		world.inside.put(g.x + " " + (g.y + 1) + " " + g.z, new byte[] { 1, 2, 3 });
		world.set(g.x + 2, g.y + 1, g.z + 2, "oak_log");
		world.set(g.x + 1, g.y, g.z, "stone");
		String before = world.copy();
		assertFalse(Workshop.onPlayer());
		Workshop.build();
		finish();
		assertEquals("built", Workshop.takeResult());
		assertNull(Workshop.site());
		for (int y = 0; y < 4; y++)
			for (int z = 0; z < 5; z++)
				for (int x = 0; x < 5; x++) assertEquals(g.build.at(x, y, z), world.block(g.x + x, g.y + y, g.z + z), x + "," + y + "," + z);
		assertEquals("Oda", Workshop.undoable());
		Workshop.undo();
		finish();
		assertEquals("undone", Workshop.takeResult());
		assertEquals(before, world.copy());
	}

	/** Çalışan piston bir bloğu yapının boş hücresine iter; geri alınca o da gitmeli. */
	@Test
	void undoAlsoRemovesWhatPistonsMoved() throws Exception {
		Blueprint.Builder b = new Blueprint.Builder(4, 1, 1);
		b.set(0, 0, 0, b.add(BlockDef.parse("piston[facing=east]")));
		b.set(1, 0, 0, b.add(BlockDef.parse("shroomlight")));
		Workshop.place("file:p.nbt", "Piston", b.build());
		Ghost g = Workshop.ghost();
		String before = world.copy();
		Workshop.build();
		finish();
		world.set(g.x + 2, g.y, g.z, "shroomlight");
		Workshop.undo();
		finish();
		assertEquals(before, world.copy());
	}

	@Test
	void undoIsStillThereAfterLeavingTheWorld() throws Exception {
		placeRoom(null);
		String before = world.copy();
		Workshop.build();
		finish();
		game.inWorld = false;
		tick(1);
		game.inWorld = true;
		for (int i = 0; i < 200 && Workshop.undoable() == null; i++) {
			tick(1);
			Thread.sleep(5);
		}
		Workshop.undo();
		finish();
		assertEquals(before, world.copy());
	}

	/** Başkasının sunucusunda hiçbir blok kendiliğinden konmaz. */
	@Test
	void nothingIsPlacedOnServers() {
		placeRoom(null);
		game.local = false;
		Workshop.build();
		tick(20);
		assertEquals(-1, Workshop.working());
		assertEquals(0, world.puts);
	}

	@Test
	void guideCountsWrongTurnedAndExtraBlocks() {
		Ghost g = placeRoom(null);
		Workshop.confirm();
		world.set(g.x, g.y, g.z, "stone");
		world.set(g.x + 1, g.y, g.z, "gold_block");
		world.set(g.x + 1, g.y + 1, g.z + 1, "oak_stairs[facing=west,half=bottom]");
		world.set(g.x + 2, g.y + 1, g.z + 2, "dirt");
		tick(2);
		Progress p = g.progress();
		assertTrue(p.scanned());
		assertEquals("1 1 1 1", p.finished() + " " + p.wrong() + " " + p.turned() + " " + p.extra());
		assertEquals(g.build.count(), p.total());
		for (int x = 0; x < 5; x++) for (int z = 0; z < 5; z++) world.set(g.x + x, g.y, g.z + z, "stone");
		Workshop.whole(false);
		assertEquals(0, Workshop.site().layer());
		tick(2);
		// Taban bitti: sıradaki katmana geçilir.
		assertEquals(1, Workshop.site().layer());
		List<Materials.Line> lines = Workshop.materials();
		assertEquals("stone", lines.get(0).item);
		assertEquals(25, lines.get(0).total - lines.get(0).left);
	}

	@Test
	void sitesReturnWithTheWorldAndCancelGoesBack() throws Exception {
		Files.createDirectories(dir.resolve("schematics"));
		Path sample = java.nio.file.Paths.get("src/test/resources/builds/sample.litematic");
		Files.copy(sample, dir.resolve("schematics").resolve("ev.litematic"));
		Workshop.place("file:ev.litematic", "Ev", BuildFile.read(Files.readAllBytes(sample)));
		Workshop.turn();
		Workshop.confirm();
		Workshop.layer(2);
		Ghost g = Workshop.ghost();
		String at = g.x + " " + g.y + " " + g.z;
		Workshop.replace();
		Workshop.move(40, 3, 0);
		Workshop.turn();
		assertTrue(Workshop.cancel());
		g = Workshop.ghost();
		assertEquals(at, g.x + " " + g.y + " " + g.z);
		assertEquals("1 2", Workshop.turns() + " " + Workshop.site().layer());
		game.inWorld = false;
		tick(1);
		assertNull(Workshop.site());
		game.inWorld = true;
		for (int i = 0; i < 300 && Workshop.site() == null; i++) {
			tick(1);
			Thread.sleep(5);
		}
		g = Workshop.ghost();
		assertNotNull(g);
		assertEquals(at, g.x + " " + g.y + " " + g.z);
		assertEquals("1 2 false", Workshop.turns() + " " + Workshop.site().layer() + " " + Workshop.site().placing());
		Workshop.replace();
		Workshop.remove();
		assertNull(Workshop.site());
	}

	/** Oyuncunun (0.5, 65.6, 0.5) gözünden, verilen yöne bakan kamera. */
	private static Eye looking(double x, double y, double z) {
		double n = Math.sqrt(x * x + y * y + z * z);
		x /= n;
		y /= n;
		z /= n;
		// Yukarı vektör bakışa dik olsun diye yaklaşık; ışın testleri yalnızca bakışı kullanır.
		return new Eye(0.5, 65.6, 0.5, x, y, z, 0, 1, 0, 1, 1280 / 720.0);
	}

	/** Yapı nişangahı izler, sol tıkla bırakılır; oklar bakışa göre kaydırır, tekerlek tam çentikte döndürür, yeniden yakalanır. */
	@Test
	void theGhostIsCarriedWithTheCrosshairAndDropped() {
		Ghost g = placeRoom(null);
		assertTrue(Workshop.site().carried());
		g.visible(looking(0, -0.6, 0.8));
		// Bakılan zemin hücresi (0, 64, 2): yapının yakın kenarı oraya oturur, yapı bakış yönünde uzanır.
		assertEquals("-2 64 2", g.x + " " + g.y + " " + g.z);
		g.visible(looking(0, -0.2, 0.98));
		assertTrue(g.z > 5, "uzağa bakınca uzaklaşır: " + g.z);
		// Doğuya bakınca yapı doğuya uzanır.
		g.visible(looking(0.8, -0.6, 0));
		assertEquals("2 64 -2", g.x + " " + g.y + " " + g.z);
		// Gökyüzüne bakınca yerinde kalır.
		g.visible(looking(0, 1, 0.01));
		assertEquals("2 64 -2", g.x + " " + g.y + " " + g.z);
		// Yarım çentikler birikir; bir tam çentikte bir kez döner (eskiden her küçük olay bir adım sayılırdı).
		int turns = Workshop.turns();
		assertTrue(BuildControls.scroll(0.4));
		assertTrue(BuildControls.scroll(0.4));
		assertEquals(turns, Workshop.turns());
		BuildControls.scroll(0.4);
		assertEquals((turns + 3) % 4, Workshop.turns());
		g = Workshop.ghost();
		g.visible(looking(0.8, -0.6, 0));
		assertTrue(BuildControls.click(Keys.MOUSE_LEFT));
		assertFalse(Workshop.site().carried());
		assertTrue(game.calls.contains("chime"));
		String at = g.x + " " + g.y + " " + g.z;
		g.visible(looking(0, -0.6, 0.8));
		assertEquals(at, g.x + " " + g.y + " " + g.z);
		// Doğuya bakarken "ileri" doğu, "sağ" güneydir; tekerlek bırakılmış yapıyı döndürmez, oyuna kalır.
		g.visible(looking(1, 0, 0));
		int x = g.x, z = g.z;
		BuildControls.key(Keys.UP);
		BuildControls.key(Keys.RIGHT);
		BuildControls.key(Keys.PAGE_UP);
		assertEquals("1 1 1", g.x - x + " " + (g.y - 64) + " " + (g.z - z));
		assertFalse(BuildControls.scroll(1));
		// Sağ tık yerleştirirken oyuna kalır; yapıya bakıp sol tıklayınca yeniden yakalanır.
		assertFalse(BuildControls.click(Keys.MOUSE_RIGHT));
		Workshop.moveTo(0, 64, 5);
		g.visible(looking(0, 0, 1));
		assertTrue(Workshop.aimsAtGhost());
		assertTrue(BuildControls.click(Keys.MOUSE_LEFT));
		assertTrue(Workshop.site().carried());
		g.visible(looking(0, 1, 0.01));
		assertFalse(Workshop.aimsAtGhost());
		// Enter yeri onaylar: kendi dünyasında nasıl kurulacağı sorulur.
		assertTrue(BuildControls.key(Keys.ENTER));
		assertFalse(Workshop.site().carried());
	}

	/** Rehberde sağ tık nişangahın gösterdiği eksik bloğu koyar; hayatta kipinde eşyası yoksa söyler, oyuncunun içine koymaz. */
	@Test
	void easyPlacePutsTheMissingBlockUnderTheCrosshair() {
		Ghost g = placeRoom(null);
		Workshop.drop();
		Workshop.moveTo(0, 64, 5);
		Workshop.confirm();
		g = Workshop.ghost();
		assertEquals("-2 64 3", g.x + " " + g.y + " " + g.z);
		tick(3);
		game.items.put("minecraft:stone", new com.patron.pclient.platform.ItemInfo("stone", false, false, 0, 0, 1, "Stone"));
		game.items.put("stone", game.items.get("minecraft:stone"));
		Eye e = looking(0, -1.1, 3);
		g.visible(e);
		world.creative = true;
		assertTrue(BuildControls.click(Keys.MOUSE_RIGHT));
		assertEquals(Arrays.asList("0 64 3 stone"), world.placed);
		assertEquals(1, world.swings);
		// Kapalıyken tıklama oyuna kalır.
		PClientConfig.get().buildsEasyPlace = false;
		g.visible(looking(1, -1.1, 3));
		assertFalse(BuildControls.click(Keys.MOUSE_RIGHT));
		PClientConfig.get().buildsEasyPlace = true;
		// Hayatta kipinde eşya yok: konmaz, oyuncuya söylenir.
		world.creative = false;
		world.carried = 0;
		assertTrue(BuildControls.click(Keys.MOUSE_RIGHT));
		assertEquals(1, world.placed.size());
		assertTrue(game.calls.stream().anyMatch(c -> c.startsWith("actionbar ")), game.calls.toString());
		// Eşyası varken bir tane harcanır.
		world.carried = 5;
		BuildControls.click(Keys.MOUSE_RIGHT);
		assertEquals(2, world.placed.size());
		assertTrue(world.placed.get(1).endsWith(" -1"), world.placed.toString());
		// Oyuncunun durduğu hücreye konmaz.
		Workshop.remove();
		Workshop.place("file:oda.schem", "Oda", room(null));
		Workshop.drop();
		Workshop.moveTo(0, 64, 0);
		Workshop.confirm();
		tick(3);
		g = Workshop.ghost();
		g.visible(looking(0, -1, 0.01));
		assertFalse(BuildControls.click(Keys.MOUSE_RIGHT));
		assertEquals(2, world.placed.size());
	}

	/** Yerleştirme ekranı çizilir; düğmeler taşır, döndürür, onaylar ve "Hemen kur" kurar. */
	@Test
	void theScreenAdjustsAndBuilds() throws Exception {
		Ghost g = placeRoom(null);
		g.visible(new Eye(0.5, 84, 5.5, 0, -1, 0, 0, 0, 1, 1, 1280 / 720.0));
		BuildSiteScreen s = new BuildSiteScreen();
		s.resize(640, 360);
		s.render(new RecordingGfx(), 0, 0);
		int y = g.y;
		s.keyPressed(Keys.PAGE_UP, 0, 0);
		assertEquals(y + 1, g.y);
		int turns = Workshop.turns();
		s.keyPressed(Keys.R, 0, 0);
		assertEquals((turns + 1) % 4, Workshop.turns());
		g = Workshop.ghost();
		press(s, "CONFIRM");
		assertTrue(Workshop.site().placing());
		press(s, "BUILD NOW");
		assertTrue(Workshop.working() >= 0);
		s.render(new RecordingGfx(), 0, 0);
		finish();
		s.render(new RecordingGfx(), 0, 0);
		press(s, "Undo");
		finish();
		s.render(new RecordingGfx(), 0, 0);
		placeRoom(null);
		Workshop.confirm();
		Workshop.layer(1);
		tick(2);
		s = new BuildSiteScreen();
		s.resize(427, 240);
		s.render(new RecordingGfx(), 300, 100);
		// Blok değiştirme ekranı: ağaç türü ve blok listesi çizilir.
		BuildEditScreen edit = new BuildEditScreen(s);
		edit.resize(640, 360);
		edit.render(new RecordingGfx(), 0, 0);
		edit.render(new RecordingGfx(), 320, 200);
	}

	/** Yazısı verilen düğmeye tıklar. */
	private static void press(PcScreen s, String... labels) {
		RecordingGfx g = new RecordingGfx();
		s.render(g, 0, 0);
		for (String label : labels) {
			int[] at = g.spacedAt(label);
			for (String c : g.calls) if (c.startsWith("text " + label + " ")) {
				String[] p = c.substring(6 + label.length()).split(" ");
				at = new int[] { Integer.parseInt(p[0]), Integer.parseInt(p[1]) };
			}
			if (at == null) continue;
			s.mouseClicked(at[0] + 2, at[1] + 3, 1);
			s.mouseReleased(at[0] + 2, at[1] + 3, 1);
			return;
		}
		throw new AssertionError("düğme yok: " + Arrays.toString(labels));
	}

	@Test
	void eyeRaysFollowTheCamera() {
		Eye e = new Eye(0.5, 10.5, 0.5, 0, 0, 1, 0, 1, 0, 1, 2);
		assertArrayEquals(new double[] { 0, 0, 1 }, e.ray(0.5, 0.5), 1e-9);
		// Güneye bakınca sağ taraf batıdır.
		assertTrue(e.ray(1, 0.5)[0] < -0.8);
		assertTrue(e.ray(0.5, 0)[1] > 0.7);
		List<String> cells = new ArrayList<>();
		e.walk(new double[] { 0, -0.6, 0.8 }, 3, (x, y, z, face) -> {
			cells.add(x + "," + y + "," + z);
			return false;
		});
		assertEquals(Arrays.asList("0,10,0", "0,10,1", "0,9,1", "0,9,2", "0,8,2"), cells);
	}

	@Test
	void materialsAreCountedAsItems() {
		Blueprint.Builder b = new Blueprint.Builder(6, 2, 1);
		b.set(0, 0, 0, b.add(BlockDef.parse("oak_door[half=lower]")));
		b.set(0, 1, 0, b.add(BlockDef.parse("oak_door[half=upper]")));
		b.set(1, 0, 0, b.add(BlockDef.parse("stone_slab[type=double]")));
		b.set(2, 0, 0, b.add(BlockDef.parse("wall_torch[facing=east]")));
		b.set(3, 0, 0, b.add(BlockDef.parse("potted_poppy")));
		List<String> out = new ArrayList<>();
		for (Materials.Line l : Materials.of(b.build(), null)) out.add(l.item + "=" + l.total);
		assertEquals(Arrays.asList("stone_slab=2", "flower_pot=1", "oak_door=1", "poppy=1", "torch=1"), out);
	}

	@Test
	void catalogRefusesUnsafeEntries() {
		String one = "{\"id\":\"84\",\"name\":\"Ev\",\"cat\":\"house\",\"size\":[11,9,10],\"blocks\":410,\"top\":false,\"author\":\"a\",\"pack\":\"p\",\"license\":\"MIT\",\"slug\":\"s\",\"url\":\"https://modrinth.com/x\",\"fit\":{\"1.8.9\":[129,0]}}";
		Catalog.Entry old = Catalog.parse("[" + one + "," + one.replace("\"84\"", "\"85\"").replace("false", "true") + "]", "1.8.9").get(1);
		assertEquals("84 68", old.id + " " + old.fit());
		assertEquals(100, Catalog.parse("[" + one + "]", "26.3").get(0).fit());
		for (String bad : new String[] { one.replace("\"84\"", "\"../x\""), one.replace("https:", "file:") })
			org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class, () -> Catalog.parse("[" + bad + "]", "26.3"));
	}

	@Test
	void largeBuildsAreDownloadedOnceAndChecked(@org.junit.jupiter.api.io.TempDir Path dir) throws Exception {
		byte[] good = { 1, 2, 3 };
		String sha = Catalog.sha256(good), other = Catalog.sha256(new byte[] { 9 });
		int[] asked = { 0 };
		com.sun.net.httpserver.HttpServer server = com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress("127.0.0.1", 0), 0);
		server.createContext("/build-catalog/build/", x -> {
			asked[0]++;
			x.sendResponseHeaders(200, good.length);
			x.getResponseBody().write(good);
			x.close();
		});
		server.start();
		try {
			String site = "http://127.0.0.1:" + server.getAddress().getPort();
			Path file = Catalog.large(dir, site, sha);
			assertEquals(file, Catalog.large(dir, site, sha));
			assertEquals(1, asked[0]);
			// Diskte bozulan dosya yeniden iner; özeti tutmayan hiç yazılmaz.
			Files.write(file, new byte[] { 7 });
			assertEquals(3, Files.size(Catalog.large(dir, site, sha)));
			org.junit.jupiter.api.Assertions.assertThrows(java.io.IOException.class, () -> Catalog.large(dir, site, other));
			assertEquals(false, Files.exists(dir.resolve(other + ".litematic")));
		} finally {
			server.stop(0);
		}
	}

	@Test
	void miniatureDrawsTheBuild() {
		int[] out = new int[80 * 60];
		new Miniature(room("chest[facing=north]")).draw(out, 80, 60, 0.6f, 0.5f, 1, true);
		int drawn = 0;
		for (int c : out) if (c >>> 24 > 200) drawn++;
		assertTrue(drawn > 600, "çizilen nokta: " + drawn);
		assertEquals(0, out[0] >>> 24);
	}
}
