package com.patron.pclient.builds;

import java.util.HashMap;
import java.util.Map;
import java.util.stream.IntStream;

/**
 * Yapının döndürülebilen 3B resmi: her piksel için yapının içinden bir ışın yürütülür. Bloklar oyunun kendi dokularıyla (etkin
 * kaynak paketleriyle) boyanır; dokusu okunamayan blok ortalama rengiyle (builds/colors.txt) çizilir. Oyunun çizicisini
 * kullanmaz, dünya olmadan da çalışır. Çizim arka planda yapılabilir.
 */
public final class Miniature {
	private static final Map<String, int[]> COLORS = new HashMap<>();
	/** Işığın geldiği yön (birim). */
	private static final double SX = 0.48, SY = 0.76, SZ = 0.44;
	private static final double FOV = Math.tan(Math.toRadians(17));

	static {
		for (String line : LegacyBlocks.lines("colors.txt")) {
			String[] p = line.split(" ");
			int[] c = new int[3];
			for (int i = 0; i < 3; i++) c[i] = Integer.parseInt(p[Math.min(i + 1, p.length - 1)], 16);
			COLORS.put(p[0], c);
		}
	}

	/** Palet sırasıyla: üst, yan ve alt renk; tam küp olmayanların kutuları; arkası görünen blokların örtücülüğü. */
	private final int[][] colors;
	private final float[][] shapes;
	private final float[] cover;
	private final BlockTextures.Look[] looks;
	private final Blueprint build;

	public Miniature(Blueprint build) {
		this.build = build;
		int n = build.palette.length;
		colors = new int[n][];
		shapes = new float[n][];
		cover = new float[n];
		looks = new BlockTextures.Look[n];
		for (int i = 1; i < n; i++) {
			BlockDef d = build.palette[i];
			looks[i] = BlockTextures.of(d);
			colors[i] = color(d.name);
			shapes[i] = Shapes.of(d);
			cover[i] = d.name.equals("water") ? 0.7f : d.name.contains("glass") || d.name.equals("ice") ? 0.45f : 1;
		}
	}

	private static int[] color(String name) {
		int[] c = COLORS.get(name);
		if (c == null) c = COLORS.get(name.replaceFirst("^potted_", ""));
		return c != null ? c : new int[] { 0x8A8A8A, 0x8A8A8A, 0x8A8A8A };
	}

	/**
	 * Resmi doldurur (ARGB, boş yer saydam). yaw, pitch: kameranın yapının çevresindeki yeri (derece); zoom: 1'de yapının
	 * tamamı sığar; fine: gölge ve yumuşak kenar (durgun resim için).
	 */
	public void draw(final int[] out, final int w, final int h, float yaw, float pitch, float zoom, final boolean fine) {
		double a = Math.toRadians(yaw), p = Math.toRadians(pitch);
		final double lx = -Math.sin(a) * Math.cos(p), ly = -Math.sin(p), lz = -Math.cos(a) * Math.cos(p);
		final double rx = Math.cos(a), rz = -Math.sin(a), ux = -rz * ly, uy = rz * lx - rx * lz, uz = rx * ly;
		double aspect = w / (double) h, side = Math.hypot(build.sx, build.sz) / 2, half = build.sy / 2.0;
		// Her yönden sığacak uzaklık: yapı dönerken büyüyüp küçülmez.
		double tall = half * Math.cos(p) + side * Math.abs(Math.sin(p)), near = side * Math.cos(p) + half * Math.abs(Math.sin(p));
		double distance = (Math.max(side / aspect, tall) / FOV + near * 0.65) * 1.02 / zoom;
		final double ex = build.sx / 2.0 - lx * distance, ey = build.sy / 2.0 - ly * distance, ez = build.sz / 2.0 - lz * distance;
		final int samples = fine ? 4 : 1;
		final double pixel = 2 * FOV / h;
		IntStream.range(0, h).parallel().forEach(py -> {
			double[] rgba = new double[4];
			for (int px = 0; px < w; px++) {
				double r = 0, g = 0, b = 0, alpha = 0;
				for (int s = 0; s < samples; s++) {
					double ox = samples == 1 ? 0.5 : 0.25 + (s & 1) * 0.5 + (s >> 1) * 0.12 - 0.06, oy = samples == 1 ? 0.5 : 0.25 + (s >> 1) * 0.5 - (s & 1) * 0.12 + 0.06;
					double cx = ((px + ox) / w * 2 - 1) * FOV * aspect, cy = (1 - (py + oy) / h * 2) * FOV;
					trace(ex, ey, ez, lx + rx * cx + ux * cy, ly + uy * cy, lz + rz * cx + uz * cy, fine, pixel, rgba);
					r += rgba[0];
					g += rgba[1];
					b += rgba[2];
					alpha += rgba[3];
				}
				out[py * w + px] = alpha <= 0 ? 0 : (int) (alpha / samples * 255) << 24 | clamp(r / alpha) << 16 | clamp(g / alpha) << 8 | clamp(b / alpha);
			}
		});
	}

