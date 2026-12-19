package com.patron.pclient.cosmetics;

import java.util.Arrays;
import java.util.List;

/**
 * Vitrindeki 3B oyuncu: skin ve kozmetikler yazılımla bir piksel dizisine çizilir. Böylece gardırop her Minecraft sürümünde
 * aynı koddan, aynı görünümle gelir (oyunun model çizimi sürümden sürüme değişir). Uzay oyuncu modelinindir: y aşağı,
 * ön -z, birim blok; köşeler {@link CosmeticPack} ile aynı biçimdedir.
 * Bir örnek aynı anda tek iş parçacığında kullanılır.
 */
public final class Mannequin {
	/** Oyundaki duruşlar; kozmetik animasyonları da bunlara göre seçilir. */
	public enum Pose {
		IDLE, WALK, SPRINT, SNEAK, FLY;

		CosmeticPack.State state() { return CosmeticPack.State.valueOf(name()); }
	}

	/** Saydamlık sınırları: altı çizilmez, üstü tam dolu sayılır. */
	static final int CUT = 26, SOLID = 250;
	/** Kameranın oyuncuya uzaklığı (blok): küçük değer perspektifi artırır. */
	private static final float CAMERA = 5.5f;
	/** Oyuncunun ortası (tepesi -0.5, ayağı 1.5). */
	private static final float MIDDLE = 0.5f;
	private static final int CORNER = 5, PARTS = CosmeticPack.Part.values().length;
	private static final float[] ZERO = new float[3];
	private static final float[][][] WIDE = body(false), SLIM = body(true);
	/** Petin oyuncunun yanındaki yeri (1/16 blok): sağ önünde, oyundakinden yakın. */
	private static final float PET_X = -14, PET_Z = -5;
	private static final float[][] CAPE = box(-5, 0, -1, 10, 16, 1, 0, 0, 0, 64, 32);

	/** Bakış: yaw oyuncunun dönüşü (0 önden, 180 arkadan), pitch kameranın eğimi; derece. */
	public float yaw, pitch;
	/** Başın bakışı (derece). */
	public float headYaw, headPitch;
	/** Yeni takılan kozmetiğin parlaması: 1 bembeyaz, 0 normal. */
	public String flashId;
	/** Oyuncunun oynadığı emote ve saniyesi; null: duruş. */
	public Dress dance;
	public double danceTime;
	public float flash;

	// Kare içindeki dörtgenler: köşe başına x, y (blok), 1/uzaklık, u, v.
	private float[] corners = new float[4096];
	private int[] shade = new int[512], add = new int[512];
	private Pixels[] textures = new Pixels[512];
	private int quads;
	private float[] depth = new float[0];

	/** Oyuncuyu ve takılanları out dizisine (w×h, ARGB, saydam zemin) çizer. scale: bir bloğun piksel boyu; cx, cy: oyuncunun ortasının yeri. */
	public void draw(int[] out, int w, int h, float scale, float cx, float cy, Pixels skin, boolean slim, List<Dress> worn, Pose from, Pose to, float blend, double seconds) {
		collect(skin, slim, worn, from, to, blend, seconds);
		raster(out, w, h, scale, cx, cy);
	}

