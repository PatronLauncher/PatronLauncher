package com.patron.pclient.builds;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.patron.pclient.platform.Platform;
import com.patron.pclient.platform.WorldPort;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Locale;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import javax.imageio.ImageIO;

/**
 * Blokların oyundaki görünüşü, önizleme için: blok durumu dosyası → model → yüz başına doku. Oyunun kaynaklarından (etkin
 * kaynak paketleriyle) okunur; okunamayan blok null döner ve önizleme ortalama rengine düşer. Dokuların ilk karesi alınır,
 * uzaktan bakışta titremesin diye küçültülmüş halleri de hazırlanır. Arka planda çağrılabilir.
 */
public final class BlockTextures {
	/** Yönler: alt, üst, kuzey (z−), güney (z+), batı (x−), doğu (x+). */
	static final int DOWN = 0, UP = 1, NORTH = 2, SOUTH = 3, WEST = 4, EAST = 5;
	private static final int[][] DIRS = { { 0, -1, 0 }, { 0, 1, 0 }, { 0, 0, -1 }, { 0, 0, 1 }, { -1, 0, 0 }, { 1, 0, 0 } };
	private static final String[] NAMES = { "down", "up", "north", "south", "west", "east" };
	/** Ova biyomunun renkleri: çimen, yaprak, su. */
	private static final int GRASS = 0x91BD59, FOLIAGE = 0x77AB2F, WATER = 0x3F76E4;

	/** Yüzün dokusu: küçültmeler (0 asıl boyut), boya rengi (yoksa -1). */
	static final class Face {
		final int size;
		final int[][] mips;
		final int tint;

		Face(int size, int[][] mips, int tint) {
			this.size = size;
			this.mips = mips;
			this.tint = tint;
		}
	}

	/** Bloğun görünüşü: modeldeki altı yön ve modelin dönüşü (dünyadan modele 3×3 dönüşüm). */
	static final class Look {
		final Face[] faces = new Face[6];
		final int[] rotate;
		/** Model yönü başına seçilen yüzün alanı: parçalı bloklarda (cam panel, çit) hangi parçanın göründüğünü belirler. */
		final double[] areas = new double[6];
		/** Parçalı blok (durum dosyasında "multipart"): her parça kendi dönüşüyle; değilse null. */
		Look[] parts;

		Look(int[] rotate) { this.rotate = rotate; }

		/** Dünya yönünün bu parçanın modelindeki karşılığı. */
		int modelDir(int dir) {
			int[] d = DIRS[dir], r = rotate;
			int nx = r[0] * d[0] + r[1] * d[1] + r[2] * d[2], ny = r[3] * d[0] + r[4] * d[1] + r[5] * d[2], nz = r[6] * d[0] + r[7] * d[1] + r[8] * d[2];
			return ny < 0 ? DOWN : ny > 0 ? UP : nz < 0 ? NORTH : nz > 0 ? SOUTH : nx < 0 ? WEST : EAST;
		}