	private static int clamp(double v) { return v <= 0 ? 0 : v >= 255 ? 255 : (int) v; }

	/** Işının gördüğü renk (saydamlıkla çarpılmış) ve örtücülük. */
	private void trace(double ox, double oy, double oz, double dx, double dy, double dz, boolean shadow, double pixel, double[] rgba) {
		rgba[0] = rgba[1] = rgba[2] = rgba[3] = 0;
		double[] hit = new double[9];
		double from = 0;
		for (int pass = 0; pass < 12 && rgba[3] < 0.97; pass++) {
			if (!march(ox, oy, oz, dx, dy, dz, from, hit)) return;
			int block = (int) hit[4], face = (int) hit[5];
			BlockTextures.Look look = looks[block];
			int color;
			double alpha;
			if (look != null) {
				int dir = face == 0 ? dx < 0 ? BlockTextures.EAST : BlockTextures.WEST : face == 1 ? dy < 0 ? BlockTextures.UP : BlockTextures.DOWN : dz < 0 ? BlockTextures.SOUTH : BlockTextures.NORTH;
				color = look.sample(dir, hit[0] - hit[6], hit[1] - hit[7], hit[2] - hit[8], hit[3] * pixel);
				alpha = (color >>> 24) / 255.0;
				// Dokunun saydam yeri (cam, yaprak, çiçek): ışın hücreden çıkıp devam eder.
				if (alpha < 0.1) {
					from = exitCell(ox, oy, oz, dx, dy, dz, hit);
					continue;
				}
			} else {
				color = colors[block][face == 1 ? dy < 0 ? 0 : 2 : 1];
				alpha = cover[block];
			}
			double light = light(hit, face, block, (face == 0 ? dx : face == 1 ? dy : dz) < 0, look != null);
			if (shadow && light > 0.45 && facesSun(face, dx, dy, dz) && march(hit[0] + SX * 1e-3, hit[1] + SY * 1e-3, hit[2] + SZ * 1e-3, SX, SY, SZ, 1e-3, new double[9])) light *= 0.68;
			double c = alpha * (1 - rgba[3]);
			rgba[0] += (color >> 16 & 255) * light * c;
			rgba[1] += (color >> 8 & 255) * light * c;
			rgba[2] += (color & 255) * light * c;
			rgba[3] += c;
			if (alpha >= 0.97) return;
			// Camın içinden geçip arkasına bakılır.
			from = leave(ox, oy, oz, dx, dy, dz, hit[3] + 1e-3, block);
		}
	}

	/** Aynı saydam bloktan oluşan kütlenin çıkışı. */
	private double leave(double ox, double oy, double oz, double dx, double dy, double dz, double t, int block) {
		for (int i = 0; i < 64; i++) {
			int x = (int) Math.floor(ox + dx * t), y = (int) Math.floor(oy + dy * t), z = (int) Math.floor(oz + dz * t);
			if (build.get(x, y, z) != block) return t;
			t = Math.min(exit(ox, dx, x, t), Math.min(exit(oy, dy, y, t), exit(oz, dz, z, t))) + 1e-4;
		}
		return t;
	}

	/** Değilen hücrenin (hit[6..8]) ışının çıktığı yerin biraz ötesi. */
	private static double exitCell(double ox, double oy, double oz, double dx, double dy, double dz, double[] hit) {
		double t = hit[3];
		return Math.min(exit(ox, dx, (int) hit[6], t), Math.min(exit(oy, dy, (int) hit[7], t), exit(oz, dz, (int) hit[8], t))) + 1e-4;
	}

