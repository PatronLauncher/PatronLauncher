package com.patron.pclient.cosmetics;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Sitenin Blockbench dosyalarından derlediği kozmetik modeli (PatronLauncherWeb src/lib/cosmetics/pack.ts, sürüm 1).
 * Pack uzayı oyuncu modelinin uzayıdır: y aşağı, ön -z, sağ kol -x, 1 birim = 1/16 blok. Dönüş sırası ZYX.
 */
final class CosmeticPack {
	enum State { IDLE, WALK, SPRINT, SNEAK, FLY }

	/** Bir gövde parçasına bağlı dörtgenler. Köşe başına 8 sayı: x, y, z (blok, parçanın merkezine göre), u, v, normal. */
	static final class Mesh {
		final Part part;
		final float[] vertices;

		Mesh(Part part, float[] vertices) {
			this.part = part;
			this.vertices = vertices;
		}
	}

	/** Oyuncu modelinin parçaları ve duruş merkezleri (köşeler mutlaktır, parçaya göre çizmek için çıkarılır). */
	enum Part {
		HEAD("head", 0, 0), BODY("body", 0, 0), RIGHT_ARM("rightArm", -5, 2), LEFT_ARM("leftArm", 5, 2),
		RIGHT_LEG("rightLeg", -1.9f, 12), LEFT_LEG("leftLeg", 1.9f, 12),
		/** Oyuncunun kendisi: gövde parçalarının hareketine katılmaz (aura yerde ve çevrede durur; petin kendisi). */
		ROOT("root", 0, 0);

		final String id;
		final float x, y;

		Part(String id, float x, float y) {
			this.id = id;
			this.x = x;
			this.y = y;
		}

		static Part of(String id) {
			for (Part p : values()) if (p.id.equals(id)) return p;
			throw new IllegalArgumentException("bilinmeyen gövde parçası: " + id);
		}
	}

	static final int STRIDE = 8;
	/** Sitenin kabul ettiği en büyük model: 128 kemik, 800 küp (6'şar yüz). */
	static final int MAX_BONES = 128, MAX_QUADS = 4800;
	private static final int ROT = 0, POS = 1, SCALE = 2;

	private static final class Bone {
		int parent;
		Part part;
		float[] pivot, rot;
		float[][] quads;
	}

	private static final class Track {
		int bone, channel;
		/** [saniye, x, y, z, yumuşak mı] */
		float[][] keys;
	}

	private static final class Anim {
		float length;
		Track[] tracks;
	}

	private final Bone[] bones;
	private final Map<State, Anim> anims = new HashMap<>();
	/** Her gövde parçasındaki dörtgen sayısı. */
	private final int[] quadsOf = new int[Part.values().length];

	/** Biçimi bozuk ya da sınırları aşan dosyada IllegalArgumentException atar. */
	CosmeticPack(JsonObject json) {
		try {
			if (json.get("v").getAsInt() != 1) throw new IllegalArgumentException("desteklenmeyen kozmetik sürümü");
			JsonArray list = json.getAsJsonArray("bones");
			if (list.size() == 0 || list.size() > MAX_BONES) throw new IllegalArgumentException("kemik sayısı: " + list.size());
			bones = new Bone[list.size()];
			int total = 0;
			for (int i = 0; i < bones.length; i++) {
				JsonObject o = list.get(i).getAsJsonObject();
				Bone b = bones[i] = new Bone();
				b.parent = o.get("parent").getAsInt();
				if (b.parent >= i) throw new IllegalArgumentException("üst kemik sırası bozuk");
				b.part = b.parent >= 0 ? bones[b.parent].part : Part.of(o.get("attach").getAsString());
				b.pivot = floats(o.get("pivot"), 3);
				b.rot = floats(o.get("rot"), 3);
				JsonArray quads = o.getAsJsonArray("quads");
				b.quads = new float[quads.size()][];
				for (int q = 0; q < b.quads.length; q++) b.quads[q] = floats(quads.get(q), 20);
				quadsOf[b.part.ordinal()] += b.quads.length;
				total += b.quads.length;
			}
			if (total > MAX_QUADS) throw new IllegalArgumentException("yüz sayısı: " + total);
			for (State s : State.values()) {
				JsonElement a = json.getAsJsonObject("anims").get(s.name().toLowerCase(Locale.ROOT));
				if (a != null) anims.put(s, anim(a.getAsJsonObject()));
			}
		} catch (IllegalArgumentException e) {
			throw e;
		} catch (RuntimeException e) {
			throw new IllegalArgumentException("kozmetik modeli okunamadı", e);
		}
	}