	/** Kozmetiği oyuncunun üstünde, kadraja sığdırarak çizer (market kartı). */
	public void portrait(int[] out, int w, int h, Pixels skin, boolean slim, Dress dress, double seconds) {
		// Petin kendisi görünür; oyuncu yanında küçültürdü.
		if (dress.pet()) {
			alone(out, w, h, h / 2f, dress, Pose.IDLE, Pose.IDLE, 1, seconds, 1.12f);
			return;
		}
		boolean emote = dress.emote != null;
		List<Dress> worn = emote ? java.util.Collections.<Dress>emptyList() : java.util.Collections.singletonList(dress);
		dance = emote ? dress : null;
		danceTime = seconds;
		collect(skin, slim, worn, Pose.IDLE, Pose.IDLE, 1, seconds);
		// Kadraj: kozmetiğin kendisi ve durduğu gövde bölgesi.
		boolean head = dress.slot.equals("hat") || dress.slot.equals("face");
		float x1 = emote ? -0.3f : head ? -0.42f : -0.5f, x2 = -x1, y1 = emote ? 0 : head ? -0.85f : -0.8f, y2 = head ? 0.1f : dress.aura() ? 1.55f : 0.65f;
		for (int q = 0; q < quads; q++) {
			// Emote'ta kadraj hareket eden gövdenin kendisidir.
			if (textures[q] == skin && !emote) continue;
			for (int i = 0; i < 4; i++) {
				float x = corners[(q * 4 + i) * CORNER], y = corners[(q * 4 + i) * CORNER + 1];
				x1 = Math.min(x1, x);
				x2 = Math.max(x2, x);
				y1 = Math.min(y1, y);
				y2 = Math.max(y2, y);
			}
		}
		float scale = Math.min(w / (x2 - x1), h / (y2 - y1)) * 0.92f;
		raster(out, w, h, scale, w / 2f - (x1 + x2) / 2 * scale, h / 2f - (y1 + y2) / 2 * scale);
	}

	/** Yalnızca kozmetik, oyuncu olmadan: kendi ortası çevresinde döner, her yönden tuvale sığar. zoom 1: tam sığdır; cy: ortasının yeri. */
	public void alone(int[] out, int w, int h, float cy, Dress dress, Pose from, Pose to, float blend, double seconds, float zoom) {
		// Ölçü duran halinden alınır: animasyon oynarken görüntü büyüyüp küçülmez.
		float[] box = { 1e9f, 1e9f, 1e9f, -1e9f, -1e9f, -1e9f };
		float[][] parts = new float[PARTS][];
		for (CosmeticPack.Part p : CosmeticPack.Part.values()) parts[p.ordinal()] = matrix(null, 0, 0, 0, p.x / 16, p.y / 16);
		if (dress.pack == null) for (float[] v : CAPE) grow(box, hung(parts, 0), v);
		else for (CosmeticPack.Mesh m : dress.pack.mesh(CosmeticPack.State.IDLE, CosmeticPack.State.IDLE, 1, 0)) grow(box, parts[m.part.ordinal()], m.vertices);
		if (box[3] < box[0]) box = new float[6];
		float x = (box[0] + box[3]) / 2, y = (box[1] + box[4]) / 2, z = (box[2] + box[5]) / 2;
		float side = (float) Math.hypot(box[3] - x, box[5] - z), tall = box[4] - y;
		float scale = Math.min(w / 2f / Math.max(0.1f, side), Math.min(cy, h - cy) / Math.max(0.1f, tall + side * 0.25f)) * 0.82f * zoom;
		float[] view = matrix(matrix(null, pitch, 0, 0, 0, 0), 0, yaw, 0, 0, 0);
		for (CosmeticPack.Part p : CosmeticPack.Part.values())
			parts[p.ordinal()] = CosmeticPack.matrix(view, ZERO, new float[] { 0, 0, 0, p.x / 16 - x, p.y / 16 - y, -z, 1, 1, 1 });
		quads = 0;
		dress(dress, parts, (float) Math.sin(seconds * 1.6) * 2.5f, from, to, blend, seconds);
		raster(out, w, h, scale, w / 2f, cy);
	}

	private static void grow(float[] box, float[] m, float[] v) {
		for (int i = 0; i < v.length; i += CosmeticPack.STRIDE) for (int k = 0; k < 3; k++) {
			float at = m[k * 4] * v[i] + m[k * 4 + 1] * v[i + 1] + m[k * 4 + 2] * v[i + 2] + m[k * 4 + 3];
			box[k] = Math.min(box[k], at);
			box[k + 3] = Math.max(box[k + 3], at);
		}
	}

	/** Pelerinin yeri: omuz hizasına asılır, desenli yüzü dışarı bakar. */
	private static float[] hung(float[][] parts, float angle) {
		float[] back = CosmeticPack.matrix(parts[CosmeticPack.Part.BODY.ordinal()], ZERO, new float[] { angle, 0, 0, 0, 0, 2 / 16f, 1, 1, 1 });
		return matrix(back, 0, 180, 0, 0, 0);
	}

	// --- Duruş ---