	private static double exit(double o, double d, int cell, double t) { return d == 0 ? Double.POSITIVE_INFINITY : Math.max(t, (cell + (d > 0 ? 1 : 0) - o) / d); }

	private static boolean facesSun(int face, double dx, double dy, double dz) { return face == 1 ? dy < 0 : face == 0 ? dx < 0 : dz < 0; }

	/** Yüzün yönü, çevresindeki blokların köşe gölgesi ve bloğun hafif dokusu. front: yüz eksenin artı yönüne bakıyor. */
	private double light(double[] hit, int face, int block, boolean front, boolean textured) {
		double x = hit[0], y = hit[1], z = hit[2];
		int cx = (int) Math.floor(x), cy = (int) Math.floor(y), cz = (int) Math.floor(z);
		double base = face == 1 ? 1.06 : face == 0 ? 0.74 : 0.88;
		// Dokunun yerine: yüz başına 8×8 benek ve bloktan bloğa küçük ton farkı; yere bağlı, hep aynı.
		int u = (int) ((face == 0 ? z : x) * 8), v = (int) ((face == 1 ? z : y) * 8), seed = u * 73856093 ^ v * 19349663 ^ (block + face * 31) * 83492791;
		seed ^= seed >>> 13;
		seed *= 0x5bd1e995;
		int tone = (cx * 92837111 ^ cy * 689287499 ^ cz * 283923481) * 0x5bd1e995;
		if (!textured) base *= 0.93 + (seed >>> 24) / 2550.0 + (tone >>> 28) / 375.0;
		if (shapes[block] != null) return base;
		// Yüzün hemen dışındaki katmanda sekiz komşu.
		int plane = (int) Math.round(face == 0 ? x : face == 1 ? y : z), side = front ? plane : plane - 1;
		double a = face == 0 ? y - Math.floor(y) : x - Math.floor(x), b = face == 2 ? y - Math.floor(y) : z - Math.floor(z);
		int ia = face == 0 ? cy : cx, ib = face == 2 ? cy : cz, near = a < 0.5 ? ia - 1 : ia + 1, far = b < 0.5 ? ib - 1 : ib + 1;
		double wa = Math.abs(a - 0.5) * 2, wb = Math.abs(b - 0.5) * 2, dark = 0;
		if (solid(face, side, near, ib)) dark += wa * wa * 0.3;
		if (solid(face, side, ia, far)) dark += wb * wb * 0.3;
		if (solid(face, side, near, far)) dark += wa * wb * 0.16;
		return base * (1 - Math.min(0.5, dark));
	}

	private boolean solid(int face, int plane, int a, int b) {
		int i = face == 0 ? build.get(plane, a, b) : face == 1 ? build.get(a, plane, b) : build.get(a, b, plane);
		return i != 0 && shapes[i] == null && cover[i] >= 1;
	}