	private Anim anim(JsonObject o) {
		Anim a = new Anim();
		a.length = o.get("len").getAsFloat();
		JsonArray tracks = o.getAsJsonArray("tracks");
		a.tracks = new Track[tracks.size()];
		for (int i = 0; i < a.tracks.length; i++) {
			JsonObject t = tracks.get(i).getAsJsonObject();
			Track track = a.tracks[i] = new Track();
			track.bone = t.get("bone").getAsInt();
			if (track.bone < 0 || track.bone >= bones.length) throw new IllegalArgumentException("animasyon kemiği yok");
			String ch = t.get("ch").getAsString();
			track.channel = ch.equals("rot") ? ROT : ch.equals("pos") ? POS : SCALE;
			JsonArray keys = t.getAsJsonArray("keys");
			if (keys.size() == 0) throw new IllegalArgumentException("anahtar kare yok");
			track.keys = new float[keys.size()][];
			for (int k = 0; k < track.keys.length; k++) track.keys[k] = floats(keys.get(k), 5);
		}
		return a;
	}

	private static float[] floats(JsonElement e, int size) {
		JsonArray a = e.getAsJsonArray();
		if (a.size() != size) throw new IllegalArgumentException("beklenen " + size + " sayı, gelen " + a.size());
		float[] out = new float[size];
		for (int i = 0; i < size; i++) {
			out[i] = a.get(i).getAsFloat();
			if (Float.isNaN(out[i]) || Float.isInfinite(out[i])) throw new IllegalArgumentException("geçersiz sayı");
		}
		return out;
	}

	boolean animated() { return !anims.isEmpty(); }

	boolean has(State s) { return anims.containsKey(s); }

	/** Kemiklerin üst kemikleri tam olarak bunlar mı (emote iskeleti). */
	boolean parented(int[] parents) {
		if (bones.length != parents.length) return false;
		for (int i = 0; i < parents.length; i++) if (bones[i].parent != parents[i]) return false;
		return true;
	}

	float[] pivot(int bone) { return bones[bone].pivot; }

	/** Bekleme animasyonunun süresi; yoksa 0. */
	float length() { return anims.containsKey(State.IDLE) ? anims.get(State.IDLE).length : 0; }

	/** Bekleme animasyonunun oynattığı kemikler. */
	boolean[] animated(int count) {
		boolean[] out = new boolean[count];
		for (Track t : anims.get(State.IDLE).tracks) out[t.bone] = true;
		return out;
	}

	/** İki anahtar kare arasındaki değer. Aynı saniyedeki iki anahtar ani geçiştir. */
	static float sample(float[][] keys, float t, int axis) {
		int i = keys.length - 1;
		while (i >= 0 && keys[i][0] > t) i--;
		float[] a = keys[Math.max(0, i)], b = keys[Math.min(keys.length - 1, i + 1)];
		if (i < 0 || b[0] == a[0]) return a[axis];
		float f = (t - a[0]) / (b[0] - a[0]), p1 = a[axis], p2 = b[axis];
		if (a[4] == 0 && b[4] == 0) return p1 + (p2 - p1) * f;
		float p0 = keys[Math.max(0, i - 1)][axis], p3 = keys[Math.min(keys.length - 1, i + 2)][axis];
		return 0.5f * (2 * p1 + (p2 - p0) * f + (2 * p0 - 5 * p1 + 4 * p2 - p3) * f * f + (3 * p1 - p0 - 3 * p2 + p3) * f * f * f);
	}

	/** Kemik başına 9 sayı: dönüş (derece), konum, ölçek. */
	float[][] pose(State state, double seconds) {
		float[][] out = new float[bones.length][];
		for (int i = 0; i < bones.length; i++) {
			float[] r = bones[i].rot;
			out[i] = new float[] { r[0], r[1], r[2], 0, 0, 0, 1, 1, 1 };
		}
		Anim a = anims.containsKey(state) ? anims.get(state) : anims.get(State.IDLE);
		if (a == null) return out;
		float t = a.length > 0 ? (float) (seconds % a.length) : 0;
		for (Track track : a.tracks) {
			float[] p = out[track.bone];
			for (int axis = 0; axis < 3; axis++) {
				float v = sample(track.keys, t, axis + 1);
				int at = track.channel * 3 + axis;
				p[at] = track.channel == ROT ? p[at] + v : v;
			}
		}
		return out;
	}

