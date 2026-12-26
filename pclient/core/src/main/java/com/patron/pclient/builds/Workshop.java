package com.patron.pclient.builds;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.patron.pclient.L;
import com.patron.pclient.config.PClientConfig;
import com.patron.pclient.platform.Async;
import com.patron.pclient.platform.Game;
import com.patron.pclient.platform.ItemInfo;
import com.patron.pclient.platform.Platform;
import com.patron.pclient.platform.WorldPort;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

/**
 * Yapı atölyesinin oyundaki hali: dünyada duran yapılar (aynı anda birden çok), seçili olanın yerleştirilmesi, oyuncunun kendisinin
 * kurması, kolay yerleştirme, yapının dünyada düzenlenmesi, kendi dünyasında hemen kurma ve geri alma. Yerler dünya ve boyut
 * başına saklanır: oyuna yeniden girince kaldığı yerden sürer. Ana iş parçacığında.
 */
public final class Workshop {
	/** Dünyada duran bir yapı. */
	public static final class Site {
		/** "catalog:84" ya da "file:klasör/ev.schem" (schematics klasörüne göre). */
		public final String source, name;
		/** Dosyadaki yapı; dünyada düzenlendiyse düzenlenmiş hali (dönüşü ve blok değişiklikleri içine işlenmiş). */
		Blueprint original;
		/** Düzenlenmiş halin dosyası (builds/edits altında); düzenlenmediyse null. */
		String editFile;
		int turns;
		boolean mirror;
		/** Henüz onaylanmadı: taşınabilir. */
		boolean placing = true;
		/** Gösterilen en üst katman; whole: bütün katmanlar. auto: katman bitince sonrakine geçilir. */
		int layer;
		boolean whole = true, auto = true;
		/** Yeri değiştirilirken önceki hali {x, y, z, dönüş, ayna, katman (-1: hepsi)}; ilk yerleştirmede null. */
		int[] before;
		/** Yerleştirirken yapı nişangahı izliyor: oyuncu yürüyüp bakındıkça baktığı yere gelir. lift: zeminin üstüne ek yükseklik. */
		boolean carried;
		int lift;
		/** Blok değişiklikleri: blok adı → yeni ad (boş: o blok konmaz). */
		final Map<String, String> swaps = new TreeMap<>();
		private Blueprint edited;
		Ghost ghost;
		boolean completed;
		/** Yapı dünyada düzenleniyor: tıklamalar yapının kendisini değiştirir. history: geri almak için önceki haller. */
		boolean editing;
		final ArrayDeque<Blueprint> history = new ArrayDeque<>();
		/** Kayıttaki kimliği: dünyaya girer girmez konan yapı, kayıttan geri gelenlerle karışmasın. */
		String id = UUID.randomUUID().toString().substring(0, 8);

		Site(String source, String name, Blueprint original) {
			this.source = source;
			this.name = name;
			this.original = original;
		}

		/** Değişiklikleri uygulanmış, döndürülmemiş yapı. */
		public Blueprint edited() { return edited != null ? edited : (edited = original.swapped(swaps)); }

		/** Değişikliklerden önceki yapı (dünyada düzenlendiyse düzenlenmiş hali). */
		public Blueprint original() { return original; }

		public Map<String, String> swaps() { return Collections.unmodifiableMap(swaps); }

		Blueprint shaped() { return edited().turned(turns, mirror); }

		public Ghost ghost() { return ghost; }

		public boolean carried() { return carried; }

		public boolean placing() { return placing; }

		public int layer() { return layer; }

		public boolean whole() { return whole; }

		public boolean auto() { return auto; }

		public boolean editing() { return editing; }

		/** Yapı dünyada düzenlendi mi (dosyasından farklı). */
		public boolean modified() { return editFile != null || editing && !history.isEmpty(); }

		public boolean canUndoEdit() { return !history.isEmpty(); }

		/** Gösterilen katmanların üstü (dahil değil). */
		int top() { return whole || editing ? ghost.build.sy : layer + 1; }
	}

	/** Dünyaya girince, hayalet geri konmadan önce bekleme (tik). */
	private static final int SETTLE = 40;
	/** Taşınan, seçili (birden çok yapı varken) ve düzenlenen yapının çerçevesi. */
	private static final int FRAME = 0xE0FFFFFF, SELECTED = 0x90FFD36B, EDITING = 0xE0FFB454;
	/** Bir dünyada en çok bu kadar yapı. */
	public static final int MAX_SITES = 16;
	/** Düzenlemede geri alınabilecek adım sayısı. */
	private static final int HISTORY = 40;

	private static final List<Site> sites = new ArrayList<>();
	/** Seçili yapı: panel, tuşlar ve ilerleme kutusu bunu yönetir. */
	private static Site site;
	private static BuildJob job;
	private static Site jobSite;
	/** Yapıların konduğu dünya ve boyut; dünyada değilken null. */
	private static String world;
	private static int inWorld;
	private static boolean restored;
	private static Undo.Info undo;
	/** Bitmiş işin sonucu, ekran okuyana kadar: "built", "undone" ya da "failed". */
	private static String result;
	private static List<Materials.Line> materials;
	private static int materialsAt;
	/** Düzenlerken orta tıkla kopyalanan blok: elde blok yokken sağ tık bunu ekler. */
	private static BlockDef brush;

	static {
		Ghost.follow(Workshop::follow);
	}

	private Workshop() {}

	// --- Durum ---

	/** Bu sürümde dünyaya yapı yerleştirilebiliyor mu. */
	public static boolean supported() { return Platform.world() != null; }

	/** Seçili yapı; dünyada yapı yoksa null. */
	public static Site site() { return site; }

	/** Bu dünyadaki bütün yapılar, yerleştirme sırasıyla. */
	public static List<Site> sites() { return Collections.unmodifiableList(sites); }

	public static Ghost ghost() { return site == null ? null : site.ghost; }

	/** Kendi dünyasında mı: yapı hemen kurulabilir. Başkasının sunucusunda yalnızca gösterilir. */
	public static boolean ownWorld() { return supported() && Platform.game().inWorld() && Platform.game().isLocalServer(); }

	/** Süren kurma ya da geri almanın ilerlemesi (0–1); yoksa -1. */
	public static float working() { return job == null ? -1 : job.part(); }

	public static boolean undoing() { return job != null && job.undo; }

	/** Geri alınabilecek son kurulumun adı; yoksa null. */
	public static String undoable() { return job == null && undo != null ? undo.name : null; }

	public static String takeResult() {
		String r = result;
		result = null;
		return r;
	}

	// --- Seçim ---

	/** Yapıyı seçer: panel, tuşlar ve ilerleme kutusu bundan sonra onu yönetir. */
	public static void select(Site s) {
		if (s == null || !sites.contains(s) || s == site) return;
		if (site != null && site.carried) drop();
		if (site != null && site.editing) finishEdit();
		site = s;
		materials = null;
		frames();
		save();
	}