	/** Parça başına 6 sayı: dönüş (derece), kayma (1/16 blok); son satır bütün oyuncunun eğimi. */
	private static float[][] stance(Pose pose, double t) {
		float[][] p = new float[PARTS + 1][6];
		float[] head = p[0], body = p[1], ra = p[2], la = p[3], rl = p[4], ll = p[5];
		float sway = (float) Math.toDegrees(Math.cos(t * 1.8) * 0.05 + 0.05), nod = (float) Math.toDegrees(Math.sin(t * 1.34) * 0.05);
		ra[2] = sway;
		la[2] = -sway;
		ra[0] = nod;
		la[0] = -nod;
		switch (pose) {
			case WALK:
			case SPRINT: {
				boolean run = pose == Pose.SPRINT;
				double step = t * (run ? 11 : 6.5);
				float swing = (float) Math.cos(step) * (run ? 62 : 34);
				rl[0] = swing;
				ll[0] = -swing;
				ra[0] -= swing * 0.9f;
				la[0] += swing * 0.9f;
				p[PARTS][4] = (float) -Math.abs(Math.sin(step)) * (run ? 1.6f : 0.7f);
				if (run) p[PARTS][0] = 9;
				break;
			}
			case SNEAK:
				body[0] = 28.6f;
				body[4] = 3.2f;
				head[4] = 4.2f;
				ra[0] += 23;
				la[0] += 23;
				ra[4] = la[4] = 3.2f;
				rl[4] = ll[4] = 0.2f;
				rl[5] = ll[5] = 4;
				break;
			case FLY: {
				float hover = (float) Math.sin(t * 2.2);
				p[PARTS][0] = 62 + hover * 3;
				p[PARTS][4] = hover * 1.2f;
				head[0] = -48;
				ra[2] = 22 + hover * 4;
				la[2] = -ra[2];
				rl[2] = 5;
				ll[2] = -5;
				rl[0] = hover * 4;
				ll[0] = -rl[0];
				break;
			}
			default:
		}
		return p;
	}

	/** Pelerinin sırttan açılma açısı (derece). */
	private static float capeAngle(Pose pose, double t) {
		float wave = (float) Math.sin(t * 1.6);
		switch (pose) {
			case WALK: return 26 + (float) Math.sin(t * 6.5) * 5;
			case SPRINT: return 54 + (float) Math.sin(t * 11) * 6;
			case SNEAK: return 8 + wave * 2;
			case FLY: return 14 + (float) Math.sin(t * 7) * 4;
			default: return 7 + wave * 2.5f;
		}
	}

	private static float mix(float a, float b, float f) { return a + (b - a) * f; }

	// --- Dörtgenlerin toplanması ---

	private void collect(Pixels skin, boolean slim, List<Dress> worn, Pose from, Pose to, float blend, double seconds) {
		quads = 0;
		float[][] stance = stance(to, seconds);
		float cape = capeAngle(to, seconds);
		if (blend < 1 && from != to) {
			float[][] old = stance(from, seconds);
			for (int i = 0; i < stance.length; i++) for (int k = 0; k < 6; k++) stance[i][k] = mix(old[i][k], stance[i][k], blend);
			cape = mix(capeAngle(from, seconds), cape, blend);
		}
		stance[0][0] += headPitch;
		stance[0][1] += headYaw;
		if (dance != null) dance(stance);
		float[] lean = stance[PARTS];
		float[] view = matrix(matrix(null, pitch, 0, 0, 0, 0), 0, yaw, 0, 0, 0);
		// Eğim oyuncunun ortası çevresindedir.
		float[] root = CosmeticPack.matrix(view, new float[] { 0, MIDDLE, 0 }, new float[] { lean[0], 0, 0, 0, lean[4] / 16 - MIDDLE, 0, 1, 1, 1 });
		float[][] parts = new float[PARTS][];
		for (CosmeticPack.Part p : CosmeticPack.Part.values()) {
			float[] s = stance[p.ordinal()];
			parts[p.ordinal()] = CosmeticPack.matrix(root, ZERO, new float[] { s[0], s[1], s[2], (p.x + s[3]) / 16, (p.y + s[4]) / 16, s[5] / 16, 1, 1, 1 });
		}
		float[][][] body = slim ? SLIM : WIDE;
		for (CosmeticPack.Part p : CosmeticPack.Part.values()) if (p != CosmeticPack.Part.ROOT) for (int i = 0; i < 12; i++) {
			float[] v = body[p.ordinal()][i];
			// İç katman kapalı bir kutudur, arkası hiç görünmez; dış katmanın boş yüzleri atlanır.
			if (i < 6 ? facing(parts[p.ordinal()], v) : skin.painted(v)) add(parts[p.ordinal()], v, skin, false, 0);
		}
		for (Dress d : worn) {
			// Oyuncu eğilse de aura ve pet yerinde kalır.
			parts[CosmeticPack.Part.ROOT.ordinal()] = d.pet() ? CosmeticPack.matrix(view, ZERO, new float[] { 0, 0, 0, PET_X / 16, 0, PET_Z / 16, 1, 1, 1 }) : view;
			dress(d, parts, cape, from, to, blend, seconds);
		}
	}

