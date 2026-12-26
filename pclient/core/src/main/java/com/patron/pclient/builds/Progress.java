package com.patron.pclient.builds;

import com.patron.pclient.platform.WorldPort;
import com.patron.pclient.util.Lists;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Oyuncu yapıyı kendisi kurarken dünyanın yapıyla karşılaştırılması: hangi blok tamam, eksik, yanlış ya da fazla. Dünya her tikte
 * parça parça okunur (oyuncunun çevresi sık, gerisi sırayla); hiçbir şey değiştirilmez.
 */
public final class Progress {
	public static final byte UNKNOWN = 0, DONE = 1, MISSING = 2, WRONG = 3, TURNED = 4, EXTRA = 5;
	private static final int RED = 0xB8FF3040, ORANGE = 0xB8FF9A1F;
	/** Tik başına okumaya ayrılan süre ve her tikte bakılan çevre (blok). */
	private static final long BUDGET = 1_000_000;
	private static final int NEAR = 6;
	/** Oyuncunun seçtiği özellikler; bağlantı, köşe, su gibi kendiliğinden oluşanlar karşılaştırılmaz. */
	private static final List<String> CHOSEN = Lists.of("facing", "axis", "half", "type", "rotation", "hinge", "face", "attachment", "part", "vertical_direction", "layers",
		"candles", "pickles", "flower_amount", "segment_amount", "hanging");

	private final Ghost ghost;
	private final Blueprint build;
	private final WorldPort port;
	private final byte[][] cells;
	private final int nx, ny;
	private final int[] done, layerLeft;
	/** Palet sırası başına, dünyada görülen blok durumunun verilmiş kararı. */
	private final List<Map<Object, Byte>> judged = new ArrayList<>();
	private int total, finished, wrong, turned, extra;
	private int cursor;
	private boolean scanned;

	Progress(Ghost ghost, WorldPort port) {
		this.ghost = ghost;
		this.port = port;
		build = ghost.build;
		nx = build.sx + 15 >> 4;
		ny = build.sy + 15 >> 4;
		cells = new byte[nx * ny * (build.sz + 15 >> 4)][];
		done = new int[build.palette.length];
		layerLeft = new int[build.sy];
		int[] counts = build.counts();
		for (int i = 0; i < counts.length; i++) {
			judged.add(new IdentityHashMap<Object, Byte>());
			if (ghost.states[i] != null) total += counts[i];
		}
		boolean whole = ghost.left() == 0;
		for (int y = 0; y < build.sy; y++) {
			if (whole) layerLeft[y] = build.layer(y);
			else for (int z = 0; z < build.sz; z++) for (int x = 0; x < build.sx; x++) if (ghost.states[build.get(x, y, z)] != null) layerLeft[y]++;
		}
	}

	/** Yapının (bu sürümde var olan) blok sayısı. */
	public int total() { return total; }

	/** Yerine doğru konmuş blok sayısı. */
	public int finished() { return finished; }

	/** Başka bir blok konmuş yer sayısı. */
	public int wrong() { return wrong; }

	/** Blok doğru, yönü yanlış yer sayısı. */
	public int turned() { return turned; }

	/** Yapının içinde boş olması gereken dolu yer sayısı. */
	public int extra() { return extra; }

	/** Bütün yapı en az bir kez okundu mu. */
	public boolean scanned() { return scanned; }

	/** Katmanda henüz doğru konmamış blok sayısı. */
	public int left(int layer) { return layerLeft[layer]; }

	/** Palet sırasındaki bloktan kaçı yerinde. */
	int done(int block) { return done[block]; }

	private int section(int x, int y, int z) { return ((z >> 4) * ny + (y >> 4)) * nx + (x >> 4); }

	byte get(int x, int y, int z) {
		byte[] s = cells[section(x, y, z)];
		return s == null ? UNKNOWN : s[(y & 15) << 8 | (z & 15) << 4 | x & 15];
	}

	/** Hayalet burada çizilmez: blok yerinde ya da yerinde başka bir blok var. */
	boolean hides(int x, int y, int z) {
		byte s = get(x, y, z);
		return s == DONE || s == WRONG || s == TURNED;
	}

	/** Bölümdeki yanlış ve fazla blokların işaretleri (yapının köşesine göre). */
	List<Boxes.Box> marks(int x, int y, int z, int top) {
		byte[] s = cells[section(x, y, z)];
		List<Boxes.Box> out = new ArrayList<>();
		for (int i = 0; s != null && i < s.length; i++) {
			if (s[i] < WRONG) continue;
			int bx = x + (i & 15), by = y + (i >> 8), bz = z + (i >> 4 & 15);
			if (by < top) out.add(new Boxes.Box(bx - 0.004, by - 0.004, bz - 0.004, bx + 1.004, by + 1.004, bz + 1.004, s[i] == TURNED ? ORANGE : RED));
		}
		return out;
	}

