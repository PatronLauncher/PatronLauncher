package com.patron.pclient.builds;

import com.patron.pclient.gui.BuildScreen;
import com.patron.pclient.gui.BuildSiteScreen;
import com.patron.pclient.gui.BuildsScreen;
import com.patron.pclient.gui.PcScreen;
import com.patron.pclient.platform.Platform;
import com.patron.pclient.platform.WorldPort;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Yalnızca geliştirme: -Pdevghost=<klasör> verilirse yapı atölyesi gerçek dünyada baştan sona denenir. Katalog açılır; klasördeki
 * her yapı fareyle taşınır, hemen kurulur, geri alınır ve alanın birebir eski haline döndüğüne bakılır; sonra rehber gösterilir.
 * Bütün sürüm katmanları aynı sahneyi oynatır; normal oyunda hiçbir şey yapmaz.
 */
public final class DevGhost {
	/** Sahnenin oyundan istediği işler. */
	public interface Game {
		void command(String command);

		void shot(String name);

		void note(String text);

		int fps();

		/** Düz dünyada ilk boş katman. */
		int ground();

		void quit();
	}

	private static final String DIR = System.getProperty("pclient.devghost");

	private static File[] files;
	/** -1: katalog ekranları; sonra yapılar. */
	private static int file = -1, step, since;
	private static Blueprint build;
	private static Ghost ghost;
	private static PcScreen screen;
	private static int[] area;
	private static volatile String[] after;
	/** Geri almadan önce ve sonra alandaki her hücrenin özeti (büyük yapılarda metin belleği taşırır). */
	private static volatile int[] before, again;
	private static long started;

	private DevGhost() {}

	public static boolean active() { return DIR != null; }

	/** Dünyaya girildikten sonra her tikte. */
	public static void tick(Game game, int tick) {
		if (tick < 60) return;
		if (files == null) {
			files = new File(DIR).listFiles((d, n) -> !n.endsWith(".txt"));
			Arrays.sort(files);
			for (String c : new String[] { "time set 6000", "gamemode spectator @a", "gamerule randomTickSpeed 0", "gamerule random_tick_speed 0" }) game.command(c);
			// Bazı sürümlerde doğma yeri uzaktır: bloklar konmadan önce alan yüklensin.
			look(game, -2, game.ground() + 9, 0.5, 20, game.ground() + 2, 0.5);
		}
		since++;
		try {
			if (file < 0) catalog(game);
			else if (file < files.length) scene(game, files[file].getName().replaceFirst("\\..*", ""));
			else game.quit();
		} catch (IOException | RuntimeException e) {
			Platform.log().error("devghost", e);
			game.note("HATA: " + e);
			file++;
			step = since = 0;
		}
	}

	private static void next() {
		step++;
		since = 0;
	}

	private static void show(PcScreen s) {
		screen = s;
		Platform.screens().open(s);
	}

	private static void click(double x, double y) {
		screen.mouseClicked(x, y, 1);
		screen.mouseReleased(x, y, 1);
	}

	private static void catalog(Game game) {
		switch (step) {
			case 0:
				show(new BuildsScreen(null));
				next();
				break;
			case 1:
				if (since < 100) return;
				game.note("katalog " + Catalog.state() + " " + Catalog.entries().size());
				game.shot("0-katalog");
				next();
				break;
			case 2:
				if (since < 4) return;
				if (Catalog.entries().isEmpty()) since = 1000;
				else {
					// Ayrı dosyada duran en büyük yapı: açılırken getirilir.
					Catalog.Entry e = Catalog.entries().get(0);
					for (Catalog.Entry o : Catalog.entries()) if (o.sha != null && o.blocks > e.blocks) e = o;
					game.note("açılan " + e.name + ", " + e.blocks + " blok");
					show(new BuildScreen(e, new BuildsScreen(null)));
				}
				next();
				break;
			case 3:
				if (since < 60) return;
				game.shot("0-yapi");
				next();
				break;
			default:
				if (since < 4) return;
				Platform.screens().open(null);
				file = step = since = 0;
		}
	}