		/**
		 * Yüzün rengi (ARGB): dir dünya yönü, lx ly lz hücre içindeki yer (0–1), footprint bir pikselin blok cinsinden
		 * genişliği (uzaktan küçültülmüş doku kullanılır).
		 */
		int sample(int dir, double lx, double ly, double lz, double footprint) {
			if (parts != null) {
				// O yönde en geniş yüzü olan parça: cam panelin yan yüzü direğin ince kenarı değil, camın kendisidir.
				Look best = null;
				double area = -1;
				for (Look p : parts) {
					int md = p.modelDir(dir);
					if (p.faces[md] != null && p.areas[md] > area) {
						area = p.areas[md];
						best = p;
					}
				}
				return best == null ? 0 : best.sample(dir, lx, ly, lz, footprint);
			}
			int[] d = DIRS[dir];
			int[] r = rotate;
			double px = lx - 0.5, py = ly - 0.5, pz = lz - 0.5;
			double mx = r[0] * px + r[1] * py + r[2] * pz + 0.5, my = r[3] * px + r[4] * py + r[5] * pz + 0.5, mz = r[6] * px + r[7] * py + r[8] * pz + 0.5;
			int nx = r[0] * d[0] + r[1] * d[1] + r[2] * d[2], ny = r[3] * d[0] + r[4] * d[1] + r[5] * d[2], nz = r[6] * d[0] + r[7] * d[1] + r[8] * d[2];
			int md = ny < 0 ? DOWN : ny > 0 ? UP : nz < 0 ? NORTH : nz > 0 ? SOUTH : nx < 0 ? WEST : EAST;
			Face f = faces[md];
			if (f == null) return 0;
			double u, v;
			switch (md) {
				case UP: u = mx; v = mz; break;
				case DOWN: u = mx; v = 1 - mz; break;
				case NORTH: u = 1 - mx; v = 1 - my; break;
				case SOUTH: u = mx; v = 1 - my; break;
				case WEST: u = mz; v = 1 - my; break;
				default: u = 1 - mz; v = 1 - my;
			}
			int level = 0;
			double texels = footprint * f.size;
			while (texels >= 2 && level < f.mips.length - 1) {
				texels /= 2;
				level++;
			}
			int size = Math.max(1, f.size >> level);
			int tx = Math.max(0, Math.min(size - 1, (int) (u * size))), ty = Math.max(0, Math.min(size - 1, (int) (v * size)));
			int c = f.mips[level][ty * size + tx];
			if (f.tint < 0) return c;
			return c & 0xFF000000 | ((c >> 16 & 255) * (f.tint >> 16 & 255) / 255) << 16 | ((c >> 8 & 255) * (f.tint >> 8 & 255) / 255) << 8 | (c & 255) * (f.tint & 255) / 255;
		}
	}

	private static final Object NONE = new Object();
	private static final Map<String, Object> FACES = new HashMap<>(), LOOKS = new HashMap<>();
	private static Object resources;

	private BlockTextures() {}

	/** Bloğun görünüşü; bu sürümde ya da kaynaklarda bulunamazsa null. */
	static synchronized Look of(BlockDef def) {
		if (Platform.game() == null) return null;
		Object game = Platform.game().resources(), models = Platform.world() == null ? null : Platform.world().models();
		if (game == null) return null;
		// Dünya katmanının blok modelleri kaynak paketi değişince başka bir nesne olur; yoksa kaynak yöneticisi.
		Object now = models != null ? models : game;
		if (now != resources) {
			resources = now;
			FACES.clear();
			LOOKS.clear();
		}
		WorldPort port = Platform.world();
		BlockDef to = port == null ? def : BlockFallback.adapt(def, port::has);
		if (to == null) return null;
		String[] key = port == null ? null : port.model(to);
		String file = key != null ? key[0] : to.name, variant = key != null ? key[1] : variant(to.props);
		String id = file + "#" + variant;
		Object known = LOOKS.get(id);
		if (known == null) {
			Look look = null;
			try {
				look = resolve(file, variant, to.name);
			} catch (RuntimeException e) {
				Platform.log().debug("Blok görünüşü okunamadı: {}", id, e);
			}
			LOOKS.put(id, known = look == null ? NONE : look);
		}
		return known == NONE ? null : (Look) known;
	}

	/** Özellikler oyunun yazdığı gibi: "a=b,c=d", adlara göre sıralı. */
	static String variant(Map<String, String> props) {
		StringBuilder s = new StringBuilder();
		for (Map.Entry<String, String> e : new TreeMap<>(props).entrySet()) s.append(s.length() == 0 ? "" : ",").append(e.getKey()).append('=').append(e.getValue());
		return s.toString();
	}

	private static Map<String, String> parse(String variant) {
		Map<String, String> out = new HashMap<>();
		for (String p : variant.split(",")) {
			int at = p.indexOf('=');
			if (at > 0) out.put(p.substring(0, at), p.substring(at + 1));
		}
		return out;
	}