	/** Sıradaki (dir 1) ya da önceki (-1) yapı. */
	public static void selectNext(int dir) {
		if (sites.size() < 2 || site == null) return;
		int at = sites.indexOf(site);
		select(sites.get(Math.floorMod(at + dir, sites.size())));
	}

	/** Nişangahın gösterdiği yapı (en yakını); hiçbirine bakmıyorsa null. */
	public static Site aimed() {
		Eye e = Ghost.eye();
		Site best = null;
		double near = Double.MAX_VALUE;
		for (Site s : sites) {
			double t = s.ghost == null || e == null ? -1 : hitBox(s.ghost, e);
			if (t >= 0 && t < near) {
				near = t;
				best = s;
			}
		}
		return best;
	}

	/** Bakış ışınının yapının kutusuna girdiği uzaklık; değmiyorsa -1. */
	static double hitBox(Ghost g, Eye e) {
		double[] o = { e.x - g.x, e.y - g.y, e.z - g.z }, d = { e.lookX, e.lookY, e.lookZ }, size = { g.build.sx, g.build.sy, g.build.sz };
		double near = 0, far = AIM;
		for (int i = 0; i < 3; i++) {
			if (Math.abs(d[i]) < 1e-9) {
				if (o[i] < 0 || o[i] > size[i]) return -1;
				continue;
			}
			double a = -o[i] / d[i], b = (size[i] - o[i]) / d[i];
			near = Math.max(near, Math.min(a, b));
			far = Math.min(far, Math.max(a, b));
		}
		return near <= far ? near : -1;
	}

	/** Çerçeveler: taşınan ve yeri seçilen yapı beyaz, düzenlenen turuncu, birden çok yapı varken seçili olan sarı. */
	private static void frames() {
		for (Site s : sites) {
			if (s.ghost == null) continue;
			int frame = 0;
			if (s.editing) frame = EDITING;
			else if (s.placing) frame = s == site ? FRAME : 0x60FFFFFF;
			else if (s == site && sites.size() > 1) frame = SELECTED;
			s.ghost.frame(frame);
		}
	}

	// --- Yerleştirme ---

	/** Yapıyı oyuncunun önüne koyar ve seçer; ilk karede nişangahın gösterdiği yere geçer. Dünyadaki diğer yapılar yerinde kalır. */
	public static boolean place(String source, String name, Blueprint build) {
		Game g = Platform.game();
		int[] at = g.playerBlockPos();
		if (at == null || !supported()) return false;
		if (sites.size() >= MAX_SITES) {
			g.actionBar(L.t("builds.tooMany", MAX_SITES));
			return false;
		}
		if (site != null && site.carried) drop();
		if (site != null && site.editing) finishEdit();
		Site s = new Site(source, name, build);
		sites.add(s);
		site = s;
		double yaw = Math.toRadians(g.player() == null ? 0 : g.player().yaw());
		int dx = (int) Math.round(-Math.sin(yaw)), dz = (int) Math.round(Math.cos(yaw)), gap = Math.max(3, Math.min(20, Math.max(build.sx, build.sz) / 3)), y = ground(at);
		int x = dx > 0 ? at[0] + gap : dx < 0 ? at[0] - gap - build.sx + 1 : at[0] - build.sx / 2;
		int z = dz > 0 ? at[2] + gap : dz < 0 ? at[2] - gap - build.sz + 1 : at[2] - build.sz / 2;
		s.carried = true;
		show(s, build, x, height(y, build.sy), z);
		materials = null;
		save();
		return true;
	}

	// --- Nişangahla taşıma ---

	/** Taşırken bakılabilecek en uzak yer. */
	private static final double AIM = 128;

	/**
	 * Her karede (hayalet çizilirken): taşınan yapı nişangahın gösterdiği zemine gelir. Yapının oyuncuya bakan kenarı oraya
	 * oturur, yapı bakış yönünde uzanır; büyük yapılar oyuncunun üstüne gelmez.
	 */
	static void follow() {
		Ghost g = ghost();
		Eye e = Ghost.eye();
		if (g == null || e == null || !site.placing || !site.carried || job != null) return;
		int[] cell = aim(e);
		if (cell == null) return;
		int[] f = forward(e);
		g.x = f[0] > 0 ? cell[0] : f[0] < 0 ? cell[0] - g.build.sx + 1 : cell[0] - g.build.sx / 2;
		g.z = f[1] > 0 ? cell[2] : f[1] < 0 ? cell[2] - g.build.sz + 1 : cell[2] - g.build.sz / 2;
		g.y = height(cell[1] + site.lift, g.build.sy);
	}

	/** Nişangahın gösterdiği yüzeyin önündeki boş hücre, altındaki zemine indirilmiş; bir şeye bakmıyorsa null. */
	static int[] aim(Eye e) {
		final WorldPort port = Platform.world();
		final int[] last = new int[3], out = new int[4];
		e.walk(new double[] { e.lookX, e.lookY, e.lookZ }, AIM, (x, y, z, face) -> {
			Object state = port.block(x, y, z);
			if (state == null) return true;
			if (port.open(state)) {
				last[0] = x;
				last[1] = y;
				last[2] = z;
				return false;
			}
			out[3] = face < 0 ? 0 : 1;
			return true;
		});
		if (out[3] == 0) return null;
		// Duvara bakınca hücre havada kalabilir: zemine iner (en çok 16 blok).
		int y = last[1];
		for (int i = 0; i < 16 && y > port.bottom(); i++, y--) {
			Object below = port.block(last[0], y - 1, last[2]);
			if (below == null || !port.open(below)) break;
		}
		return new int[] { last[0], y, last[2] };
	}

	/** Bakışın ana yönü {x, z}. */
	public static int[] forward(Eye e) {
		if (e == null) return new int[] { 0, 1 };
		return Math.abs(e.lookX) > Math.abs(e.lookZ) ? new int[] { e.lookX > 0 ? 1 : -1, 0 } : new int[] { 0, e.lookZ > 0 ? 1 : -1 };
	}

	/** Taşınan yapıyı bulunduğu yere bırakır; oklarla ince ayar yapılabilir. */
	public static void drop() {
		if (site == null || !site.placing || !site.carried) return;
		site.carried = false;
		save();
	}

	/** Seçili yapıyı yeniden nişangaha bağlar (onaylanmışsa önce yerleştirmeye döner). */
	public static void pickUp() {
		if (site == null || job != null) return;
		if (site.editing) finishEdit();
		if (!site.placing) replace();
		site.carried = true;
		site.lift = 0;
		frames();
	}

	/** Taşırken zeminden yükseklik, bırakılmışken yapının kendisi. */
	public static void lift(int dy) {
		if (site == null || !site.placing) return;
		if (site.carried) site.lift = Math.max(-64, Math.min(64, site.lift + dy));
		else move(0, dy, 0);
	}

