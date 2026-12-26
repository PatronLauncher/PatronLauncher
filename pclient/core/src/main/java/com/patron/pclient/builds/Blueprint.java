package com.patron.pclient.builds;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Okunmuş yapı: boyut, blok listesi (palet) ve hücreler. Hücreler 16³ bölümlerde durur; boş bölüm yer kaplamaz. 0 boş hücredir
 * (yapı orada bir şey istemez). Kurulduktan sonra değişmez; döndürme ve aynalama yeni bir yapı verir.
 */
public final class Blueprint {
	/** Atölyenin sınırları: 1,87 milyon bloklu, 330 blok genişliğinde bir ada hayaletle gösterilip yedi saniyede kurulup geri alındı. Daha büyükleri Litematica'ya kalır. */
	public static final int MAX_SIDE = 512, MAX_BLOCKS = 2_000_000;

	/** Yapı atölyenin sınırlarını aşıyor; oyuncuya "okunamadı" yerine bu söylenir. */
	public static final class TooBig extends IllegalArgumentException {
		private static final long serialVersionUID = 1L;

		public TooBig(String message) { super(message); }
	}

	/** Hata (ya da sarıldığı nedenlerden biri) yapının çok büyük olmasından mı. */
	public static boolean tooBig(Throwable t) {
		for (int i = 0; t != null && i < 8; i++, t = t.getCause()) if (t instanceof TooBig) return true;
		return false;
	}

	public final int sx, sy, sz;
	/** Palet; 0 her zaman hava. */
	public final BlockDef[] palette;
	private final char[][] sections;
	private final int nx, ny;
	private final int count;
	/** Sütun başına (z * sx + x) en alttaki ve en üstteki dolu katman; boş sütunda alt > üst. */
	private final short[] low, high;
	private final int[] layers;

	private Blueprint(Builder b) {
		sx = b.sx;
		sy = b.sy;
		sz = b.sz;
		palette = b.palette.toArray(new BlockDef[0]);
		sections = b.sections;
		nx = b.nx;
		ny = b.ny;
		count = b.count;
		low = new short[sx * sz];
		high = new short[sx * sz];
		layers = new int[sy];
		java.util.Arrays.fill(low, Short.MAX_VALUE);
		java.util.Arrays.fill(high, (short) -1);
		for (int s = 0; s < sections.length; s++) {
			if (sections[s] == null) continue;
			int bx = s % nx << 4, by = s / nx % ny << 4, bz = s / nx / ny << 4;
			for (int i = 0; i < 4096; i++) {
				if (sections[s][i] == 0) continue;
				int column = (bz + (i >> 4 & 15)) * sx + bx + (i & 15), y = by + (i >> 8);
				low[column] = (short) Math.min(low[column], y);
				high[column] = (short) Math.max(high[column], y);
				layers[y]++;
			}
		}
	}

	/** Dolu hücre sayısı. */
	public int count() { return count; }

	/** Hücredeki blok (palet sırası); sınırın dışı ve boş hücre 0. */
	public int get(int x, int y, int z) {
		if (x < 0 || y < 0 || z < 0 || x >= sx || y >= sy || z >= sz) return 0;
		char[] s = sections[((z >> 4) * ny + (y >> 4)) * nx + (x >> 4)];
		return s == null ? 0 : s[(y & 15) << 8 | (z & 15) << 4 | x & 15];
	}

	public BlockDef at(int x, int y, int z) { return palette[get(x, y, z)]; }

	/** Boş hücre yapının içinde mi: altında da üstünde de yapının bloğu var (oda, kemer altı). Dünyada oranın da boş olması beklenir. */
	public boolean inside(int x, int y, int z) {
		if (x < 0 || z < 0 || x >= sx || z >= sz) return false;
		int column = z * sx + x;
		return y > low[column] && y < high[column] && get(x, y, z) == 0;
	}

	/** Sürümde aynen duran blokların yüzdesi; tam uyuyorsa 100. */
	public int fit(BlockFallback.Known known) {
		int[] counts = counts();
		int changed = 0;
		for (int i = 1; i < palette.length; i++) {
			BlockDef to = BlockFallback.adapt(palette[i], known);
			if (to == null || !BlockFallback.same(palette[i].name, to.name)) changed += counts[i];
		}
		return Catalog.percent(count, changed);
	}

	/** Katmandaki blok sayısı. */
	public int layer(int y) { return layers[y]; }

	/** Bölüm (16³) hiç blok taşımıyor mu. */
	public boolean emptySection(int x, int y, int z) { return sections[(z * ny + y) * nx + x] == null; }

	/** Blok başına kaç tane gerektiği (palet sırasıyla). */
	public int[] counts() {
		int[] out = new int[palette.length];
		for (char[] s : sections) if (s != null) for (char c : s) out[c]++;
		out[0] = 0;
		return out;
	}