	/** Duruşu emote'un o anına çevirir. */
	private void dance(float[][] stance) {
		float[] v = new float[Emote.VALUES];
		for (CosmeticPack.Part p : CosmeticPack.Part.values()) {
			int at = p.ordinal() * Emote.STRIDE;
			if (p == CosmeticPack.Part.ROOT) continue;
			float[] s = stance[p.ordinal()];
			for (int k = 0; k < 3; k++) v[at + 3 + k] = (float) Math.toRadians(s[k]);
			v[at] = p.x + s[3];
			v[at + 1] = p.y + s[4];
			v[at + 2] = s[5];
		}
		dance.emote.apply(v, dance.emote.showcase(danceTime), 1);
		for (CosmeticPack.Part p : CosmeticPack.Part.values()) {
			int at = p.ordinal() * Emote.STRIDE;
			if (p == CosmeticPack.Part.ROOT) continue;
			float[] s = stance[p.ordinal()];
			for (int k = 0; k < 3; k++) s[k] = (float) Math.toDegrees(v[at + 3 + k]);
			s[3] = v[at] - p.x;
			s[4] = v[at + 1] - p.y;
			s[5] = v[at + 2];
		}
	}

	private void dress(Dress d, float[][] parts, float cape, Pose from, Pose to, float blend, double seconds) {
		int white = d.id.equals(flashId) ? Math.round(Math.max(0, Math.min(1, flash)) * 255) : 0;
		if (d.pack == null) {
			float[] at = hung(parts, cape);
			for (float[] v : CAPE) add(at, v, d.texture, false, white);
			return;
		}
		for (CosmeticPack.Mesh m : d.pack.mesh(from.state(), to.state(), blend, seconds)) {
			float[] at = parts[m.part.ordinal()];
			add(at, m.vertices, d.texture, d.aura(), white);
			if (d.glow != null) add(at, CosmeticPack.bright(m.vertices, true), d.glow, true, white);
		}
	}

	private static float[] matrix(float[] parent, float rx, float ry, float rz, float x, float y) {
		return CosmeticPack.matrix(parent, ZERO, new float[] { rx, ry, rz, x, y, 0, 1, 1, 1 });
	}

	private void add(float[] m, float[] v, Pixels texture, boolean bright, int white) {
		for (int q = 0; q < v.length; q += 4 * CosmeticPack.STRIDE) {
			if (quads == textures.length) {
				corners = Arrays.copyOf(corners, corners.length * 2);
				shade = Arrays.copyOf(shade, quads * 2);
				add = Arrays.copyOf(add, quads * 2);
				textures = Arrays.copyOf(textures, quads * 2);
			}
			if ((quads + 1) * 4 * CORNER > corners.length) corners = Arrays.copyOf(corners, corners.length * 2);
			for (int i = 0; i < 4; i++) {
				int from = q + i * CosmeticPack.STRIDE, to = (quads * 4 + i) * CORNER;
				float x = v[from], y = v[from + 1], z = v[from + 2];
				float near = 1 / Math.max(0.2f, CAMERA + m[8] * x + m[9] * y + m[10] * z + m[11]);
				corners[to] = (m[0] * x + m[1] * y + m[2] * z + m[3]) * CAMERA * near;
				corners[to + 1] = (m[4] * x + m[5] * y + m[6] * z + m[7]) * CAMERA * near;
				corners[to + 2] = near;
				corners[to + 3] = v[from + 3];
				corners[to + 4] = v[from + 4];
			}
			textures[quads] = texture;
			shade[quads] = bright ? 256 : light(m, v[q + 5], v[q + 6], v[q + 7]);
			add[quads++] = white;
		}
	}