	/** Bakışa göre kaydırır: ileri (bakılan yöne), sağa. */
	public static void nudge(int ahead, int right) {
		if (site == null || !site.placing) return;
		drop();
		int[] f = forward(Ghost.eye());
		move(f[0] * ahead - f[1] * right, 0, f[1] * ahead + f[0] * right);
	}

	/** Nişangah seçili yapının kutusunu gösteriyor mu (yakalayıp yeniden taşımak için). */
	public static boolean aimsAtGhost() {
		Ghost g = ghost();
		Eye e = Ghost.eye();
		return g != null && e != null && hitBox(g, e) >= 0;
	}

	/** Oyuncunun altındaki ilk katı bloğun üstü (uçuyor olabilir); yakında zemin yoksa ayağının yüksekliği. */
	private static int ground(int[] at) {
		WorldPort p = Platform.world();
		for (int y = at[1]; y > at[1] - 48 && y > p.bottom(); y--) {
			Object below = p.block(at[0], y - 1, at[2]);
			if (below == null) break;
			if (!p.open(below)) return y;
		}
		return at[1];
	}

	/** Dünyanın tavanını aşan yapı aşağı, tabanının altına inen yukarı alınır (sığdığı sürece). */
	private static int height(int y, int sy) {
		WorldPort p = Platform.world();
		return Math.max(p.bottom(), Math.min(y, p.top() - sy));
	}

	/** Yapının hayaletini (yeniden) gösterir: yerleştirilirken çerçeveli, rehberde dünyayla karşılaştırılarak. */
	private static void show(Site s, Blueprint build, int x, int y, int z) {
		if (s.ghost != null) Ghost.hide(s.ghost);
		Ghost g = Ghost.show(build, x, y, z, Platform.world());
		s.ghost = g;
		if (!s.placing && !s.editing) {
			g.compare(new Progress(g, Platform.world()));
			g.limit(s.whole ? build.sy : s.layer);
		}
		if (s == site) materials = null;
		s.completed = false;
		frames();
	}

	public static void move(int dx, int dy, int dz) {
		Ghost g = ghost();
		if (g == null || !site.placing) return;
		g.x += dx;
		g.y = height(g.y + dy, g.build.sy);
		g.z += dz;
	}

	/** Yapının tabanının ortasını verilen yere koyar. */
	public static void moveTo(int x, int y, int z) {
		Ghost g = ghost();
		if (g != null) move(x - g.x - g.build.sx / 2, y - g.y, z - g.z - g.build.sz / 2);
	}

	/** Saat yönünde bir çeyrek; yapı olduğu yerde, ortasının çevresinde döner. */
	public static void turn() { reshape(site == null ? 0 : site.turns + 1, site != null && site.mirror); }

	/** Saat yönünün tersine bir çeyrek. */
	public static void turnBack() { reshape(site == null ? 0 : site.turns + 3, site != null && site.mirror); }

	public static void mirror() { reshape(site == null ? 0 : site.turns, site != null && !site.mirror); }

	private static void reshape(int turns, boolean mirror) {
		Ghost g = ghost();
		if (g == null || !site.placing) return;
		site.turns = turns & 3;
		site.mirror = mirror;
		Blueprint b = site.shaped();
		show(site, b, g.x + (g.build.sx - b.sx) / 2, g.y, g.z + (g.build.sz - b.sz) / 2);
	}

	public static int turns() { return site == null ? 0 : site.turns; }

	public static boolean mirrored() { return site != null && site.mirror; }

	/** Yapının dünyanın taban ya da tavanının dışında kalan blok sayısı. */
	public static int outside() {
		Ghost g = ghost();
		if (g == null) return 0;
		int n = 0, bottom = Platform.world().bottom(), top = Platform.world().top();
		for (int y = 0; y < g.build.sy; y++) if (g.y + y < bottom || g.y + y >= top) n += g.build.layer(y);
		return n;
	}

	// --- Blok değiştirme ---

	/** Bloğu başka bir blokla değiştirir (boş ad: o blok konmaz; null ya da kendisi: asıl haline döner). */
	public static void swap(String name, String to) {
		Map<String, String> one = new TreeMap<>();
		one.put(name, to);
		swap(one);
	}

	/** Birden çok değişiklik birlikte; yapı olduğu yerde yeniden gösterilir. */
	public static void swap(Map<String, String> changes) {
		Ghost g = ghost();
		if (g == null || job != null || changes.isEmpty() || site.editing) return;
		for (Map.Entry<String, String> e : changes.entrySet()) {
			if (e.getValue() == null || e.getValue().equals(e.getKey())) site.swaps.remove(e.getKey());
			else site.swaps.put(e.getKey(), e.getValue());
		}
		site.edited = null;
		show(site, site.shaped(), g.x, g.y, g.z);
		save();
	}

	/** Bütün değişiklikleri geri alır. */
	public static void unswapAll() {
		Ghost g = ghost();
		if (g == null || job != null || site.swaps.isEmpty() || site.editing) return;
		site.swaps.clear();
		site.edited = null;
		show(site, site.shaped(), g.x, g.y, g.z);
		save();
	}

	// --- Dünyada düzenleme ---

	/** Düzenlerken tıklamanın erişimi (blok). */
	private static final double EDIT_REACH = 7;

	/**
	 * Seçili yapıyı dünyada düzenlemeye başlar: yapının tamamı gösterilir, sol tık bloğu yapıdan çıkarır, sağ tık eldeki bloğu
	 * ekler. Dönüş ve blok değişiklikleri yapının içine işlenir (düzenlenen, dünyada görünen haldir).
	 */
	public static void startEdit() {
		Ghost g = ghost();
		if (g == null || job != null || site.editing) return;
		if (site.placing) {
			site.carried = false;
			site.placing = false;
			site.before = null;
		}
		bake(site);
		site.editing = true;
		site.history.clear();
		show(site, site.original, g.x, g.y, g.z);
	}

	/** Dönüşü ve blok değişikliklerini yapının içine işler. */
	private static void bake(Site s) {
		if (s.turns == 0 && !s.mirror && s.swaps.isEmpty()) return;
		s.original = s.shaped();
		s.turns = 0;
		s.mirror = false;
		s.swaps.clear();
		s.edited = null;
		// Asıl dosyadan farklı bir hal oldu: bundan sonra kendi dosyasından açılır.
		if (s.editFile == null) s.editFile = newEditFile();
		store(s);
	}

	/** Kayıttaki düzenleme dosyası adı; yalnızca bizim ürettiğimiz biçim kabul edilir (kayıt elle bozulsa da edits/ dışına çıkılmaz). */
	private static String editName(JsonObject o) {
		JsonElement e = o.get("edit");
		String name = e == null || !e.isJsonPrimitive() ? null : e.getAsString();
		return name != null && name.matches("[0-9a-f]{16}\\.schem") ? name : null;
	}

	private static String newEditFile() { return UUID.randomUUID().toString().replace("-", "").substring(0, 16) + ".schem"; }