	/** Saat yönünde (yukarıdan bakınca) quarters çeyrek döndürülmüş yapı; mirror: önce doğu–batı aynası. */
	public Blueprint turned(int quarters, boolean mirror) {
		int q = quarters & 3;
		if (q == 0 && !mirror) return this;
		Builder b = new Builder((q & 1) == 0 ? sx : sz, sy, (q & 1) == 0 ? sz : sx);
		int[] map = new int[palette.length];
		for (int i = 1; i < palette.length; i++) map[i] = b.add(Turn.apply(palette[i], q, mirror));
		for (int s = 0; s < sections.length; s++) {
			if (sections[s] == null) continue;
			int bx = s % nx << 4, by = s / nx % ny << 4, bz = s / nx / ny << 4;
			for (int i = 0; i < 4096; i++) {
				int v = sections[s][i];
				if (v == 0) continue;
				int x = bx + (i & 15), y = by + (i >> 8), z = bz + (i >> 4 & 15);
				if (mirror) x = sx - 1 - x;
				switch (q) {
					case 1: b.set(sz - 1 - z, y, x, map[v]); break;
					case 2: b.set(sx - 1 - x, y, sz - 1 - z, map[v]); break;
					case 3: b.set(z, y, sx - 1 - x, map[v]); break;
					default: b.set(x, y, z, map[v]);
				}
			}
		}
		return b.build();
	}

	/**
	 * Blok değişiklikleri uygulanmış yapı: blok adı → yeni ad; boş ad o bloğun yerlerini boş bırakır. Özellikler (yön, yarım
	 * gibi) aynen kalır; yeni blokta olmayanları oyun yok sayar.
	 */
	public Blueprint swapped(Map<String, String> swaps) {
		if (swaps.isEmpty()) return this;
		Builder b = new Builder(sx, sy, sz);
		int[] map = new int[palette.length];
		for (int i = 1; i < palette.length; i++) {
			String to = swaps.get(palette[i].name);
			map[i] = to == null ? b.add(palette[i]) : to.isEmpty() ? 0 : b.add(palette[i].named(to));
		}
		for (int s = 0; s < sections.length; s++) {
			if (sections[s] == null) continue;
			int bx = s % nx << 4, by = s / nx % ny << 4, bz = s / nx / ny << 4;
			for (int i = 0; i < 4096; i++) {
				int v = sections[s][i];
				if (v != 0 && map[v] != 0) b.set(bx + (i & 15), by + (i >> 8), bz + (i >> 4 & 15), map[v]);
			}
		}
		return b.build();
	}

	/** Dosya okuyucuları ve dönüştürmeler bununla kurar; sınırlar burada denetlenir. */
	public static final class Builder {
		private final int sx, sy, sz, nx, ny;
		private final char[][] sections;
		private final List<BlockDef> palette = new ArrayList<>();
		private final Map<BlockDef, Integer> index = new HashMap<>();
		private int count;

		public Builder(int sx, int sy, int sz) {
			if (sx <= 0 || sy <= 0 || sz <= 0) throw new IllegalArgumentException("Yapının boyutu geçersiz");
			if (sx > MAX_SIDE || sy > MAX_SIDE || sz > MAX_SIDE) throw new TooBig("Yapı çok büyük: " + sx + "x" + sy + "x" + sz);
			this.sx = sx;
			this.sy = sy;
			this.sz = sz;
			nx = sx + 15 >> 4;
			ny = sy + 15 >> 4;
			sections = new char[nx * ny * (sz + 15 >> 4)][];
			palette.add(BlockDef.AIR);
		}

		/** Bloğun paletteki sırası (yoksa eklenir); boş sayılan bloklar 0. */
		public int add(BlockDef def) {
			if (def.empty()) return 0;
			Integer at = index.get(def);
			if (at != null) return at;
			if (palette.size() > 65535) throw new IllegalArgumentException("Yapıda çok fazla blok türü var");
			palette.add(def);
			index.put(def, palette.size() - 1);
			return palette.size() - 1;
		}

		public void set(int x, int y, int z, int block) {
			if (x < 0 || y < 0 || z < 0 || x >= sx || y >= sy || z >= sz) return;
			int s = ((z >> 4) * ny + (y >> 4)) * nx + (x >> 4), i = (y & 15) << 8 | (z & 15) << 4 | x & 15;
			if (sections[s] == null) {
				if (block == 0) return;
				sections[s] = new char[4096];
			}
			int old = sections[s][i];
			if (old == 0 && block != 0 && ++count > MAX_BLOCKS) throw new TooBig("Yapı çok büyük: " + MAX_BLOCKS + " bloktan fazla");
			if (old != 0 && block == 0) count--;
			sections[s][i] = (char) block;
		}

		public Blueprint build() { return new Blueprint(this); }
	}
}