	private static Look resolve(String file, String variant, String name) {
		JsonObject states = json(path(file, "blockstates/", ".json"));
		if (states == null) return null;
		Map<String, String> props = parse(variant);
		JsonObject pick = null;
		if (states.has("variants")) {
			for (Map.Entry<String, JsonElement> e : states.getAsJsonObject("variants").entrySet()) {
				if (!matches(e.getKey(), props)) continue;
				pick = first(e.getValue());
				break;
			}
		} else if (states.has("multipart")) {
			// Uyan bütün parçalar birlikte: cam panelin direği ve kanatları, çitin direği ve kolları.
			List<Look> parts = new ArrayList<>();
			for (JsonElement part : states.getAsJsonArray("multipart")) {
				JsonObject o = part.getAsJsonObject();
				if (o.has("when") && !when(o.get("when").getAsJsonObject(), props)) continue;
				JsonObject apply = first(o.get("apply"));
				if (apply == null || !apply.has("model")) continue;
				Look look = model(apply.get("model").getAsString(), apply.has("x") ? apply.get("x").getAsInt() : 0, apply.has("y") ? apply.get("y").getAsInt() : 0, name);
				if (look != null) parts.add(look);
			}
			if (parts.isEmpty()) return null;
			if (parts.size() == 1) return parts.get(0);
			Look all = new Look(rotation(0, 0));
			all.parts = parts.toArray(new Look[0]);
			return all;
		}
		if (pick == null || !pick.has("model")) return null;
		int rx = pick.has("x") ? pick.get("x").getAsInt() : 0, ry = pick.has("y") ? pick.get("y").getAsInt() : 0;
		return model(pick.get("model").getAsString(), rx, ry, name);
	}

	private static JsonObject first(JsonElement e) {
		if (e == null) return null;
		if (e.isJsonArray()) {
			JsonArray a = e.getAsJsonArray();
			return a.size() == 0 ? null : a.get(0).getAsJsonObject();
		}
		return e.getAsJsonObject();
	}

	/** Durum dosyasının anahtarı ("facing=east,half=top"; boş ya da "normal" hepsine uyar) bu özelliklere uyuyor mu. */
	private static boolean matches(String key, Map<String, String> props) {
		if (key.isEmpty() || key.equals("normal")) return true;
		for (String p : key.split(",")) {
			int at = p.indexOf('=');
			if (at <= 0) return false;
			String have = props.get(p.substring(0, at));
			if (have == null || !have.equals(p.substring(at + 1))) return false;
		}
		return true;
	}

	private static boolean when(JsonObject when, Map<String, String> props) {
		if (when.has("OR")) {
			for (JsonElement e : when.getAsJsonArray("OR")) if (when(e.getAsJsonObject(), props)) return true;
			return false;
		}
		if (when.has("AND")) {
			for (JsonElement e : when.getAsJsonArray("AND")) if (!when(e.getAsJsonObject(), props)) return false;
			return true;
		}
		for (Map.Entry<String, JsonElement> e : when.entrySet()) {
			String have = props.get(e.getKey());
			if (have == null) return false;
			boolean any = false;
			for (String v : e.getValue().getAsString().split("\\|")) any |= v.equals(have);
			if (!any) return false;
		}
		return true;
	}