	/** Düzenlemeyi bitirir: değiştiyse yeni hali saklanır, yapı yeniden rehber olur. */
	public static void finishEdit() {
		Ghost g = ghost();
		if (g == null || !site.editing) return;
		site.editing = false;
		if (!site.history.isEmpty()) {
			if (site.editFile == null) site.editFile = newEditFile();
			store(site);
		}
		site.history.clear();
		show(site, site.shaped(), g.x, g.y, g.z);
		save();
	}

	/** Düzenlenmiş hali diske yazar. */
	private static void store(Site s) {
		try {
			Path file = edits().resolve(s.editFile);
			Files.createDirectories(file.getParent());
			Files.write(file, SchemWriter.write(s.original));
		} catch (IOException | RuntimeException e) {
			Platform.log().warn("Düzenlenen yapı kaydedilemedi", e);
		}
	}

	private static Path edits() { return root().resolve("edits"); }

	/** Yapıyı yeni bir haliyle değiştirir (yer aynı kalır); önceki hal geri alınabilir. */
	private static void change(Blueprint next) {
		Ghost g = ghost();
		site.history.push(site.original);
		while (site.history.size() > HISTORY) site.history.removeLast();
		site.original = next;
		site.edited = null;
		show(site, next, g.x, g.y, g.z);
	}

	/** Son düzenlemeyi geri alır. */
	public static boolean undoEdit() {
		Ghost g = ghost();
		if (g == null || !site.editing || site.history.isEmpty()) return false;
		site.original = site.history.pop();
		site.edited = null;
		show(site, site.original, g.x, g.y, g.z);
		return true;
	}

	/** Hücre yapının kutusunda mı (yapıya göre). */
	static boolean within(Blueprint b, int x, int y, int z) { return x >= 0 && y >= 0 && z >= 0 && x < b.sx && y < b.sy && z < b.sz; }

	/** Yapının bir hücresini değiştirir (yapının köşesine göre; null ya da hava: boşaltır). */
	static Blueprint with(Blueprint b, int x, int y, int z, BlockDef def) {
		Blueprint.Builder out = new Blueprint.Builder(b.sx, b.sy, b.sz);
		int[] map = new int[b.palette.length];
		for (int i = 1; i < b.palette.length; i++) map[i] = out.add(b.palette[i]);
		for (int cy = 0; cy < b.sy; cy++)
			for (int cz = 0; cz < b.sz; cz++)
				for (int cx = 0; cx < b.sx; cx++) {
					int v = b.get(cx, cy, cz);
					if (v != 0) out.set(cx, cy, cz, map[v]);
				}
		out.set(x, y, z, def == null || def.empty() ? 0 : out.add(def));
		return out.build();
	}

	/** Düzenlerken nişangahın gösterdiği yer: {değilen hücre x, y, z (yapıya göre, yapıda değilse -1), önündeki hücre x, y, z}. */
	private static int[] editAim() {
		final Ghost g = ghost();
		final Eye e = Ghost.eye();
		final WorldPort port = Platform.world();
		if (g == null || e == null) return null;
		final int[] out = { -1, -1, -1, Integer.MIN_VALUE, 0, 0 };
		final boolean[] hit = new boolean[1];
		e.walk(new double[] { e.lookX, e.lookY, e.lookZ }, EDIT_REACH, (x, y, z, face) -> {
			int lx = x - g.x, ly = y - g.y, lz = z - g.z;
			if (within(g.build, lx, ly, lz) && g.build.get(lx, ly, lz) != 0) {
				out[0] = lx;
				out[1] = ly;
				out[2] = lz;
				hit[0] = true;
				return true;
			}
			Object state = port.block(x, y, z);
			if (state != null && !port.open(state)) {
				hit[0] = true;
				return true;
			}
			out[3] = lx;
			out[4] = ly;
			out[5] = lz;
			return false;
		});
		return hit[0] ? out : null;
	}

	/** Sol tık (düzenlerken): bakılan bloğu yapıdan çıkarır. */
	public static boolean editRemove() {
		int[] a = site == null || !site.editing ? null : editAim();
		if (a == null || a[0] < 0) return false;
		change(with(ghost().build, a[0], a[1], a[2], null));
		Platform.world().swing();
		return true;
	}

	/** Sağ tık (düzenlerken): eldeki bloğu (elde blok yoksa kopyalananı) bakılan yüzün önüne ekler. */
	public static boolean editPlace() {
		if (site == null || !site.editing) return false;
		int[] a = editAim();
		BlockDef held = Platform.world().heldBlock(), def = held != null ? held : brush;
		if (a == null || a[3] == Integer.MIN_VALUE) return false;
		if (def == null) {
			Platform.game().actionBar(L.t("builds.edit.noBlock"));
			return true;
		}
		Blueprint b = ghost().build;
		if (!within(b, a[3], a[4], a[5])) {
			Platform.game().actionBar(L.t("builds.edit.outside"));
			return true;
		}
		change(with(b, a[3], a[4], a[5], facing(def, held != null)));
		Platform.world().swing();
		return true;
	}

	/** Orta tık (düzenlerken): bakılan bloğu kopyalar; elde blok yokken sağ tık onu ekler. */
	public static boolean editCopy() {
		int[] a = site == null || !site.editing ? null : editAim();
		if (a == null || a[0] < 0) return false;
		brush = ghost().build.at(a[0], a[1], a[2]);
		ItemInfo i = Materials.info(brush);
		Platform.game().actionBar(L.t("builds.edit.copied", i == null || i.empty ? brush.name.replace('_', ' ') : i.name));
		return true;
	}

	/** Kopyalanan blok; yoksa null. */
	public static BlockDef brush() { return brush; }

	/** Eldeki bloğun yönü oyuncunun bakışına göre: merdiven ve kapı bakılan yöne, fırın ve sandık oyuncuya döner, kütük bakış ekseninde. */
	private static BlockDef facing(BlockDef def, boolean fromHand) {
		Eye e = Ghost.eye();
		if (!fromHand || e == null) return def;
		int[] f = forward(e);
		String look = f[0] > 0 ? "east" : f[0] < 0 ? "west" : f[1] > 0 ? "south" : "north";
		String back = f[0] > 0 ? "west" : f[0] < 0 ? "east" : f[1] > 0 ? "north" : "south";
		String facing = def.get("facing");
		if (facing != null && !facing.equals("up") && !facing.equals("down"))
			def = def.with("facing", def.name.endsWith("_stairs") || def.name.endsWith("_door") || def.name.endsWith("_gate") ? look : back);
		if (def.get("axis") != null) def = def.with("axis", Math.abs(e.lookY) > 0.8 ? "y" : f[0] != 0 ? "x" : "z");
		return def;
	}