	private static void scene(Game game, String name) throws IOException {
		final WorldPort port = Platform.world();
		int w = screen == null ? 0 : screen.width, h = screen == null ? 0 : screen.height, g = game.ground();
		switch (step) {
			case 0:
				build = BuildFile.read(Files.readAllBytes(files[file].toPath()));
				game.note(String.format(Locale.ROOT, "%s %dx%dx%d, %d blok", name, build.sx, build.sy, build.sz, build.count()));
				// Yapının geleceği yerde eski şeyler: geri alınca hepsi aynı olmalı.
				boolean old = game.ground() < 50 && Platform.game().minecraftVersion().startsWith("1.8") || Platform.game().minecraftVersion().startsWith("1.12");
				boolean before1205 = Platform.game().minecraftVersion().matches("1\\.(1\\d|20(\\.[1-4])?)(\\..*)?");
				for (int i = 8; i < 40; i += 4) {
					game.command("setblock " + i + " " + g + " 0 minecraft:chest" + (old ? " 2 replace {Items:[{Slot:3b,id:\"minecraft:diamond\",Count:5b}]}" : (before1205 ? "{Items:[{Slot:3b,id:\"minecraft:diamond\",Count:5b}]}" : "{Items:[{Slot:3b,id:\"minecraft:diamond\",count:5}]}")));
					game.command("setblock " + (i + 1) + " " + g + " 2 minecraft:" + (old ? "torch 5" : "torch"));
					game.command("setblock " + (i + 2) + " " + (g - 1) + " 1 minecraft:water");
				}
				look(game, -2, g + 9, 0.5, 20, g + 2, 0.5);
				next();
				break;
			case 1:
				if (since < 30) return;
				// Oyuncu katalogdan "Yerleştir" der: yapı nişangahı izler, ekran kapalıdır.
				Workshop.place("file:" + files[file].getName(), name, build);
				Platform.screens().open(null);
				screen = null;
				next();
				break;
			case 2:
				if (since < 60) return;
				game.note(name + " taşınıyor " + Workshop.site().carried() + ", en uzun kare payı " + Workshop.ghost().longest() / 1e6 + " ms, " + game.fps() + " FPS");
				game.shot(name + "-1-tasiniyor");
				next();
				break;
			case 3:
				if (since < 4) return;
				// Tekerleğin yarım çentikleri birikir; sol tık bırakır, ok tuşu bakışa göre kaydırır.
				com.patron.pclient.gui.BuildControls.scroll(0.5);
				com.patron.pclient.gui.BuildControls.scroll(0.5);
				ghost = Workshop.ghost();
				int x = ghost.x, z = ghost.z;
				com.patron.pclient.gui.BuildControls.click(com.patron.pclient.platform.Keys.MOUSE_LEFT);
				com.patron.pclient.gui.BuildControls.key(com.patron.pclient.platform.Keys.UP);
				game.note(name + " döndü " + Workshop.turns() + ", bırakıldı " + !Workshop.site().carried() + ", ileri " + (ghost.x - x) + "," + (ghost.z - z));
				next();
				break;
			case 4:
				if (since < 30) return;
				game.shot(name + "-2-birakildi");
				show(new BuildSiteScreen());
				next();
				break;
			case 5:
				if (since < 40) return;
				game.shot(name + "-3-panel");
				// Blok değiştirme: bütün ahşap ladine döner.
				java.util.Map<String, String> wood = new java.util.HashMap<>();
				Blueprint original = Workshop.site().original();
				for (int i = 1; i < original.palette.length; i++) {
					String b = original.palette[i].name, to = Families.WOOD.equals(Families.family(b)) ? Families.swap(b, "spruce", port::has) : null;
					if (to != null && !to.equals(b)) wood.put(b, to);
				}
				Workshop.swap(wood);
				show(new com.patron.pclient.gui.BuildEditScreen(new BuildSiteScreen()));
				next();
				break;
			case 6:
				if (since < 60) return;
				game.note(name + " değişen blok türü " + Workshop.site().swaps().size());
				game.shot(name + "-4-duzenle");
				Workshop.unswapAll();
				show(new BuildSiteScreen());
				next();
				break;
			default:
				scene2(game, name, port, w, h, g);
		}
	}