	/** Her tikte: oyuncunun çevresi, sonra kalan yerler sırayla. */
	void tick(int[] player) {
		long end = System.nanoTime() + BUDGET;
		if (player != null) {
			int px = player[0] - ghost.x, py = player[1] + 1 - ghost.y, pz = player[2] - ghost.z;
			for (int y = Math.max(0, py - NEAR); y <= Math.min(build.sy - 1, py + NEAR); y++)
				for (int z = Math.max(0, pz - NEAR); z <= Math.min(build.sz - 1, pz + NEAR); z++)
					for (int x = Math.max(0, px - NEAR); x <= Math.min(build.sx - 1, px + NEAR); x++) look(x, y, z);
		}
		int volume = build.sx * build.sy * build.sz;
		for (int n = 0; n < volume; n++) {
			if ((n & 255) == 255 && System.nanoTime() > end) return;
			look(cursor % build.sx, cursor / build.sx / build.sz, cursor / build.sx % build.sz);
			if (++cursor < volume) continue;
			cursor = 0;
			scanned = true;
		}
	}

	private void look(int x, int y, int z) {
		int want = build.get(x, y, z);
		if (want == 0 ? !build.inside(x, y, z) : ghost.states[want] == null) return;
		Object have = port.block(ghost.x + x, ghost.y + y, ghost.z + z);
		if (have == null) return;
		Byte known = judged.get(want).get(have);
		if (known == null) judged.get(want).put(have, known = judge(want, have));
		byte now = known, before = get(x, y, z);
		if (now == before) return;
		int s = section(x, y, z);
		if (cells[s] == null) cells[s] = new byte[4096];
		cells[s][(y & 15) << 8 | (z & 15) << 4 | x & 15] = now;
		count(want, y, before, -1);
		count(want, y, now, 1);
		// Eksik yer zaten hayalet olarak duruyordu; boş iç hücrede gösterilecek bir şey yok.
		if (want == 0 ? before == EXTRA || now == EXTRA : !(before == UNKNOWN && now == MISSING)) ghost.touch(x, y, z);
	}

	private void count(int want, int y, byte status, int by) {
		if (status == EXTRA) extra += by;
		else if (status == WRONG) wrong += by;
		else if (status == TURNED) turned += by;
		else if (status == DONE && want != 0) {
			finished += by;
			done[want] += by;
			layerLeft[y] -= by;
		}
	}

	private byte judge(int want, Object have) {
		if (want == 0) return port.open(have) ? DONE : EXTRA;
		if (have == ghost.states[want]) return DONE;
		// Beklenen de olan da oyunun aynı tablosundan okunur: eski sürümlerde adlar ikisinde de aynı biçimde yazılır.
		byte match = match(port.describe(ghost.states[want]), port.describe(have));
		return match == WRONG && port.open(have) ? MISSING : match;
	}

	/** Oyuncunun koyduğu blok, isteneni karşılıyor mu. */
	static byte match(BlockDef want, BlockDef have) {
		if (!want.name.equals(have.name)) return want.name.equals("grass_block") && have.name.equals("dirt") ? DONE : WRONG;
		for (String p : CHOSEN) {
			String a = want.get(p), b = have.get(p);
			if (a != null && b != null && !a.equals(b)) return TURNED;
		}
		return DONE;
	}

	/** Bakılan yer: istenen blok ve durumu. */
	public static final class Target {
		public final BlockDef want;
		/** wrong: orada başka bir blok var; turned: yalnızca yönü yanlış; extra: orası boş olmalı. */
		public final boolean wrong, turned, extra;

		Target(BlockDef want, byte status) {
			this.want = want;
			wrong = status == WRONG;
			turned = status == TURNED;
			extra = status == EXTRA;
		}
	}

	/** Nişangahın gösterdiği tamamlanmamış hücre: yapının köşesine göre yeri, paletteki sırası, istenen blok ve durumu. */
	public static final class Spot {
		public final int x, y, z, block;
		public final BlockDef want;
		public final byte status;

		Spot(int x, int y, int z, int block, BlockDef want, byte status) {
			this.x = x;
			this.y = y;
			this.z = z;
			this.block = block;
			this.want = want;
			this.status = status;
		}
	}

	/** Nişangahın gösterdiği ilk tamamlanmamış yer (en çok reach blok); önce doğru konmuş bir blok geliyorsa null. */
	public Target target(Eye eye, double reach, int layer) {
		Spot s = spot(eye, reach, layer);
		return s == null ? null : new Target(s.want, s.status);
	}

	public Spot spot(Eye eye, double reach, final int layer) {
		if (eye == null) return null;
		final Spot[] out = new Spot[1];
		eye.walk(new double[] { eye.lookX, eye.lookY, eye.lookZ }, reach, (wx, wy, wz, face) -> {
			int x = wx - ghost.x, y = wy - ghost.y, z = wz - ghost.z;
			if (x >= 0 && y >= 0 && z >= 0 && x < build.sx && y < build.sy && y <= layer && z < build.sz) {
				byte s = get(x, y, z);
				if (s >= MISSING) {
					int block = build.get(x, y, z);
					out[0] = new Spot(x, y, z, block, ghost.defs[block], s);
					return true;
				}
			}
			Object have = port.block(wx, wy, wz);
			return have == null || !port.open(have);
		});
		return out[0];
	}
}