	/** Yapıyı dünyadaki haliyle değiştirir: kutunun içinde dünyada ne varsa yapı o olur (önceki hal geri alınabilir). */
	public static boolean capture() {
		if (ghost() == null || job != null) return false;
		if (!site.editing) startEdit();
		Ghost g = ghost();
		WorldPort port = Platform.world();
		Blueprint b = g.build;
		Blueprint.Builder out = new Blueprint.Builder(b.sx, b.sy, b.sz);
		Map<BlockDef, Integer> known = new HashMap<>();
		for (int y = 0; y < b.sy; y++)
			for (int z = 0; z < b.sz; z++)
				for (int x = 0; x < b.sx; x++) {
					Object state = port.block(g.x + x, g.y + y, g.z + z);
					if (state == null) {
						// Yüklü olmayan yerde yapı olduğu gibi kalır.
						int v = b.get(x, y, z);
						if (v != 0) out.set(x, y, z, index(out, known, b.palette[v]));
						continue;
					}
					if (port.open(state)) continue;
					out.set(x, y, z, index(out, known, port.describe(state)));
				}
		change(out.build());
		return true;
	}

	private static int index(Blueprint.Builder out, Map<BlockDef, Integer> known, BlockDef def) {
		Integer i = known.get(def);
		if (i == null) known.put(def, i = out.add(def));
		return i;
	}

	/** Düzenlenmiş yapıyı dosyasının asıl haline döndürür. */
	public static void revertEdits() {
		final Site s = site;
		Ghost g = ghost();
		if (g == null || job != null || s.editFile == null && s.history.isEmpty()) return;
		final int x = g.x, y = g.y, z = g.z;
		Async.io(() -> open(s.source)).whenComplete((build, failure) -> Platform.game().execute(() -> {
			if (build == null || !sites.contains(s)) return;
			try {
				if (s.editFile != null) Files.deleteIfExists(edits().resolve(s.editFile));
			} catch (IOException e) {
				Platform.log().warn("Düzenlenen yapı silinemedi", e);
			}
			s.editFile = null;
			s.editing = false;
			s.history.clear();
			s.original = build;
			s.turns = 0;
			s.mirror = false;
			s.swaps.clear();
			s.edited = null;
			show(s, s.shaped(), x, y, z);
			save();
		}));
	}

	/** Seçili yapıyı (düzenlemeleriyle) schematics klasörüne yeni bir dosya olarak yazar; dosyanın adı döner, olmazsa null. */
	public static String export() {
		if (site == null) return null;
		Blueprint b = site.editing ? site.original : site.shaped();
		String base = site.name.replaceAll("[\\\\/:*?\"<>|]", "").trim();
		if (base.isEmpty()) base = "build";
		try {
			Files.createDirectories(folder());
			Path file = folder().resolve(base + "-edited.schem");
			for (int i = 2; Files.exists(file) && i < 1000; i++) file = folder().resolve(base + "-edited-" + i + ".schem");
			Files.write(file, SchemWriter.write(b));
			return file.getFileName().toString();
		} catch (IOException | RuntimeException e) {
			Platform.log().warn("Yapı dosyaya yazılamadı", e);
			return null;
		}
	}

	// --- Kolay yerleştirme ---

	/** Oyunun blok koyma erişimi. */
	private static final double REACH = 5;
	/** Yeni konan hücreler (tik): dünya bloğu bir iki tik sonra görür; o arada aynı yere ikinci kez konmaz. */
	private static final Map<String, Integer> recent = new HashMap<>();
	private static final int RECENT = 10;

	/** Kolay yerleştirmenin hedefi: yapı, hücresi (yapıya göre) ve oraya gereken blok (null: orası boş kalmalı). */
	static final class Spot {
		final Site site;
		final int x, y, z, block;
		final BlockDef want;

		Spot(Site site, int x, int y, int z, int block) {
			this.site = site;
			this.x = x;
			this.y = y;
			this.z = z;
			this.block = block;
			this.want = block == 0 ? null : site.ghost.defs[block];
		}
	}

	/**
	 * Sağ tık: nişangahın gösterdiği yapı hücresine gereken blok konur (başka bir bloğa bakmak gerekmez). Gereken eşya kendiliğinden
	 * ele alınır. Kendi dünyasında blok doğru yönüyle konur; başka sunucuda oyunun kendi koyma isteği hücrenin kendisine gönderilir.
	 * Yapının içinde boş kalması gereken yere blok koymak engellenir. true: tıklama tüketildi (oyuna gitmez).
	 */
	public static boolean easyPlace() {
		PClientConfig c = PClientConfig.get();
		Eye e = Ghost.eye();
		if (!c.buildsEasyPlace || e == null || job != null || sites.isEmpty()) return false;
		WorldPort port = Platform.world();
		Spot s = easyTarget(e);
		if (s == null) return false;
		if (s.want == null) return c.buildsGuard && port.holdsBlock();
		return put(s, c, port, true);
	}

	/** Basılı tutarken: yalnızca gereken yer varsa koyar, engelleme ya da uyarı yapmaz. true: bir blok kondu. */
	public static boolean easyPlaceAgain() {
		PClientConfig c = PClientConfig.get();
		Eye e = Ghost.eye();
		if (!c.buildsEasyPlace || e == null || job != null || sites.isEmpty()) return false;
		Spot s = easyTarget(e);
		return s != null && s.want != null && !blocksPlayer(s) && put(s, c, Platform.world(), false);
	}

	private static boolean put(Spot s, PClientConfig c, WorldPort port, boolean tell) {
		final Ghost g = s.site.ghost;
		final int x = g.x + s.x, y = g.y + s.y, z = g.z + s.z;
		// Oyuncunun durduğu hücre: tıklama oyuna kalır (oyun da oraya koymaz).
		if (blocksPlayer(s)) return false;
		String cell = x + " " + y + " " + z;
		Integer at = recent.get(cell);
		Object have = port.block(x, y, z);
		if (at != null && inWorld - at < RECENT || have != null && !port.open(have)) return tell;
		ItemInfo item = Materials.info(s.want);
		final Object stack = item == null || item.empty ? null : item.stack;
		final boolean creative = port.creative();
		String label = item == null || item.empty ? s.want.name.replace('_', ' ') : item.name;
		boolean inHand = stack != null && c.buildsAutoPick && port.pick(stack);
		if (ownWorld()) {
			if (!creative && (stack == null || port.carried(stack) <= 0)) {
				if (tell) Platform.game().actionBar(L.t("builds.easyMissing", label));
				return tell;
			}
			final Object level = port.level(), state = g.states[s.block];
			if (level == null || state == null) return false;
			port.server(() -> port.place(level, x, y, z, state, stack, !creative));
			port.swing();
			placed(cell);
			return true;
		}
		// Başka sunucuda blok ancak eldeyse konabilir; oyunun koyma isteği hücrenin altındaki (ya da üstündeki) yüze gider.
		if (!inHand) {
			if (!c.buildsAutoPick) return false;
			if (tell) Platform.game().actionBar(L.t("builds.easyMissing", label));
			return tell;
		}
		String half = s.want.get("half"), type = s.want.get("type");
		boolean top = "top".equals(half) || "upper".equals(half) || "top".equals(type);
		// Eksenli bloklar (kütük, sütun) tıklanan yüzün ekseninde konar.
		String axis = s.want.get("axis");
		int face = "x".equals(axis) ? Boxes.EAST : "z".equals(axis) ? Boxes.SOUTH : top ? Boxes.DOWN : Boxes.UP;
		port.useOn(x, y, z, face, top ? 0.9 : face == Boxes.UP ? 0.1 : 0.5);
		placed(cell);
		return true;
	}