	/** Model zinciri: dokular çocuktan ataya birleşir, öğeler en yakın tanımlayandan alınır. */
	private static Look model(String name, int rx, int ry, String block) {
		Map<String, String> textures = new HashMap<>();
		JsonArray elements = null;
		String at = name;
		for (int depth = 0; depth < 12 && at != null; depth++) {
			if (at.startsWith("builtin/") || at.startsWith("minecraft:builtin/")) break;
			JsonObject m = json(path(at.indexOf('/') < 0 && at.indexOf(':') < 0 ? "block/" + at : at, "models/", ".json"));
			if (m == null) break;
			if (m.has("textures")) for (Map.Entry<String, JsonElement> e : m.getAsJsonObject("textures").entrySet()) if (e.getValue().isJsonPrimitive()) textures.putIfAbsent(e.getKey(), e.getValue().getAsString());
			if (elements == null && m.has("elements")) elements = m.getAsJsonArray("elements");
			at = m.has("parent") ? m.get("parent").getAsString() : null;
		}
		Look look = new Look(rotation(rx, ry));
		boolean any = false;
		for (int d = 0; d < 6; d++) {
			String ref = null;
			boolean tinted = false;
			double best = -1;
			if (elements != null) for (JsonElement el : elements) {
				JsonObject e = el.getAsJsonObject();
				if (!e.has("faces") || !e.getAsJsonObject("faces").has(NAMES[d])) continue;
				double area = area(e, d);
				if (area <= best) continue;
				JsonObject face = e.getAsJsonObject("faces").getAsJsonObject(NAMES[d]);
				best = area;
				ref = face.has("texture") ? face.get("texture").getAsString() : null;
				tinted = face.has("tintindex");
			}
			if (ref == null) ref = elements == null ? "#particle" : null;
			String tex = texture(ref, textures);
			if (tex == null) continue;
			look.faces[d] = face(tex, tinted || elements == null && block.equals("water") ? tint(block) : -1);
			look.areas[d] = elements == null ? 256 : best;
			any |= look.faces[d] != null;
		}
		return any ? look : null;
	}

	/** Öğenin d yönündeki yüzünün alanı (16 birimde). */
	private static double area(JsonObject e, int d) {
		JsonArray from = e.getAsJsonArray("from"), to = e.getAsJsonArray("to");
		double sx = Math.abs(to.get(0).getAsDouble() - from.get(0).getAsDouble()), sy = Math.abs(to.get(1).getAsDouble() - from.get(1).getAsDouble()), sz = Math.abs(to.get(2).getAsDouble() - from.get(2).getAsDouble());
		return d < 2 ? sx * sz : d < 4 ? sx * sy : sy * sz;
	}

	private static String texture(String ref, Map<String, String> textures) {
		for (int i = 0; i < 8 && ref != null && ref.startsWith("#"); i++) ref = textures.get(ref.substring(1));
		return ref == null || ref.startsWith("#") ? null : ref;
	}

	private static int tint(String block) {
		if (block.equals("water") || block.equals("bubble_column")) return WATER;
		if (block.equals("spruce_leaves")) return 0x619961;
		if (block.equals("birch_leaves")) return 0x80A755;
		if (block.equals("redstone_wire")) return 0x9E1A12;
		if (block.equals("lily_pad")) return 0x208030;
		if (block.contains("leaves") || block.equals("vine")) return FOLIAGE;
		if (block.contains("stem")) return 0x8FA036;
		return GRASS;
	}

	/** Dünyadan modele: Rx(x) · Ry(y) (oyun modeli önce x, sonra y ekseninde eksi yönde döndürür). */
	static int[] rotation(int rx, int ry) {
		int[] x = quarter(rx, 0), y = quarter(ry, 1);
		int[] out = new int[9];
		for (int i = 0; i < 3; i++) for (int j = 0; j < 3; j++) for (int k = 0; k < 3; k++) out[i * 3 + j] += x[i * 3 + k] * y[k * 3 + j];
		return out;
	}

	/** Eksen çevresinde derece kadar (90'ın katı) sağ el dönüşü. */
	private static int[] quarter(int degrees, int axis) {
		int q = Math.floorMod(Math.round(degrees / 90f), 4), c = q == 0 ? 1 : q == 2 ? -1 : 0, s = q == 1 ? 1 : q == 3 ? -1 : 0;
		return axis == 0 ? new int[] { 1, 0, 0, 0, c, -s, 0, s, c } : new int[] { c, 0, s, 0, 1, 0, -s, 0, c };
	}