	private static void scene2(Game game, String name, final WorldPort port, int w, int h, int g) throws IOException {
		switch (step) {
			case 7:
				if (since < 4) return;
				ghost = Workshop.ghost();
				for (int n = 0; n < 20 && Workshop.onPlayer(); n++) Workshop.move(4, 0, 0);
				area = new int[] { ghost.x - 2, ghost.y - 2, ghost.z - 2, ghost.x + ghost.build.sx + 2, ghost.y + ghost.build.sy + 2, ghost.z + ghost.build.sz + 2 };
				before = again = null;
				after = null;
				final Object level = port.level();
				port.server(() -> before = copy(port, level));
				// Onay: kendi dünyasında nasıl kurulacağı sorulur.
				screen.keyPressed(com.patron.pclient.platform.Keys.ENTER, 0, 0);
				next();
				break;
			case 8:
				if (since < 10 || before == null) return;
				game.shot(name + "-5-nasil");
				next();
				break;
			case 9:
				if (since < 4) return;
				game.note(name + " içinde duruyor: " + Workshop.onPlayer());
				started = System.nanoTime();
				click(w / 2.0 - 100, h - 64);
				if (Workshop.working() < 0) game.note(name + " KURULUM BAŞLAMADI");
				next();
				break;
			case 10:
				if (since == 3 && Workshop.working() >= 0) game.shot(name + "-6-kuruluyor");
				if (Workshop.working() >= 0) return;
				game.note(String.format(Locale.ROOT, "%s kuruldu %.2f sn", name, (System.nanoTime() - started) / 1e9));
				final Ghost was = ghost;
				final Object there = port.level();
				port.server(() -> after = wrong(port, there, was));
				next();
				break;
			case 11:
				if (since < 40 || after == null) return;
				game.note(name + " kurulumda farklı " + after.length + " " + Arrays.toString(Arrays.copyOf(after, Math.min(4, after.length))));
				after = null;
				game.shot(name + "-7-kuruldu");
				next();
				break;
			case 12:
				if (since < 4) return;
				started = System.nanoTime();
				click((w - Math.min(w - 16, 320)) / 2.0 + 60, h - 28);
				if (!Workshop.undoing()) game.note(name + " GERİ ALMA BAŞLAMADI");
				next();
				break;
			case 13:
				if (Workshop.working() >= 0) return;
				game.note(String.format(Locale.ROOT, "%s geri alındı %.2f sn", name, (System.nanoTime() - started) / 1e9));
				final Object now = port.level();
				port.server(() -> again = copy(port, now));
				next();
				break;
			case 14:
				if (since < 30 || again == null) return;
				int bad = 0;
				String first = "";
				int dy = area[4] - area[1], dz = area[5] - area[2];
				for (int i = 0; i < before.length; i++) if (before[i] != again[i] && bad++ == 0) first = (area[0] + i / (dy * dz)) + " " + (area[1] + i % dy) + " " + (area[2] + i / dy % dz);
				game.note(name + " geri almadan sonra farklı " + bad + " / " + before.length + " " + first);
				game.shot(name + "-8-geri");
				next();
				break;
			case 15:
				if (since < 4) return;
				// Kendisi kurma: ilk katmanın yarısı doğru, birkaçı yanlış.
				Workshop.place("file:" + files[file].getName(), name, build);
				Workshop.confirm();
				ghost = Workshop.ghost();
				final Object base = port.level();
				final Ghost guide = ghost;
				port.server(() -> start(port, base, guide));
				Workshop.layer(1);
				screen = new BuildSiteScreen();
				Platform.screens().open(screen);
				next();
				break;
			case 16:
				if (since < 80) return;
				Progress p = ghost.progress();
				game.note(name + " rehber " + p.finished() + "/" + p.total() + " yanlış " + p.wrong() + " yön " + p.turned() + " fazla " + p.extra());
				game.shot(name + "-9-rehber");
				next();
				break;
			case 17:
				if (since < 4) return;
				Platform.screens().open(null);
				// İlerleme ve malzeme listesi HUD'da isteğe bağlı: görüntü için ikisi de açılır.
				com.patron.pclient.module.ModuleManager.get(com.patron.pclient.modules.BuildsModule.class).setEnabled(true);
				com.patron.pclient.module.ModuleManager.get(com.patron.pclient.modules.BuildMaterialsModule.class).setEnabled(true);
				look(game, ghost.x - 2, g + 2, ghost.z + ghost.build.sz / 2.0, ghost.x + 1, g + 1.35, ghost.z + ghost.build.sz / 2.0);
				next();
				break;
			case 18:
				if (since < 30) return;
				Progress.Target t = Workshop.target();
				game.note(name + " hedef " + (t == null ? "yok" : t.want + (t.wrong ? " yanlış" : "") + (t.turned ? " yön" : "") + (t.extra ? " fazla" : "")));
				game.shot(name + "-a-hud");
				next();
				break;
			case 19:
				if (since < 4) return;
				// İkinci yapı yanına: çoklu yapı seçici panelde görünür.
				Workshop.place("file:" + files[file].getName(), name + " 2", build);
				Workshop.moveTo(ghost.x + ghost.build.sx + 3, ghost.y, ghost.z);
				Workshop.confirm();
				look(game, ghost.x - 6, g + 12, ghost.z - 8, ghost.x + ghost.build.sx, g + 2, ghost.z + ghost.build.sz / 2.0);
				screen = new BuildSiteScreen();
				Platform.screens().open(screen);
				next();
				break;
			case 20:
				if (since < 40) return;
				game.note(name + " yapı sayısı " + Workshop.sites().size());
				game.shot(name + "-b-iki-yapi");
				Workshop.startEdit();
				screen = new BuildSiteScreen();
				Platform.screens().open(screen);
				next();
				break;
			case 21:
				if (since < 20) return;
				game.note(name + " düzenleniyor " + Workshop.site().editing());
				game.shot(name + "-c-duzenleme");
				Workshop.finishEdit();
				show(new com.patron.pclient.gui.BuildSettingsScreen(null));
				next();
				break;
			case 22:
				if (since < 20) return;
				game.shot(name + "-d-ayarlar");
				Platform.screens().open(null);
				while (Workshop.sites().size() > 1) Workshop.remove();
				next();
				break;
			default:
				if (since < 4) return;
				Workshop.remove();
				final Object last = port.level();
				port.server(() -> {
					for (int y = guideY(); y < guideY() + 2; y++)
						for (int cx = 0; cx < ghost.build.sx; cx++)
							for (int cz = 0; cz < ghost.build.sz; cz++) put(port, last, ghost.x + cx, y, ghost.z + cz, port.state(BlockDef.AIR));
				});
				file++;
				step = since = 0;
		}
	}

