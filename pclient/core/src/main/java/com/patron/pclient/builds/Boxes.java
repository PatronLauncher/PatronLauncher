package com.patron.pclient.builds;

/** Oyunun blok modeliyle çizmediği bloklar (sandık, kafa, sancak …) hayalette kendi ölçülerinde bir kutu olarak çizilir. */
public final class Boxes {
	/** u, v: dokunun içindeki yer (0–1); shade: yüzün parlaklığı (Minecraft'ın yön gölgesi). */
	public interface Sink {
		void vertex(float x, float y, float z, float u, float v, float shade);
	}

	/** Yüzlerin sırası: üst, alt, kuzey (z−), güney (z+), batı (x−), doğu (x+). */
	public static final int UP = 0, DOWN = 1, NORTH = 2, SOUTH = 3, WEST = 4, EAST = 5;

	/** Düz renkli kutu: yanlış blok işareti, yapının çerçevesi ve blokların kenar çizgileri. */
	public static final class Box {
		final double ax, ay, az, bx, by, bz;
		final int argb;
		/** Yalnızca bu yüz çizilir (çizgiler); -1: hepsi. */
		final int face;

		Box(double ax, double ay, double az, double bx, double by, double bz, int argb) { this(ax, ay, az, bx, by, bz, argb, -1); }

		Box(double ax, double ay, double az, double bx, double by, double bz, int argb, int face) {
			this.ax = ax;
			this.ay = ay;
			this.az = az;
			this.bx = bx;
			this.by = by;
			this.bz = bz;
			this.argb = argb;
			this.face = face;
		}
	}

	public interface ColorSink {
		void vertex(float x, float y, float z, int r, int g, int b, int a);
	}

	private Boxes() {}

	public static void emit(Iterable<Box> boxes, ColorSink out) {
		for (final Box b : boxes)
			emit(b.ax, b.ay, b.az, b.bx, b.by, b.bz, 0, 0, 0, b.face, (x, y, z, u, v, shade) -> {
				float s = 0.5f + shade / 2;
				out.vertex(x, y, z, (int) ((b.argb >> 16 & 255) * s), (int) ((b.argb >> 8 & 255) * s), (int) ((b.argb & 255) * s), b.argb >>> 24);
			});
	}

	/** Altı yüz, her biri dört köşe (dışarıdan bakınca saat yönünün tersine). */
	public static void emit(double ax, double ay, double az, double bx, double by, double bz, double ox, double oy, double oz, Sink out) {
		emit(ax, ay, az, bx, by, bz, ox, oy, oz, -1, out);
	}

	/** only: yalnızca bu yüz (UP … EAST); -1: altısı. */
	public static void emit(double ax, double ay, double az, double bx, double by, double bz, double ox, double oy, double oz, int only, Sink out) {
		float x0 = (float) (ox + ax), y0 = (float) (oy + ay), z0 = (float) (oz + az), x1 = (float) (ox + bx), y1 = (float) (oy + by), z1 = (float) (oz + bz);
		float u0 = (float) ax, u1 = (float) bx, v0 = (float) (1 - by), v1 = (float) (1 - ay), w0 = (float) az, w1 = (float) bz;
		if (only < 0 || only == UP) quad(out, 1f, x0, y1, z0, u0, w0, x0, y1, z1, u0, w1, x1, y1, z1, u1, w1, x1, y1, z0, u1, w0);
		if (only < 0 || only == DOWN) quad(out, 0.5f, x0, y0, z1, u0, w1, x0, y0, z0, u0, w0, x1, y0, z0, u1, w0, x1, y0, z1, u1, w1);
		if (only < 0 || only == NORTH) quad(out, 0.8f, x1, y1, z0, u0, v0, x1, y0, z0, u0, v1, x0, y0, z0, u1, v1, x0, y1, z0, u1, v0);
		if (only < 0 || only == SOUTH) quad(out, 0.8f, x0, y1, z1, u0, v0, x0, y0, z1, u0, v1, x1, y0, z1, u1, v1, x1, y1, z1, u1, v0);
		if (only < 0 || only == WEST) quad(out, 0.6f, x0, y1, z0, w0, v0, x0, y0, z0, w0, v1, x0, y0, z1, w1, v1, x0, y1, z1, w1, v0);
		if (only < 0 || only == EAST) quad(out, 0.6f, x1, y1, z1, w0, v0, x1, y0, z1, w0, v1, x1, y0, z0, w1, v1, x1, y1, z0, w1, v0);
	}

	private static void quad(Sink o, float s, float... v) {
		for (int i = 0; i < 20; i += 5) o.vertex(v[i], v[i + 1], v[i + 2], v[i + 3], v[i + 4], s);
	}
}