	private static Face face(String texture, int tint) {
		String key = texture + "@" + tint;
		Object known = FACES.get(key);
		if (known != null) return known == NONE ? null : (Face) known;
		Face f = null;
		try {
			byte[] png = Platform.game().resource(path(texture, "textures/", ".png"));
			BufferedImage image = png == null ? null : ImageIO.read(new ByteArrayInputStream(png));
			if (image != null && image.getWidth() > 0) f = decode(image, tint);
		} catch (java.io.IOException | RuntimeException e) {
			Platform.log().debug("Doku okunamadı: {}", texture, e);
		}
		FACES.put(key, f == null ? NONE : f);
		return f;
	}

	/** İlk kare (canlı dokular alt alta kareler) ve yarıya yarıya küçültülmüş halleri. */
	static Face decode(BufferedImage image, int tint) {
		int size = Math.min(image.getWidth(), image.getHeight());
		size = Integer.highestOneBit(Math.max(1, Math.min(size, 256)));
		int[] base = new int[size * size];
		int w = Math.min(image.getWidth(), image.getHeight());
		for (int y = 0; y < size; y++) for (int x = 0; x < size; x++) base[y * size + x] = image.getRGB(x * w / size, y * w / size);
		// Kesik saydam doku (cam, yaprak, çiçek: her nokta ya tam dolu ya tam boş): küçülünce de öyle kalır, yoksa uzaktan cam
		// bulanık, yarı saydam bir leke gibi görünür. Dolu noktaların yarısı kalırsa nokta dolu sayılır.
		boolean cut = true;
		for (int c : base) {
			int a = c >>> 24;
			if (a > 8 && a < 247) {
				cut = false;
				break;
			}
		}
		int levels = Integer.numberOfTrailingZeros(size) + 1;
		// Yarı saydam doku (renkli cam, buz): fazla küçülünce çerçevesi kaybolur, düz bir renk lekesi kalır; yarıya kadar küçülür.
		boolean clear = false;
		if (!cut) for (int c : base) if (c >>> 24 < 247) clear = true;
		if (clear) levels = Math.min(levels, 2);
		int[][] mips = new int[levels][];
		mips[0] = base;
		for (int l = 1; l < levels; l++) {
			int s = size >> l, p = s * 2;
			int[] prev = mips[l - 1], out = new int[s * s];
			for (int y = 0; y < s; y++)
				for (int x = 0; x < s; x++) {
					long a = 0, r = 0, g = 0, b = 0;
					int full = 0;
					for (int i = 0; i < 4; i++) {
						int c = prev[(y * 2 + (i >> 1)) * p + x * 2 + (i & 1)], ca = c >>> 24;
						a += ca;
						r += (c >> 16 & 255) * ca;
						g += (c >> 8 & 255) * ca;
						b += (c & 255) * ca;
						if (ca >= 128) full++;
					}
					int alpha = cut ? full >= 2 ? 255 : 0 : (int) (a / 4);
					out[y * s + x] = a == 0 || alpha == 0 ? 0 : alpha << 24 | (int) (r / a) << 16 | (int) (g / a) << 8 | (int) (b / a);
				}
			mips[l] = out;
		}
		return new Face(size, mips, tint);
	}

	/** "minecraft:block/stone" → "minecraft:textures/block/stone.png". */
	private static String path(String id, String folder, String ext) {
		int at = id.indexOf(':');
		String ns = at < 0 ? "minecraft" : id.substring(0, at), rest = at < 0 ? id : id.substring(at + 1);
		return ns.toLowerCase(Locale.ROOT) + ":" + folder + rest + ext;
	}

	private static JsonObject json(String path) {
		byte[] b = Platform.game().resource(path);
		if (b == null) return null;
		try {
			JsonElement e = new JsonParser().parse(new String(b, StandardCharsets.UTF_8));
			return e.isJsonObject() ? e.getAsJsonObject() : null;
		} catch (RuntimeException ex) {
			return null;
		}
	}
}
