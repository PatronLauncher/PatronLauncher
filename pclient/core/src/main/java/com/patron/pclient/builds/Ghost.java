package com.patron.pclient.builds;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/**
 * Dünyada yarı saydam duran yapı. Yapı 16³ bölümlere ayrılır; her bölümün çizimi sürüm katmanında bir kez hazırlanıp ekran
 * kartında saklanır. Köşeler yapının kendi köşesine göredir: yapı sürüklenirken hiçbir şey yeniden hazırlanmaz. Yalnızca oyunun
 * çizim iş parçacığında kullanılır.
 */
public final class Ghost {
	/** Sürüm katmanının yaptığı işler; blok durumu ve hazır bölüm oyunun kendi nesneleridir. */
	public interface Painter {
		/** Bu sürümde blok var mı (ad alanı yazılmaz). */
		boolean has(String name);

		/** Blok adını ve özelliklerini oyunun blok durumuna çevirir; olmazsa null. */
		Object state(BlockDef def);

		/** Bölümü (köşesi x, y, z; 16³) hazırlar; görünecek bir şey yoksa null. */
		Object mesh(Ghost ghost, int x, int y, int z);

		/** Düz renkli kutular (yapının köşesine göre); bölümlerle birlikte, en son çizilir. */
		Object boxes(List<Boxes.Box> boxes);

		void free(Object mesh);

		/** Blok dokularının ve modellerinin şu anki hali: kaynak paketi değişince başka bir nesne olur ve hayalet yeniden hazırlanır. */
		Object models();
	}

	/** Bir karede hazırlığa ayrılan en uzun süre: oyun takılmadan birkaç yüz bölüm yarım saniyede biter. */
	private static final long BUDGET = 3_000_000;
	/** Bölümün köşegeninin yarısı (16³) ve biraz pay. */
	private static final double RADIUS = 14.5;

	/** Kenar çizgileri bu uzaklığa kadar (blok) çizilir; ötesinde ince çizgiler titrer. */
	private static final double LINES = 72;
	/** Kenar çizgilerinin rengi, kalınlığı ve yüzden uzaklığı. */
	private static final int LINE = 0xC8BFEAFF;
	private static final double WIDTH = 0.028, LIFT = 0.004;

	/** Dünyada gösterilen bütün yapılar (aynı anda birden çok yapı yerleştirilebilir). */
	private static final List<Ghost> ALL = new ArrayList<>();
	private static Eye eye;
	/** Her karede, görünenler seçilmeden önce: taşınan yapı nişangahı izler. */
	private static Runnable follower;
	/** Blokların kenar çizgileri açık mı. */
	private static boolean outlines = true;

	public final Blueprint build;
	/** Yapının en küçük köşesinin dünyadaki yeri. */
	public int x, y, z;
	private final Painter painter;
	/** Palet sırasıyla: bloğun bu sürümdeki karşılığı (yoksa null) ve oyunun blok durumu. */
	final BlockDef[] defs;
	final Object[] states;
	private Object models;
	private final int adapted, left;
	/** Palet sırasıyla: tam küp olmayanın kutuları ve kenar çizgisi çizilsin mi (sıvı ve bitkiler çizilmez). */
	private final float[][] shapes;
	private final boolean[] outlined;
	private final Section[] sections;
	private final int nx, ny;
	private final List<Section> waiting = new ArrayList<>(), ready = new ArrayList<>();
	private final List<Object> visible = new ArrayList<>();
	private long longest;
	/** Oyuncu yapıyı kendisi kurarken dünyayla karşılaştırma; yerleştirirken null. */
	private Progress progress;
	/** Gösterilen en üst katmanın bir üstü. */
	private int top;
	private int frameColor;
	private Object frame;

	private static final class Section {
		final int x, y, z;
		Object mesh, marks, lines;
		/** stale: yeniden hazırlanmayı bekliyor; listed: çizilecekler listesinde. */
		boolean stale, listed;
		double distance;

		Section(int x, int y, int z) {
			this.x = x;
			this.y = y;
			this.z = z;
		}
	}