	private static void placed(String cell) {
		if (recent.size() > 64) recent.values().removeIf(t -> inWorld - t >= RECENT);
		recent.put(cell, inWorld);
	}

	/** Gereken yer: nişangahın değdiği eksik yapı hücresi, yoksa oyunun koyacağı hücre bir yapının içindeyse o. */
	static Spot easyTarget(Eye e) {
		Spot best = null;
		double near = Double.MAX_VALUE;
		for (Site s : sites) {
			Ghost g = s.ghost;
			if (g == null || s.placing || s.editing || g.progress() == null) continue;
			Progress.Spot p = g.progress().spot(e, REACH, s.whole ? g.build.sy : s.layer);
			if (p == null || p.status != Progress.MISSING) continue;
			double d = distance(e, g.x + p.x, g.y + p.y, g.z + p.z);
			if (d < near) {
				near = d;
				best = new Spot(s, p.x, p.y, p.z, p.block);
			}
		}
		if (best != null) return best;
		int[] cell = vanillaCell(e);
		if (cell == null) return null;
		for (Site s : sites) {
			Ghost g = s.ghost;
			if (g == null || s.placing || s.editing) continue;
			int x = cell[0] - g.x, y = cell[1] - g.y, z = cell[2] - g.z;
			if (!within(g.build, x, y, z) || y >= s.top()) continue;
			// Oyunun koyacağı hücre boştur: oraya gereken blok varsa yukarıdaki arama bulurdu; burada yalnızca boş kalması gereken yer kalır.
			if (g.build.get(x, y, z) == 0) return new Spot(s, x, y, z, 0);
			return null;
		}
		return null;
	}

	private static double distance(Eye e, int x, int y, int z) {
		double dx = x + 0.5 - e.x, dy = y + 0.5 - e.y, dz = z + 0.5 - e.z;
		return dx * dx + dy * dy + dz * dz;
	}

	/** Oyunun kendi koyacağı yer: nişangahın değdiği ilk dolu bloğun önündeki hücre (erişim içinde); yoksa null. */
	private static int[] vanillaCell(Eye e) {
		final WorldPort port = Platform.world();
		final int[] last = new int[3];
		final boolean[] hit = new boolean[1];
		e.walk(new double[] { e.lookX, e.lookY, e.lookZ }, REACH, (x, y, z, face) -> {
			Object state = port.block(x, y, z);
			if (state == null) return true;
			if (port.open(state)) {
				last[0] = x;
				last[1] = y;
				last[2] = z;
				return false;
			}
			hit[0] = face >= 0;
			return true;
		});
		return hit[0] ? last : null;
	}

	/** Hücreye konacak blok oyuncunun içine gelir mi. */
	private static boolean blocksPlayer(Spot s) {
		Ghost g = s.site.ghost;
		int x = g.x + s.x, y = g.y + s.y, z = g.z + s.z;
		double[] p = Platform.game().playerPos();
		return p != null && p[0] + 0.3 > x && p[0] - 0.3 < x + 1 && p[2] + 0.3 > z && p[2] - 0.3 < z + 1 && p[1] + 1.8 > y && p[1] < y + 1;
	}

	/** Seçili yapıyı dünyadan kaldırır; konmuş bloklara dokunmaz. Varsa sıradaki yapı seçilir. */
	public static void remove() {
		if (site == null) return;
		Site gone = site;
		if (gone.ghost != null) Ghost.hide(gone.ghost);
		gone.ghost = null;
		int at = sites.indexOf(gone);
		sites.remove(gone);
		site = sites.isEmpty() ? null : sites.get(Math.min(at, sites.size() - 1));
		materials = null;
		frames();
		if (gone.editFile != null) {
			try {
				Files.deleteIfExists(edits().resolve(gone.editFile));
			} catch (IOException e) {
				Platform.log().warn("Düzenlenen yapı silinemedi", e);
			}
		}
		save();
	}

	// --- Kendisi kurma ---

	/** Yeri onaylar: hayalet rehbere dönüşür. */
	public static void confirm() {
		Ghost g = ghost();
		if (g == null || !site.placing) return;
		site.placing = false;
		site.carried = false;
		site.before = null;
		g.compare(new Progress(g, Platform.world()));
		materials = null;
		site.completed = false;
		frames();
		save();
	}

	/** Yeri yeniden değiştirmek için rehberden yerleştirmeye döner. */
	public static void replace() {
		if (ghost() == null || site.placing) return;
		if (site.editing) finishEdit();
		Ghost g = ghost();
		site.before = new int[] { g.x, g.y, g.z, site.turns, site.mirror ? 1 : 0, site.whole ? -1 : site.layer };
		site.placing = true;
		site.whole = true;
		show(site, g.build, g.x, g.y, g.z);
	}

	/** Yerleştirmeden vazgeçer: yeri değiştirilen yapı eski yerine döner (true), ilk kez yerleştirilen kalkar (false). */
	public static boolean cancel() {
		if (site == null || !site.placing || site.before == null) {
			remove();
			return false;
		}
		int[] b = site.before;
		site.before = null;
		site.placing = false;
		site.turns = b[3];
		site.mirror = b[4] == 1;
		site.whole = b[5] < 0;
		site.layer = Math.max(0, b[5]);
		site.carried = false;
		show(site, site.shaped(), b[0], b[1], b[2]);
		save();
		return true;
	}

	/** Gösterilen katman (0 en alt). */
	public static void layer(int layer) {
		Ghost g = ghost();
		if (g == null || site.placing || site.editing) return;
		site.whole = false;
		site.layer = Math.max(0, Math.min(g.build.sy - 1, layer));
		g.limit(site.layer);
	}

	public static void whole(boolean on) {
		Ghost g = ghost();
		if (g == null || site.placing || site.editing || on == site.whole) return;
		if (on) {
			site.whole = true;
			g.limit(g.build.sy);
		} else layer(firstOpen(g, 0));
	}

	public static void auto(boolean on) {
		if (site != null) site.auto = on;
	}

	/** Verilen katmandan başlayarak tamamlanmamış ilk katman; hepsi tamsa en üstteki. */
	private static int firstOpen(Ghost g, int from) {
		for (int y = from; y < g.build.sy; y++) if (g.progress().left(y) > 0) return y;
		return g.build.sy - 1;
	}