	/** Modelin o andaki hali. blend 0–1: önceki durumdan (from) yeni duruma (to) geçiş. */
	List<Mesh> mesh(State from, State to, float blend, double seconds) {
		float[][] pose = pose(to, seconds);
		if (blend < 1 && from != to) {
			float[][] old = pose(from, seconds);
			for (int i = 0; i < pose.length; i++) for (int k = 0; k < 9; k++) pose[i][k] = old[i][k] + (pose[i][k] - old[i][k]) * blend;
		}
		float[][] matrices = new float[bones.length][];
		float[][] out = new float[quadsOf.length][];
		int[] at = new int[quadsOf.length];
		for (int i = 0; i < out.length; i++) if (quadsOf[i] > 0) out[i] = new float[quadsOf[i] * 4 * STRIDE];
		for (int i = 0; i < bones.length; i++) {
			Bone b = bones[i];
			float[] m = matrices[i] = matrix(b.parent < 0 ? null : matrices[b.parent], b.pivot, pose[i]);
			int part = b.part.ordinal();
			for (float[] q : b.quads) {
				quad(out[part], at[part], q, m, b.part);
				at[part] += 4 * STRIDE;
			}
		}
		List<Mesh> meshes = new ArrayList<>(2);
		for (Part p : Part.values()) if (out[p.ordinal()] != null) meshes.add(new Mesh(p, out[p.ordinal()]));
		return meshes;
	}

	/** Üst kemik × merkez ve konum × dönüş (önce x, sonra y, sonra z) × ölçek × -merkez; 3×4, satır sıralı. */
	static float[] matrix(float[] parent, float[] pivot, float[] p) {
		double a = Math.toRadians(p[0]), b = Math.toRadians(p[1]), c = Math.toRadians(p[2]);
		double sa = Math.sin(a), ca = Math.cos(a), sb = Math.sin(b), cb = Math.cos(b), sc = Math.sin(c), cc = Math.cos(c);
		double[] r = {
			cc * cb, cc * sb * sa - sc * ca, cc * sb * ca + sc * sa,
			sc * cb, sc * sb * sa + cc * ca, sc * sb * ca - cc * sa,
			-sb, cb * sa, cb * ca,
		};
		float[] m = new float[12];
		for (int row = 0; row < 3; row++) {
			double t = pivot[row] + p[3 + row];
			for (int col = 0; col < 3; col++) {
				double v = r[row * 3 + col] * p[6 + col];
				m[row * 4 + col] = (float) v;
				t -= v * pivot[col];
			}
			m[row * 4 + 3] = (float) t;
		}
		if (parent == null) return m;
		float[] out = new float[12];
		for (int row = 0; row < 3; row++) for (int col = 0; col < 4; col++) {
			float v = col == 3 ? parent[row * 4 + 3] : 0;
			for (int k = 0; k < 3; k++) v += parent[row * 4 + k] * m[k * 4 + col];
			out[row * 4 + col] = v;
		}
		return out;
	}

	private static void quad(float[] out, int at, float[] q, float[] m, Part part) {
		for (int i = 0; i < 4; i++) {
			float x = q[i * 5], y = q[i * 5 + 1], z = q[i * 5 + 2];
			int o = at + i * STRIDE;
			out[o] = (m[0] * x + m[1] * y + m[2] * z + m[3] - part.x) / 16;
			out[o + 1] = (m[4] * x + m[5] * y + m[6] * z + m[7] - part.y) / 16;
			out[o + 2] = (m[8] * x + m[9] * y + m[10] * z + m[11]) / 16;
			out[o + 3] = q[i * 5 + 3];
			out[o + 4] = q[i * 5 + 4];
		}
		int p1 = at + STRIDE, p2 = at + 2 * STRIDE;
		float ax = out[p1] - out[at], ay = out[p1 + 1] - out[at + 1], az = out[p1 + 2] - out[at + 2];
		float bx = out[p2] - out[p1], by = out[p2 + 1] - out[p1 + 1], bz = out[p2 + 2] - out[p1 + 2];
		float nx = ay * bz - az * by, ny = az * bx - ax * bz, nz = ax * by - ay * bx;
		float len = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
		if (len == 0) len = 1;
		for (int i = 0; i < 4; i++) {
			out[at + i * STRIDE + 5] = nx / len;
			out[at + i * STRIDE + 6] = ny / len;
			out[at + i * STRIDE + 7] = nz / len;
		}
	}

	/**
	 * Işıktan bağımsız çizilecek yüzler. Oyun eğik yüzü gölgeler; normaller yukarı çevrilince her yüz tam aydınlık olur.
	 * lift: altındakiyle çakışmasın diye çok az dışarıda (parlayan katman).
	 */
	static float[] bright(float[] vertices, boolean lift) {
		float[] out = Arrays.copyOf(vertices, vertices.length);
		for (int i = 0; i < out.length; i += STRIDE) {
			if (lift) for (int k = 0; k < 3; k++) out[i + k] += out[i + 5 + k] * 0.002f;
			out[i + 5] = out[i + 7] = 0;
			out[i + 6] = -1;
		}
		return out;
	}
}