	private Ghost(Blueprint build, int x, int y, int z, Painter painter) {
		this.build = build;
		this.x = x;
		this.y = y;
		this.z = z;
		this.painter = painter;
		top = build.sy;
		defs = new BlockDef[build.palette.length];
		states = new Object[build.palette.length];
		int[] counts = build.counts();
		int changed = 0, dropped = 0;
		for (int i = 1; i < states.length; i++) {
			BlockDef def = build.palette[i], to = BlockFallback.adapt(def, painter::has);
			states[i] = to == null ? null : painter.state(to);
			defs[i] = states[i] == null ? null : to;
			if (states[i] == null) dropped += counts[i];
			else if (!BlockFallback.same(def.name, to.name)) changed += counts[i];
		}
		adapted = changed;
		left = dropped;
		shapes = new float[states.length][];
		outlined = new boolean[states.length];
		for (int i = 1; i < states.length; i++) {
			if (defs[i] == null) continue;
			String n = defs[i].name;
			shapes[i] = Shapes.of(defs[i]);
			outlined[i] = !n.equals("water") && !n.equals("lava") && !n.equals("bubble_column") && !Shapes.plant(n);
		}
		nx = build.sx + 15 >> 4;
		ny = build.sy + 15 >> 4;
		sections = new Section[nx * ny * (build.sz + 15 >> 4)];
		for (int cz = 0; cz < build.sz; cz += 16)
			for (int cy = 0; cy < build.sy; cy += 16)
				for (int cx = 0; cx < build.sx; cx += 16) if (!build.emptySection(cx >> 4, cy >> 4, cz >> 4)) stale(section(cx, cy, cz));
	}

	/** Hücrenin bölümü; yoksa oluşturulur. */
	private Section section(int x, int y, int z) {
		int at = ((z >> 4) * ny + (y >> 4)) * nx + (x >> 4);
		return sections[at] != null ? sections[at] : (sections[at] = new Section(x & ~15, y & ~15, z & ~15));
	}

	/** Dünyada gösterilen yapılar; sürüm katmanları her karede hepsini çizer. Değiştirilmemeli. */
	public static List<Ghost> all() { return ALL; }

	/** Her karede çağrılacak iş (taşınan yapının yeri). */
	static void follow(Runnable r) { follower = r; }

	/** Blokların kenar çizgileri; değişince bütün bölümler yeniden hazırlanır. */
	public static void outlines(boolean on) {
		if (on == outlines) return;
		outlines = on;
		for (Ghost g : ALL) for (Section s : g.sections) if (s != null) g.stale(s);
	}

	public static boolean outlines() { return outlines; }

	/** Hayaleti son çizen kamera; hiç çizilmediyse null. */
	public static Eye eye() { return eye; }

	/** Yapıyı dünyada gösterir (diğerlerinin yanında). */
	public static Ghost show(Blueprint build, int x, int y, int z, Painter painter) {
		Ghost g = new Ghost(build, x, y, z, painter);
		ALL.add(g);
		return g;
	}

	/** Hayaleti kaldırır ve ekran kartındaki çizimlerini siler. */
	public static void hide(Ghost g) {
		if (g == null || !ALL.remove(g)) return;
		for (Section s : g.sections) if (s != null) g.drop(s);
		g.frame(0);
	}

	/** Bütün hayaletleri kaldırır (dünyadan çıkınca). */
	public static void hideAll() {
		for (Ghost g : new ArrayList<>(ALL)) hide(g);
	}

	private void drop(Section s) {
		if (s.mesh != null) painter.free(s.mesh);
		if (s.marks != null) painter.free(s.marks);
		if (s.lines != null) painter.free(s.lines);
		s.mesh = s.marks = s.lines = null;
	}

	/** Hücrede çizilecek blok durumu (oyunun nesnesi); boşsa, bu sürümde yoksa ya da dünyada zaten doluysa null. Yer yapının köşesine göredir. */
	public Object state(int x, int y, int z) {
		Object s = y >= top ? null : states[build.get(x, y, z)];
		return s == null || progress != null && progress.hides(x, y, z) ? null : s;
	}

	/** Dünyayla karşılaştırmayı başlatır: doğru konmuş bloklar hayaletten düşer, yanlışlar işaretlenir. */
	void compare(Progress progress) {
		this.progress = progress;
		for (Section s : sections) if (s != null) stale(s);
	}

	public Progress progress() { return progress; }

	/** Yalnızca bu katmana kadar (o dahil) gösterir. */
	public void limit(int layer) {
		int next = Math.max(0, Math.min(build.sy, layer + 1)), from = Math.min(next, top), to = Math.max(next, top);
		top = next;
		// Kesilen yerin bir altındaki katmanın üst yüzleri de değişir.
		if (from != to) for (Section s : sections) if (s != null && s.y <= to && s.y + 16 >= from) stale(s);
	}