	/** Seçili yapının gereken eşyaları; saniyede bir yenilenir. */
	public static List<Materials.Line> materials() {
		Ghost g = ghost();
		if (g == null) return new ArrayList<>();
		if (materials == null || inWorld - materialsAt >= 20 || inWorld < materialsAt) {
			materials = Materials.of(g);
			materialsAt = inWorld;
		}
		return materials;
	}

	/** Nişangahın gösterdiği tamamlanmamış yer (seçili yapıda); yoksa null. */
	public static Progress.Target target() {
		Ghost g = ghost();
		return g == null || g.progress() == null || site.editing ? null : g.progress().target(Ghost.eye(), 6, site.whole ? g.build.sy : site.layer);
	}

	// --- Hemen kurma ---

	/** Oyuncunun durduğu yere blok gelecek mi: kurulum onu duvarın içinde bırakmasın. */
	public static boolean onPlayer() {
		Ghost g = ghost();
		double[] p = Platform.game().playerPos();
		if (g == null || p == null) return false;
		for (int i = 0; i < 8; i++) {
			int x = (int) Math.floor(p[0] + ((i & 1) == 0 ? -0.3 : 0.3)) - g.x, z = (int) Math.floor(p[2] + ((i & 2) == 0 ? -0.3 : 0.3)) - g.z;
			int y = (int) Math.floor(p[1] + ((i & 4) == 0 ? 0.1 : 1.7)) - g.y;
			if (g.states[g.build.get(x, y, z)] != null) return true;
		}
		return false;
	}

	/** Seçili yapıyı oyuncunun kendi dünyasına koyar; önce eski hali diske yazılır. */
	public static void build() {
		Object level = ownWorld() ? Platform.world().level() : null;
		if (ghost() == null || level == null || job != null || world == null) return;
		if (site.editing) finishEdit();
		jobSite = site;
		job = BuildJob.build(Platform.world(), level, Undo.dir(root(), world), site.name, ghost());
	}

	public static void undo() {
		Object level = ownWorld() ? Platform.world().level() : null;
		if (undo == null || level == null || job != null) return;
		jobSite = null;
		job = BuildJob.undo(Platform.world(), level, undo);
		undo = null;
	}

	// --- Tik ve kayıt ---

	private static Path root() { return Platform.game().gameDir().resolve("pclient").resolve("builds"); }

	/** Dünya ve boyutun kimliği; dünyada değilken null. Adı bilinmeyen dünyada (ör. davetle girilen) yer saklanmaz. */
	private static String here() {
		Game g = Platform.game();
		return g.inWorld() ? g.worldKey() + " " + g.dimension() : null;
	}

	/** Her oyun tikinde. */
	public static void tick() {
		String now = supported() ? here() : null;
		if (now == null ? world != null : !now.equals(world)) changeWorld(now);
		if (world == null) return;
		inWorld++;
		Ghost.outlines(PClientConfig.get().buildsOutlines);
		if (!restored && inWorld >= SETTLE) restore();
		if (job != null) tickJob();
		int[] player = Platform.game().playerBlockPos();
		for (Site s : new ArrayList<>(sites)) {
			Progress p = s.ghost == null || s.placing || s.editing ? null : s.ghost.progress();
			if (p == null) continue;
			p.tick(player);
			if (!s.whole && s.auto && p.scanned() && p.left(s.layer) == 0) {
				int next = firstOpen(s.ghost, s.layer);
				if (next != s.layer) {
					s.layer = next;
					s.ghost.limit(next);
				}
			}
			boolean all = p.scanned() && p.total() > 0 && p.finished() == p.total();
			if (all && !s.completed) Platform.game().playChime(1.4f, 0.7f);
			s.completed = all;
		}
	}

	private static void changeWorld(String now) {
		for (Site s : sites) if (s.editing && !s.history.isEmpty()) {
			if (s.editFile == null) s.editFile = newEditFile();
			store(s);
			s.editing = false;
		}
		save();
		if (job != null) job.cancel();
		job = null;
		jobSite = null;
		sites.clear();
		site = null;
		undo = null;
		result = null;
		materials = null;
		Ghost.hideAll();
		recent.clear();
		world = now;
		inWorld = 0;
		restored = false;
		if (now == null) return;
		final Path dir = Undo.dir(root(), now);
		Async.io(() -> Undo.latest(dir)).thenAccept(info -> Platform.game().execute(() -> {
			if (now.equals(world) && job == null && undo == null) undo = info;
		}));
	}

	private static void tickJob() {
		job.tick();
		if (job.step() != BuildJob.Step.DONE && job.step() != BuildJob.Step.FAILED) return;
		BuildJob done = job;
		Site built = jobSite;
		job = null;
		jobSite = null;
		boolean ok = done.step() == BuildJob.Step.DONE;
		result = !ok ? "failed" : done.undo ? "undone" : "built";
		if (ok && !done.undo) {
			undo = done.saved;
			// Kurulan yapının hayaleti kalkar; seçili başka bir yapıysa seçim değişmez.
			if (built != null && sites.contains(built)) {
				Site keep = site == built ? null : site;
				site = built;
				remove();
				if (keep != null && sites.contains(keep)) site = keep;
				frames();
			}
		} else if (ok) lookForUndo();
		// Yarıda kalan kurulumun kaydı diskteyse geri alınabilir kalır.
		else undo = done.saved;
		if (ok) Platform.game().playChime(done.undo ? 0.9f : 1.3f, 0.7f);
	}

	private static void lookForUndo() {
		final String at = world;
		final Path dir = Undo.dir(root(), at);
		Async.io(() -> Undo.latest(dir)).thenAccept(info -> Platform.game().execute(() -> {
			if (at.equals(world) && job == null) undo = info;
		}));
	}

	private static Path file() { return root().resolve("sites.json"); }

	private static JsonObject stored() {
		try {
			if (Files.isRegularFile(file())) return new JsonParser().parse(new String(Files.readAllBytes(file()), StandardCharsets.UTF_8)).getAsJsonObject();
		} catch (IOException | RuntimeException e) {
			Platform.log().warn("Yerleştirilen yapılar okunamadı", e);
		}
		return new JsonObject();
	}

	private static boolean known() { return world != null && !world.startsWith("null "); }

	/** Bu dünyadaki yapıların kayıttaki listesi (eski kayıtlarda dünya başına tek yapı vardı). */
	private static List<JsonObject> entries(JsonObject all) {
		List<JsonObject> list = new ArrayList<>();
		if (world == null || !all.has(world) || !all.get(world).isJsonObject()) return list;
		JsonObject here = all.getAsJsonObject(world);
		if (here.has("sites")) for (JsonElement e : here.getAsJsonArray("sites")) list.add(e.getAsJsonObject());
		else if (here.has("source")) list.add(here);
		return list;
	}

	private static boolean open(JsonObject o) {
		if (!o.has("id")) return false;
		for (Site s : sites) if (s.id.equals(o.get("id").getAsString())) return true;
		return false;
	}