	/** Işının değdiği ilk yüz: hit = x, y, z, uzaklık, blok, yüzün ekseni. */
	private boolean march(double ox, double oy, double oz, double dx, double dy, double dz, double from, double[] hit) {
		double ix = 1 / dx, iy = 1 / dy, iz = 1 / dz, enter = from, leave = 1e9;
		double x1 = -ox * ix, x2 = (build.sx - ox) * ix, y1 = -oy * iy, y2 = (build.sy - oy) * iy, z1 = -oz * iz, z2 = (build.sz - oz) * iz;
		// Yapının içinden (camın arkasından) devam ederken: en son geçilen yüz, en yakın hücre sınırıdır.
		double fx = edge(ox + dx * from), fy = edge(oy + dy * from), fz = edge(oz + dz * from);
		int face = fx < fy && fx < fz ? 0 : fy < fz ? 1 : 2;
		if (Math.min(x1, x2) > enter) {
			enter = Math.min(x1, x2);
			face = 0;
		}
		if (Math.min(y1, y2) > enter) {
			enter = Math.min(y1, y2);
			face = 1;
		}
		if (Math.min(z1, z2) > enter) {
			enter = Math.min(z1, z2);
			face = 2;
		}
		leave = Math.min(Math.max(x1, x2), Math.min(Math.max(y1, y2), Math.max(z1, z2)));
		if (enter >= leave) return false;
		double t = enter;
		int x = cell(ox + dx * (t + 1e-6), build.sx), y = cell(oy + dy * (t + 1e-6), build.sy), z = cell(oz + dz * (t + 1e-6), build.sz);
		int sx = dx > 0 ? 1 : -1, sy = dy > 0 ? 1 : -1, sz = dz > 0 ? 1 : -1;
		while (x >= 0 && y >= 0 && z >= 0 && x < build.sx && y < build.sy && z < build.sz) {
			int size = 1;
			if (build.emptySection(x >> 4, y >> 4, z >> 4)) size = 16;
			else {
				int block = build.get(x, y, z);
				if (block != 0 && (shapes[block] == null ? put(hit, ox, oy, oz, dx, dy, dz, t, block, face, x, y, z) : boxes(hit, ox - x, oy - y, oz - z, ox, oy, oz, dx, dy, dz, ix, iy, iz, from, block, x, y, z))) return true;
			}
			// Hücrenin (boş bölümde bütün bölümün) çıkışına atlanır.
			int bx = x & -size, by = y & -size, bz = z & -size;
			double tx = (bx + (dx > 0 ? size : 0) - ox) * ix, ty = (by + (dy > 0 ? size : 0) - oy) * iy, tz = (bz + (dz > 0 ? size : 0) - oz) * iz;
			if (tx <= ty && tx <= tz) {
				t = tx;
				face = 0;
				x = dx > 0 ? bx + size : bx - 1;
				if (size > 1) {
					y = inside(oy + dy * t, by, size);
					z = inside(oz + dz * t, bz, size);
				}
			} else if (ty <= tz) {
				t = ty;
				face = 1;
				y = dy > 0 ? by + size : by - 1;
				if (size > 1) {
					x = inside(ox + dx * t, bx, size);
					z = inside(oz + dz * t, bz, size);
				}
			} else {
				t = tz;
				face = 2;
				z = dz > 0 ? bz + size : bz - 1;
				if (size > 1) {
					x = inside(ox + dx * t, bx, size);
					y = inside(oy + dy * t, by, size);
				}
			}
		}
		return false;
	}

	private static double edge(double v) { return Math.abs(v - Math.rint(v)); }

	private static int cell(double v, int size) { return Math.max(0, Math.min(size - 1, (int) Math.floor(v))); }

	private static int inside(double v, int from, int size) { return Math.max(from, Math.min(from + size - 1, (int) Math.floor(v))); }

	private static boolean put(double[] hit, double ox, double oy, double oz, double dx, double dy, double dz, double t, int block, int face, int x, int y, int z) {
		hit[6] = x;
		hit[7] = y;
		hit[8] = z;
		hit[0] = ox + dx * t + (face == 0 ? 0 : dx * 1e-6);
		hit[1] = oy + dy * t + (face == 1 ? 0 : dy * 1e-6);
		hit[2] = oz + dz * t + (face == 2 ? 0 : dz * 1e-6);
		hit[3] = t;
		hit[4] = block;
		hit[5] = face;
		return true;
	}

	/** Hücredeki kutuların ışına en yakın yüzü (rx, ry, rz: ışının başı, hücreye göre). */
	private boolean boxes(double[] hit, double rx, double ry, double rz, double ox, double oy, double oz, double dx, double dy, double dz, double ix, double iy, double iz, double from, int block, int x, int y, int z) {
		float[] s = shapes[block];
		double best = Double.MAX_VALUE;
		int face = 1;
		for (int i = 0; i < s.length; i += 6) {
			double ax = (s[i] - rx) * ix, bx = (s[i + 3] - rx) * ix, ay = (s[i + 1] - ry) * iy, by = (s[i + 4] - ry) * iy, az = (s[i + 2] - rz) * iz, bz = (s[i + 5] - rz) * iz;
			double nx = Math.min(ax, bx), ny = Math.min(ay, by), nz = Math.min(az, bz), near = Math.max(nx, Math.max(ny, nz)), far = Math.min(Math.max(ax, bx), Math.min(Math.max(ay, by), Math.max(az, bz)));
			if (near > far || near < from || near >= best) continue;
			best = near;
			face = near == nx ? 0 : near == ny ? 1 : 2;
		}
		return best != Double.MAX_VALUE && put(hit, ox, oy, oz, dx, dy, dz, best, block, face, x, y, z);
	}
}