	/** Bölümde görünen yüzlerin kenar çizgileri (yapının köşesine göre): her yüzün içine dört ince şerit. */
	private List<Boxes.Box> lines(int x0, int y0, int z0) {
		List<Boxes.Box> out = new ArrayList<>();
		for (int y = y0; y < Math.min(y0 + 16, Math.min(top, build.sy)); y++)
			for (int z = z0; z < Math.min(z0 + 16, build.sz); z++)
				for (int x = x0; x < Math.min(x0 + 16, build.sx); x++) {
					int b = build.get(x, y, z);
					if (b == 0 || !outlined[b] || state(x, y, z) == null) continue;
					float[] shape = shapes[b];
					if (shape == null) {
						for (int f = 0; f < 6; f++) if (!covers(x + DX[f], y + DY[f], z + DZ[f])) face(out, x, y, z, x + 1, y + 1, z + 1, f);
						continue;
					}
					for (int i = 0; i < shape.length; i += 6) {
						float ax = shape[i], ay = shape[i + 1], az = shape[i + 2], bx = shape[i + 3], by = shape[i + 4], bz = shape[i + 5];
						// Meşale, zincir gibi çok ince parçalar çizgiyle boğulur.
						if ((bx - ax < 0.2f ? 1 : 0) + (by - ay < 0.2f ? 1 : 0) + (bz - az < 0.2f ? 1 : 0) >= 2) continue;
						for (int f = 0; f < 6; f++) face(out, x + ax, y + ay, z + az, x + bx, y + by, z + bz, f);
					}
				}
		return out;
	}

	private static final int[] DX = { 0, 0, 0, 0, -1, 1 }, DY = { 1, -1, 0, 0, 0, 0 }, DZ = { 0, 0, -1, 1, 0, 0 };

	/** Komşu hücre bu yüzü örtüyor mu: orada çizilen tam bir küp var. */
	private boolean covers(int x, int y, int z) {
		if (x < 0 || y < 0 || z < 0 || x >= build.sx || y >= build.sy || z >= build.sz) return false;
		int b = build.get(x, y, z);
		return b != 0 && shapes[b] == null && outlined[b] && state(x, y, z) != null;
	}

	/** Kutunun f yüzünün kenarları: yüzün hemen önünde, içe doğru dört şerit. */
	private static void face(List<Boxes.Box> out, double ax, double ay, double az, double bx, double by, double bz, int f) {
		double w = WIDTH;
		switch (f) {
			case Boxes.UP:
			case Boxes.DOWN: {
				double y = f == Boxes.UP ? by + LIFT : ay - LIFT;
				out.add(new Boxes.Box(ax, y, az, bx, y, az + w, LINE, f));
				out.add(new Boxes.Box(ax, y, bz - w, bx, y, bz, LINE, f));
				out.add(new Boxes.Box(ax, y, az + w, ax + w, y, bz - w, LINE, f));
				out.add(new Boxes.Box(bx - w, y, az + w, bx, y, bz - w, LINE, f));
				break;
			}
			case Boxes.NORTH:
			case Boxes.SOUTH: {
				double z = f == Boxes.SOUTH ? bz + LIFT : az - LIFT;
				out.add(new Boxes.Box(ax, ay, z, bx, ay + w, z, LINE, f));
				out.add(new Boxes.Box(ax, by - w, z, bx, by, z, LINE, f));
				out.add(new Boxes.Box(ax, ay + w, z, ax + w, by - w, z, LINE, f));
				out.add(new Boxes.Box(bx - w, ay + w, z, bx, by - w, z, LINE, f));
				break;
			}
			default: {
				double x = f == Boxes.EAST ? bx + LIFT : ax - LIFT;
				out.add(new Boxes.Box(x, ay, az, x, ay + w, bz, LINE, f));
				out.add(new Boxes.Box(x, by - w, az, x, by, bz, LINE, f));
				out.add(new Boxes.Box(x, ay + w, az, x, by - w, az + w, LINE, f));
				out.add(new Boxes.Box(x, ay + w, bz - w, x, by - w, bz, LINE, f));
			}
		}
	}

	/** Yapının sınırını çizer (ARGB); 0: çizilmez. */

	public void frame(int argb) {
		if (argb == frameColor) return;
		frameColor = argb;
		if (frame != null) painter.free(frame);
		frame = null;
	}

	private Object frame() {
		if (frame != null || frameColor == 0) return frame;
		double w = 0.05, n = -0.07, x1 = build.sx - n, y1 = build.sy - n, z1 = build.sz - n;
		List<Boxes.Box> out = new ArrayList<>();
		for (double a : new double[] { n, y1 }) for (double b : new double[] { n, z1 }) out.add(new Boxes.Box(n - w, a - w, b - w, x1 + w, a + w, b + w, frameColor));
		for (double a : new double[] { n, x1 }) for (double b : new double[] { n, z1 }) out.add(new Boxes.Box(a - w, n + w, b - w, a + w, y1 - w, b + w, frameColor));
		for (double a : new double[] { n, x1 }) for (double b : new double[] { n, y1 }) out.add(new Boxes.Box(a - w, b - w, n + w, a + w, b + w, z1 - w, frameColor));
		return frame = painter.boxes(out);
	}