	/** Bu dünyadaki yapıları yazar. Kayıttakiler henüz geri konmadıysa (dünyaya yeni girildi) onlar da korunur. */
	public static void save() {
		if (!known()) return;
		JsonObject all = stored();
		JsonArray list = new JsonArray();
		if (!restored) for (JsonObject o : entries(all)) if (!open(o)) list.add(o);
		for (Site s : sites) {
			if (s.ghost == null) continue;
			JsonObject o = new JsonObject();
			o.addProperty("id", s.id);
			o.addProperty("source", s.source);
			o.addProperty("name", s.name);
			// Yeri değiştirilirken çıkılırsa onaylanmış eski yer geçerli kalır.
			int[] b = s.before;
			o.addProperty("x", b != null ? b[0] : s.ghost.x);
			o.addProperty("y", b != null ? b[1] : s.ghost.y);
			o.addProperty("z", b != null ? b[2] : s.ghost.z);
			o.addProperty("turns", b != null ? b[3] : s.turns);
			o.addProperty("mirror", b != null ? b[4] == 1 : s.mirror);
			o.addProperty("placing", b == null && s.placing);
			o.addProperty("layer", b != null ? b[5] : s.whole ? -1 : s.layer);
			o.addProperty("auto", s.auto);
			if (s.editFile != null) o.addProperty("edit", s.editFile);
			JsonObject swaps = new JsonObject();
			for (Map.Entry<String, String> e : s.swaps.entrySet()) swaps.addProperty(e.getKey(), e.getValue());
			o.add("swaps", swaps);
			if (s == site) o.addProperty("selected", true);
			list.add(o);
		}
		if (list.size() == 0) {
			if (!all.has(world)) return;
			all.remove(world);
			write(all);
			return;
		}
		JsonObject here = new JsonObject();
		here.add("sites", list);
		all.add(world, here);
		write(all);
	}

	private static void write(JsonObject all) {
		try {
			Files.createDirectories(file().getParent());
			Files.write(file(), new Gson().toJson(all).getBytes(StandardCharsets.UTF_8));
		} catch (IOException e) {
			Platform.log().warn("Yerleştirilen yapı kaydedilemedi", e);
		}
	}

	/** Dünyaya girince kayıtlı yapıları yerine koyar. Eski kayıtlarda dünya başına tek yapı vardı. */
	private static void restore() {
		final List<JsonObject> list = new ArrayList<>();
		for (JsonObject o : entries(stored())) if (!open(o)) list.add(o);
		if (list.isEmpty()) {
			restored = true;
			return;
		}
		for (JsonObject o : list) if (o.get("source").getAsString().startsWith("catalog:") && editName(o) == null) {
			Catalog.load();
			if (Catalog.state() == Catalog.State.LOADING) return;
		}
		restored = true;
		final String at = world;
		final Path edits = edits();
		Async.io(() -> {
			List<Blueprint> builds = new ArrayList<>();
			for (JsonObject o : list) {
				Blueprint b = null;
				try {
					String edit = editName(o);
					b = edit != null ? BuildFile.read(Files.readAllBytes(edits.resolve(edit))) : open(o.get("source").getAsString());
				} catch (IOException | RuntimeException e) {
					Platform.log().warn("Yerleştirilen yapı açılamadı: {}", o.get("source"), e);
				}
				builds.add(b);
			}
			return builds;
		}).whenComplete((builds, failure) -> Platform.game().execute(() -> {
			if (!at.equals(world) || builds == null) return;
			// Bu arada konan yapı varsa seçili kalır; yoksa kayıttaki seçim geri gelir.
			Site chosen = null, keep = site;
			for (int i = 0; i < list.size(); i++) {
				Blueprint build = builds.get(i);
				JsonObject o = list.get(i);
				if (build == null || sites.size() >= MAX_SITES) continue;
				try {
					Site s = new Site(o.get("source").getAsString(), o.get("name").getAsString(), build);
					if (o.has("id")) s.id = o.get("id").getAsString();
					s.turns = o.get("turns").getAsInt();
					s.mirror = o.get("mirror").getAsBoolean();
					s.placing = o.get("placing").getAsBoolean();
					s.layer = Math.max(0, Math.min(build.sy - 1, o.get("layer").getAsInt()));
					s.whole = o.get("layer").getAsInt() < 0;
					s.auto = o.get("auto").getAsBoolean();
					s.editFile = editName(o);
					if (o.has("swaps")) for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("swaps").entrySet()) s.swaps.put(e.getKey(), e.getValue().getAsString());
					sites.add(s);
					if (site == null) site = s;
					if (o.has("selected")) chosen = s;
					show(s, s.shaped(), o.get("x").getAsInt(), o.get("y").getAsInt(), o.get("z").getAsInt());
				} catch (RuntimeException e) {
					Platform.log().warn("Yerleştirilen yapı geri konamadı: {}", o.get("source"), e);
				}
			}
			if (keep != null) site = keep;
			else if (chosen != null) site = chosen;
			frames();
			save();
		}));
	}

	// --- Kendi dosyaları ---

	/** Oyuncunun yapı dosyaları klasörü (Litematica ile aynı yer). */
	public static Path folder() { return Platform.game().gameDir().resolve("schematics"); }

	/** Yapıyı kaynağından okur (arka planda çağrılır). */
	public static Blueprint open(String source) throws IOException {
		if (source.startsWith("catalog:")) {
			Catalog.Entry e = Catalog.byId(source.substring(8));
			if (e == null) throw new IOException("katalogda yok: " + source);
			return Catalog.build(e);
		}
		Path root = folder().normalize(), file = root.resolve(source.substring(5)).normalize();
		if (!file.startsWith(root)) throw new IOException("klasörün dışında: " + source);
		if (Files.size(file) > 64 * 1024 * 1024) throw new Blueprint.TooBig("Yapı dosyası çok büyük");
		return BuildFile.read(Files.readAllBytes(file));
	}

	/** Klasördeki yapı dosyaları (klasöre göre yolları), en yenisi önce. Arka planda çağrılır. */
	public static List<String> files() throws IOException {
		final Path root = folder();
		Files.createDirectories(root);
		List<Path> found = new ArrayList<>();
		try (java.util.stream.Stream<Path> s = Files.walk(root, 4)) {
			for (Path p : (Iterable<Path>) s::iterator) {
				String n = p.getFileName().toString().toLowerCase(Locale.ROOT);
				if (Files.isRegularFile(p) && (n.endsWith(".litematic") || n.endsWith(".schem") || n.endsWith(".schematic") || n.endsWith(".nbt"))) found.add(p);
				if (found.size() == 500) break;
			}
		}
		found.sort((a, b) -> Long.compare(b.toFile().lastModified(), a.toFile().lastModified()));
		List<String> out = new ArrayList<>();
		for (Path p : found) out.add(root.relativize(p).toString().replace('\\', '/'));
		return out;
	}
}