	private static int guideY() { return ghost.y; }

	private static void put(WorldPort port, Object level, int x, int y, int z, Object state) {
		try {
			port.put(level, x, y, z, state, null);
		} catch (IOException e) {
			Platform.log().error("devghost", e);
		}
	}

	private static void start(WorldPort port, Object level, Ghost g) {
		int n = 0;
		for (int cx = 0; cx < g.build.sx; cx++)
			for (int cz = 0; cz < g.build.sz; cz++) {
				Object want = g.states[g.build.get(cx, 0, cz)];
				if (want == null || cx > g.build.sx / 2) continue;
				put(port, level, g.x + cx, g.y, g.z + cz, ++n % 9 == 0 ? port.state(BlockDef.parse("gold_block")) : want);
			}
	}

	private static int[] copy(WorldPort port, Object level) {
		int[] out = new int[(area[3] - area[0]) * (area[4] - area[1]) * (area[5] - area[2])];
		int i = 0;
		try {
			for (int x = area[0]; x < area[3]; x++)
				for (int z = area[2]; z < area[5]; z++)
					for (int y = area[1]; y < area[4]; y++) {
						Object s = port.at(level, x, y, z);
						byte[] in = s == null ? null : port.contents(level, x, y, z);
						out[i++] = (s == null ? "-" : port.write(s)).hashCode() * 31 + (in == null ? 0 : Arrays.hashCode(in));
					}
		} catch (IOException e) {
			Platform.log().error("devghost", e);
		}
		return out;
	}

	private static String[] wrong(WorldPort port, Object level, Ghost g) {
		List<String> out = new ArrayList<>();
		for (int x = 0; x < g.build.sx; x++)
			for (int z = 0; z < g.build.sz; z++)
				for (int y = 0; y < g.build.sy; y++) {
					Object want = g.states[g.build.get(x, y, z)];
					if (want == null) continue;
					Object is = port.at(level, g.x + x, g.y + y, g.z + z);
					if (is != want) out.add(port.write(want) + " yerine " + (is == null ? "-" : port.write(is)));
				}
		return out.toArray(new String[0]);
	}

	/** Gözü verilen yere koyup hedefe çevirir. */
	private static void look(Game game, double x, double y, double z, double tx, double ty, double tz) {
		double dx = tx - x, dy = ty - y, dz = tz - z;
		game.command(String.format(Locale.ROOT, "tp @p %.2f %.2f %.2f %.1f %.1f", x, y - 1.62, z,
			Math.toDegrees(Math.atan2(-dx, dz)), -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz)))));
	}
}