	/** Yüz kameraya dönük mü. */
	private static boolean facing(float[] m, float[] v) {
		float x = m[0] * v[0] + m[1] * v[1] + m[2] * v[2] + m[3], y = m[4] * v[0] + m[5] * v[1] + m[6] * v[2] + m[7], z = m[8] * v[0] + m[9] * v[1] + m[10] * v[2] + m[11];
		float nx = m[0] * v[5] + m[1] * v[6] + m[2] * v[7], ny = m[4] * v[5] + m[5] * v[6] + m[6] * v[7], nz = m[8] * v[5] + m[9] * v[6] + m[10] * v[7];
		return nx * x + ny * y + nz * (z + CAMERA) < 0;
	}

	/** Yüzün aydınlığı (256: tam). Işık kameranın sol üstündedir; arkası görünen yüzün normali çevrilir. */
	private static int light(float[] m, float nx, float ny, float nz) {
		float x = m[0] * nx + m[1] * ny + m[2] * nz, y = m[4] * nx + m[5] * ny + m[6] * nz, z = m[8] * nx + m[9] * ny + m[10] * nz;
		if (z > 0) {
			x = -x;
			y = -y;
			z = -z;
		}
		float key = Math.max(0, -0.38f * x - 0.66f * y - 0.65f * z), fill = Math.max(0, 0.75f * x - 0.2f * y - 0.63f * z);
		return Math.round(256 * Math.min(1.06f, 0.54f + 0.44f * key + 0.16f * fill));
	}

	// --- Piksellere çizim ---

	private void raster(int[] out, int w, int h, float scale, float cx, float cy) {
		Arrays.fill(out, 0, w * h, 0);
		if (depth.length < w * h) depth = new float[w * h];
		Arrays.fill(depth, 0, w * h, 0);
		for (int pass = 0; pass < 2; pass++)
			for (int q = 0; q < quads; q++) {
				if (pass == 1 && !textures[q].translucent) continue;
				triangle(out, w, h, scale, cx, cy, q, 1, 2, pass == 1);
				triangle(out, w, h, scale, cx, cy, q, 2, 3, pass == 1);
			}
	}

