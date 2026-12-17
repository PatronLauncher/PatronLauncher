package com.patron.pclient.util;

/**
 * Duvar arkası eleme: 1.8.9 ve 1.12.2 görüş açısındaki varlıkları duvarın arkasındayken de çizer; kalabalık sunucularda
 * karenin çoğu buna gider. Kameradan varlığın (yarım blok büyütülmüş) kutusuna ışınlar yürütülür; hepsi bir tam bloğa
 * çarparsa varlık görünmüyordur. Yalnızca zaten görünmeyen şeyler atlanır; hiçbir gizli bilgi gösterilmez.
 */
public final class Occlusion {
	/** Gizli bulunan varlık bu sıklıkta yeniden denenir (köşeden çıkan geç görünmesin). */
	static final long HIDDEN_MS = 50;
	/** Görünür bulunan varlık bu sıklıkta yeniden denenir. */
	static final long VISIBLE_MS = 150;
	private static final double MARGIN = 0.5;
	/** Işının yürüyeceği en çok blok; daha uzaktakiler görünür sayılır. */
	private static final int MAX_STEPS = 400;

	private Occlusion() {}

	/** Konumdaki blok görüşü tamamen kapatıyor mu (cam, yaprak, basamak: hayır). */
	public interface Blocks {
		boolean opaque(int x, int y, int z);
	}

	/** Bir varlığın son bilinen durumu. */
	public static final class State {
		private boolean hidden;
		private long next;

		public boolean hidden(long now, Blocks b, double cx, double cy, double cz, double x0, double y0, double z0, double x1, double y1, double z1) {
			if (now < next) return hidden;
			hidden = !visible(b, cx, cy, cz, x0, y0, z0, x1, y1, z1);
			next = now + (hidden ? HIDDEN_MS : VISIBLE_MS);
			return hidden;
		}
	}

	private static int floor(double v) {
		int i = (int) v;
		return v < i ? i - 1 : i;
	}

	public static boolean visible(Blocks b, double cx, double cy, double cz, double x0, double y0, double z0, double x1, double y1, double z1) {
		x0 -= MARGIN;
		y0 -= MARGIN;
		z0 -= MARGIN;
		x1 += MARGIN;
		y1 += MARGIN;
		z1 += MARGIN;
		if (cx >= x0 && cx <= x1 && cy >= y0 && cy <= y1 && cz >= z0 && cz <= z1) return true;
		if (b.opaque(floor(cx), floor(cy), floor(cz))) return true;
		if (clear(b, cx, cy, cz, (x0 + x1) / 2, (y0 + y1) / 2, (z0 + z1) / 2)) return true;
		int nx = points(x1 - x0), ny = points(y1 - y0), nz = points(z1 - z0);
		for (int j = ny; j >= 0; j--)
			for (int i = 0; i <= nx; i++)
				for (int k = 0; k <= nz; k++) {
					if (i > 0 && i < nx && j > 0 && j < ny && k > 0 && k < nz) continue;
					if (clear(b, cx, cy, cz, x0 + (x1 - x0) * i / nx, y0 + (y1 - y0) * j / ny, z0 + (z1 - z0) * k / nz)) return true;
				}
		return false;
	}

	/** Kenar başına ışın aralığı: en çok yaklaşık bir blok. */
	private static int points(double size) { return Math.max(1, Math.min(4, (int) Math.ceil(size))); }

	/** Kameradan noktaya giden ışın hiçbir tam bloğa girmiyor mu (Amanatides-Woo yürüyüşü). */
	private static boolean clear(Blocks b, double ax, double ay, double az, double bx, double by, double bz) {
		int x = floor(ax), y = floor(ay), z = floor(az), ex = floor(bx), ey = floor(by), ez = floor(bz);
		double dx = bx - ax, dy = by - ay, dz = bz - az;
		int sx = dx > 0 ? 1 : -1, sy = dy > 0 ? 1 : -1, sz = dz > 0 ? 1 : -1;
		double stepX = dx == 0 ? Double.MAX_VALUE : Math.abs(1 / dx), stepY = dy == 0 ? Double.MAX_VALUE : Math.abs(1 / dy), stepZ = dz == 0 ? Double.MAX_VALUE : Math.abs(1 / dz);
		double tx = dx == 0 ? Double.MAX_VALUE : (dx > 0 ? x + 1 - ax : ax - x) * stepX;
		double ty = dy == 0 ? Double.MAX_VALUE : (dy > 0 ? y + 1 - ay : ay - y) * stepY;
		double tz = dz == 0 ? Double.MAX_VALUE : (dz > 0 ? z + 1 - az : az - z) * stepZ;
		int steps = Math.abs(ex - x) + Math.abs(ey - y) + Math.abs(ez - z);
		if (steps > MAX_STEPS) return true;
		for (int n = 0; n < steps; n++) {
			if (tx <= ty && tx <= tz) {
				x += sx;
				tx += stepX;
			} else if (ty <= tz) {
				y += sy;
				ty += stepY;
			} else {
				z += sz;
				tz += stepZ;
			}
			if (b.opaque(x, y, z)) return false;
		}
		return true;
	}
}