	/** Hücrenin görünüşü değişti: bölümü (ve sınırdaysa komşusu) yeniden hazırlanır; o zamana kadar eskisi durur. */
	void touch(int x, int y, int z) {
		stale(section(x, y, z));
		near(x, y, z, x & 15, 1, 0, 0);
		near(x, y, z, y & 15, 0, 1, 0);
		near(x, y, z, z & 15, 0, 0, 1);
	}

	private void near(int x, int y, int z, int edge, int dx, int dy, int dz) {
		int side = edge == 0 ? -1 : edge == 15 ? 1 : 0;
		x += dx * side;
		y += dy * side;
		z += dz * side;
		if (side == 0 || x < 0 || y < 0 || z < 0 || x >= build.sx || y >= build.sy || z >= build.sz) return;
		Section s = sections[((z >> 4) * ny + (y >> 4)) * nx + (x >> 4)];
		if (s != null) stale(s);
	}

	private void stale(Section s) {
		if (s.stale) return;
		s.stale = true;
		waiting.add(s);
	}

	/** Benzeriyle değişen blok sayısı. */
	public int adapted() { return adapted; }

	/** Bu sürümde karşılığı olmadığı için atlanan blok sayısı. */
	public int left() { return left; }

	/** Henüz hazırlanmamış bölüm sayısı. */
	public int pending() { return waiting.size(); }

	/** Bir karede hazırlığa giden en uzun süre (ns). */
	public long longest() { return longest; }

	/** Kameraya en yakın bölümlerden başlayarak süresi yettiğince hazırlar. Çizimden önce, her karede. */
	public void prepare(double camX, double camY, double camZ) {
		Object now = painter.models();
		if (now != models) {
			models = now;
			for (Section s : sections) if (s != null) stale(s);
			int color = frameColor;
			frame(0);
			frame(color);
		}
		frame();
		if (waiting.isEmpty()) return;
		for (Section s : waiting) s.distance = distance(s, camX, camY, camZ);
		waiting.sort(Comparator.comparingDouble((Section s) -> s.distance).reversed());
		long start = System.nanoTime(), end = start + BUDGET;
		do {
			Section s = waiting.remove(waiting.size() - 1);
			drop(s);
			s.stale = false;
			if (s.y < top) {
				s.mesh = painter.mesh(this, s.x, s.y, s.z);
				List<Boxes.Box> marks = progress == null ? new ArrayList<Boxes.Box>() : progress.marks(s.x, s.y, s.z, top);
				if (!marks.isEmpty()) s.marks = painter.boxes(marks);
				List<Boxes.Box> lines = outlines ? lines(s.x, s.y, s.z) : new ArrayList<Boxes.Box>();
				if (!lines.isEmpty()) s.lines = painter.boxes(lines);
			}
			if (!s.listed && (s.mesh != null || s.marks != null || s.lines != null)) {
				s.listed = true;
				ready.add(s);
			}
		} while (!waiting.isEmpty() && System.nanoTime() < end);
		longest = Math.max(longest, System.nanoTime() - start);
	}

	private double distance(Section s, double camX, double camY, double camZ) {
		double dx = x + s.x + 8 - camX, dy = y + s.y + 8 - camY, dz = z + s.z + 8 - camZ;
		return dx * dx + dy * dy + dz * dz;
	}

	/** Görüş konisindeki hazır bölümler uzaktan yakına, sonra işaretler ve çerçeve. Liste bir sonraki çağrıya kadar geçerlidir. */
	public List<Object> visible(Eye eye) {
		Ghost.eye = eye;
		if (follower != null) follower.run();
		visible.clear();
		double angle = eye.cone(), cos = Math.cos(angle), sin = Math.sin(angle);
		Section[] in = new Section[ready.size()];
		int n = 0;
		for (Section s : ready) {
			s.distance = distance(s, eye.x, eye.y, eye.z);
			double dx = x + s.x + 8 - eye.x, dy = y + s.y + 8 - eye.y, dz = z + s.z + 8 - eye.z;
			double along = dx * eye.lookX + dy * eye.lookY + dz * eye.lookZ, across = Math.sqrt(Math.max(0, s.distance - along * along));
			// Kürenin koniye uzaklığı: merkez koninin dışındaysa kenara olan dik uzaklık yarıçapı geçmemeli.
			if (s.distance < RADIUS * RADIUS || across * cos - along * sin < RADIUS) in[n++] = s;
		}
		Arrays.sort(in, 0, n, Comparator.comparingDouble((Section s) -> s.distance).reversed());
		for (int i = 0; i < n; i++) if (in[i].mesh != null) visible.add(in[i].mesh);
		for (int i = 0; i < n; i++) if (in[i].lines != null && in[i].distance < LINES * LINES) visible.add(in[i].lines);
		for (int i = 0; i < n; i++) if (in[i].marks != null) visible.add(in[i].marks);
		if (frame != null) visible.add(frame);
		return visible;
	}
}