	private void triangle(int[] out, int w, int h, float scale, float cx, float cy, int q, int ib, int ic, boolean mix) {
		float[] c = corners;
		int a = q * 4 * CORNER, b = a + ib * CORNER, d = a + ic * CORNER;
		float ax = cx + c[a] * scale, ay = cy + c[a + 1] * scale, bx = cx + c[b] * scale, by = cy + c[b + 1] * scale, dx = cx + c[d] * scale, dy = cy + c[d + 1] * scale;
		float area = (bx - ax) * (dy - ay) - (by - ay) * (dx - ax);
		if (Math.abs(area) < 1e-4f) return;
		int x1 = Math.max(0, (int) Math.floor(Math.min(ax, Math.min(bx, dx)))), x2 = Math.min(w - 1, (int) Math.ceil(Math.max(ax, Math.max(bx, dx))));
		int y1 = Math.max(0, (int) Math.floor(Math.min(ay, Math.min(by, dy)))), y2 = Math.min(h - 1, (int) Math.ceil(Math.max(ay, Math.max(by, dy))));
		Pixels t = textures[q];
		// Komşu yüzün pikseli sızmasın: okunan piksel dörtgenin kendi dikdörtgeninde kalır.
		int c2 = a + 2 * CORNER;
		int u1 = (int) Math.floor(Math.min(c[a + 3], c[c2 + 3]) * t.w + 1e-3f), u2 = (int) Math.ceil(Math.max(c[a + 3], c[c2 + 3]) * t.w - 1e-3f) - 1;
		int v1 = (int) Math.floor(Math.min(c[a + 4], c[c2 + 4]) * t.h + 1e-3f), v2 = (int) Math.ceil(Math.max(c[a + 4], c[c2 + 4]) * t.h - 1e-3f) - 1;
		u1 = Math.max(0, Math.min(t.w - 1, u1));
		v1 = Math.max(0, Math.min(t.h - 1, v1));
		u2 = Math.max(u1, Math.min(t.w - 1, u2));
		v2 = Math.max(v1, Math.min(t.h - 1, v2));
		float inv = 1 / area, na = c[a + 2], nb = c[b + 2], nd = c[d + 2];
		float uwA = c[a + 3] * t.w * na, uwB = c[b + 3] * t.w * nb, uwD = c[d + 3] * t.w * nd;
		float vwA = c[a + 4] * t.h * na, vwB = c[b + 4] * t.h * nb, vwD = c[d + 4] * t.h * nd;
		float stepA = (by - dy) * inv, stepB = (dy - ay) * inv;
		int mul = shade[q], white = add[q];
		for (int y = y1; y <= y2; y++) {
			float px = x1 + 0.5f, py = y + 0.5f;
			float wa = ((bx - px) * (dy - py) - (by - py) * (dx - px)) * inv, wb = ((dx - px) * (ay - py) - (dy - py) * (ax - px)) * inv;
			// Satırın üçgen içinde kalan aralığı: dışarıdaki pikseller gezilmez.
			float first = Math.max(enter(wa, stepA), Math.max(enter(wb, stepB), enter(1 - wa - wb, -stepA - stepB)));
			float last = Math.min(leave(wa, stepA), Math.min(leave(wb, stepB), leave(1 - wa - wb, -stepA - stepB)));
			int skip = Math.max(0, (int) first - 1), end = last > x2 - x1 ? x2 : Math.min(x2, x1 + (int) last + 1);
			wa += stepA * skip;
			wb += stepB * skip;
			for (int x = x1 + skip, at = y * w + x; x <= end; x++, at++, wa += stepA, wb += stepB) {
				float wd = 1 - wa - wb;
				if (wa < -1e-5f || wb < -1e-5f || wd < -1e-5f) continue;
				float near = wa * na + wb * nb + wd * nd;
				if (near < depth[at]) continue;
				int u = (int) ((wa * uwA + wb * uwB + wd * uwD) / near), v = (int) ((wa * vwA + wb * vwB + wd * vwD) / near);
				int color = t.argb[Math.max(v1, Math.min(v2, v)) * t.w + Math.max(u1, Math.min(u2, u))], alpha = color >>> 24;
				if (alpha < CUT || alpha >= SOLID == mix) continue;
				int r = (color >> 16 & 255) * mul >> 8, g = (color >> 8 & 255) * mul >> 8, bl = (color & 255) * mul >> 8;
				if (white > 0) {
					r += (255 - r) * white >> 8;
					g += (255 - g) * white >> 8;
					bl += (255 - bl) * white >> 8;
				}
				if (r > 255) r = 255;
				if (g > 255) g = 255;
				if (bl > 255) bl = 255;
				if (!mix) {
					depth[at] = near;
					out[at] = 0xFF000000 | r << 16 | g << 8 | bl;
					continue;
				}
				int under = out[at], ua = under >>> 24, keep = ua * (255 - alpha) / 255, sum = alpha + keep;
				out[at] = sum << 24 | (r * alpha + (under >> 16 & 255) * keep) / sum << 16 | (g * alpha + (under >> 8 & 255) * keep) / sum << 8 | (bl * alpha + (under & 255) * keep) / sum;
			}
		}
	}

	/** value + step × k değerinin sıfırı geçtiği ilk ve son k. */
	private static float enter(float value, float step) { return step > 0 ? Math.min(1e6f, -value / step) : value < -1e-4f && step == 0 ? 1e6f : 0; }

	private static float leave(float value, float step) { return step < 0 ? Math.max(-2, -value / step) : 1e6f; }

	// --- Oyuncunun kutuları ---

	private static float[][][] body(boolean slim) {
		int arm = slim ? 3 : 4;
		float[][][] out = new float[PARTS][][];
		out[0] = boxes(CosmeticPack.Part.HEAD, -4, -8, -4, 8, 8, 8, 0, 0, 32, 0, 0.5f);
		out[1] = boxes(CosmeticPack.Part.BODY, -4, 0, -2, 8, 12, 4, 16, 16, 16, 32, 0.25f);
		out[2] = boxes(CosmeticPack.Part.RIGHT_ARM, -4 - arm, 0, -2, arm, 12, 4, 40, 16, 40, 32, 0.25f);
		out[3] = boxes(CosmeticPack.Part.LEFT_ARM, 4, 0, -2, arm, 12, 4, 32, 48, 48, 48, 0.25f);
		out[4] = boxes(CosmeticPack.Part.RIGHT_LEG, -3.9f, 12, -2, 4, 12, 4, 0, 16, 0, 32, 0.25f);
		out[5] = boxes(CosmeticPack.Part.LEFT_LEG, -0.1f, 12, -2, 4, 12, 4, 16, 48, 0, 48, 0.25f);
		return out;
	}

	/** Parçanın iç ve dış katmanı (ceket, şapka…). */
	private static float[][] boxes(CosmeticPack.Part part, float x, float y, float z, int w, int h, int d, int u, int v, int outerU, int outerV, float grow) {
		float[][] inner = box(x, y, z, w, h, d, u, v, 0, 64, 64), outer = box(x, y, z, w, h, d, outerU, outerV, grow, 64, 64), out = new float[12][];
		for (int i = 0; i < 6; i++) {
			out[i] = place(inner[i], part);
			out[i + 6] = place(outer[i], part);
		}
		return out;
	}

	/** Köşeleri parçanın merkezine göre kaydırır. */
	private static float[] place(float[] v, CosmeticPack.Part part) {
		for (int i = 0; i < v.length; i += CosmeticPack.STRIDE) {
			v[i] -= part.x / 16;
			v[i + 1] -= part.y / 16;
		}
		return v;
	}

	/** Minecraft düzeninde (üst, alt, sağ, ön, sol, arka) dokulu kutunun altı yüzü. */
	private static float[][] box(float x, float y, float z, int w, int h, int d, int u, int v, float grow, int texW, int texH) {
		float x1 = x - grow, y1 = y - grow, z1 = z - grow, x2 = x + w + grow, y2 = y + h + grow, z2 = z + d + grow;
		return new float[][] {
			face(x1, y1, z2, x2, y1, z2, x2, y1, z1, x1, y1, z1, 0, -1, 0, u + d, v, w, d, texW, texH),
			face(x1, y2, z2, x2, y2, z2, x2, y2, z1, x1, y2, z1, 0, 1, 0, u + d + w, v, w, d, texW, texH),
			face(x1, y1, z2, x1, y1, z1, x1, y2, z1, x1, y2, z2, -1, 0, 0, u, v + d, d, h, texW, texH),
			face(x1, y1, z1, x2, y1, z1, x2, y2, z1, x1, y2, z1, 0, 0, -1, u + d, v + d, w, h, texW, texH),
			face(x2, y1, z1, x2, y1, z2, x2, y2, z2, x2, y2, z1, 1, 0, 0, u + d + w, v + d, d, h, texW, texH),
			face(x2, y1, z2, x1, y1, z2, x1, y2, z2, x2, y2, z2, 0, 0, 1, u + 2 * d + w, v + d, w, h, texW, texH),
		};
	}

	/** Köşeler dokunun sol üstünden saat yönünde. */
	private static float[] face(float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz, float dx, float dy, float dz,
		float nx, float ny, float nz, float u, float v, float w, float h, float texW, float texH) {
		float u1 = u / texW, v1 = v / texH, u2 = (u + w) / texW, v2 = (v + h) / texH;
		return new float[] {
			ax / 16, ay / 16, az / 16, u1, v1, nx, ny, nz, bx / 16, by / 16, bz / 16, u2, v1, nx, ny, nz,
			cx / 16, cy / 16, cz / 16, u2, v2, nx, ny, nz, dx / 16, dy / 16, dz / 16, u1, v2, nx, ny, nz,
		};
	}
}
