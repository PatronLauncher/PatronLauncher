package com.patron.pclient.gui;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.patron.pclient.bridge.Bridge;
import com.patron.pclient.platform.Gfx;
import com.patron.pclient.platform.Platform;
import com.patron.pclient.platform.Texture;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.ToIntFunction;
import javax.imageio.ImageIO;

/**
 * Sohbetteki emojiler renkli resim olarak çizilir (oyunun yazı tipinde renkli emoji yok). Görseller Twemoji'dir
 * (CC-BY 4.0) ve launcher'da tek bir atlas olarak durur; oyun onu bir kez köprüden alır, ağa çıkmaz. Atlas
 * gelmeden (ya da launcher kapalıyken) metin eskisi gibi düz çizilir.
 */
public final class ChatEmoji {
	/** Bir emojinin satırda kapladığı yer: 9 px görsel + 1 px aralık. */
	static final int ADVANCE = 10;
	private static final int SIZE = 9, MAX_PARTS = 10;
	private static final long RETRY_MS = 30_000;

	static final class Run {
		final String text;
		final int emoji;

		Run(String text, int emoji) {
			this.text = text;
			this.emoji = emoji;
		}
	}

	private static volatile Map<String, Integer> loadedKeys = Collections.emptyMap();
	private static volatile Texture atlas;
	private static volatile int cols = 1, cell = 32, texW = 1, texH = 1;
	private static volatile boolean loading;
	private static volatile long failedAt;

	private ChatEmoji() {}

	/** Twemoji dosya adları (sırası atlastaki yeri) → eşleşme anahtarları; FE0F adlarda yok sayılır. */
	static Map<String, Integer> keys(List<String> names) {
		Map<String, Integer> out = new HashMap<>();
		for (int i = 0; i < names.size(); i++) {
			StringBuilder k = new StringBuilder();
			for (String part : names.get(i).split("-")) {
				if (part.isEmpty() || "fe0f".equals(part)) continue;
				if (k.length() > 0) k.append('-');
				k.append(part);
			}
			out.putIfAbsent(k.toString(), i);
		}
		return out;
	}

	private static boolean skin(int cp) { return cp >= 0x1F3FB && cp <= 0x1F3FF; }

	/** Yazı tipinde zaten olan işaretler (©, ®, ‼, rakamlar, #, *) yalnızca emoji seçicisiyle emoji olur. */
	private static boolean textByDefault(int cp) { return cp < 0x2100; }

	/** Metni düz metin ve emoji birimlerine böler; her emoji kendi ham dizisiyle birlikte. */
	private static List<Run> units(String text, Map<String, Integer> keys) {
		int[] cps = text.codePoints().toArray();
		List<Run> out = new ArrayList<>();
		int i = 0;
		while (i < cps.length) {
			int best = -1, bestEnd = -1;
			if (!keys.isEmpty()) {
				StringBuilder key = new StringBuilder();
				int parts = 0;
				for (int j = i; j < cps.length && parts < MAX_PARTS; j++) {
					int cp = cps[j];
					if (cp == 0xFE0F || (parts > 0 && skin(cp))) continue;
					if (parts > 0) key.append('-');
					key.append(Integer.toHexString(cp));
					parts++;
					Integer idx = keys.get(key.toString());
					if (idx == null) continue;
					if (parts == 1 && textByDefault(cp) && !(j + 1 < cps.length && cps[j + 1] == 0xFE0F)) continue;
					best = idx;
					bestEnd = j + 1;
				}
			}
			if (best < 0) {
				out.add(new Run(new String(cps, i, 1), -1));
				i++;
				continue;
			}
			int end = bestEnd;
			while (end < cps.length && (cps[end] == 0xFE0F || skin(cps[end]))) end++;
			out.add(new Run(new String(cps, i, end - i), best));
			i = end;
		}
		return out;
	}

	/** Düz metin parçaları birleştirilmiş çizim sırası. */
	static List<Run> parse(String text, Map<String, Integer> keys) {
		List<Run> out = new ArrayList<>();
		StringBuilder plain = new StringBuilder();
		for (Run u : units(text, keys)) {
			if (u.emoji < 0) {
				plain.append(u.text);
				continue;
			}
			if (plain.length() > 0) out.add(new Run(plain.toString(), -1));
			plain.setLength(0);
			out.add(u);
		}
		if (plain.length() > 0) out.add(new Run(plain.toString(), -1));
		return out;
	}

	static int width(String text, Map<String, Integer> keys, ToIntFunction<String> font) {
		int w = 0;
		for (Run r : parse(text, keys)) w += r.emoji >= 0 ? ADVANCE : font.applyAsInt(r.text);
		return w;
	}

	/** Kelime kelime satırlara böler; tek başına sığmayan kelime harf (ya da emoji) birimleriyle bölünür. */
	static List<String> wrap(String text, int max, Map<String, Integer> keys, ToIntFunction<String> font) {
		List<String> lines = new ArrayList<>();
		for (String paragraph : text.split("\n", -1)) {
			String cur = "";
			for (String word : paragraph.split(" ", -1)) {
				String candidate = cur.isEmpty() ? word : cur + " " + word;
				if (width(candidate, keys, font) <= max) {
					cur = candidate;
					continue;
				}
				if (!cur.isEmpty()) lines.add(cur);
				cur = "";
				if (width(word, keys, font) <= max) {
					cur = word;
					continue;
				}
				for (Run u : units(word, keys)) {
					if (!cur.isEmpty() && width(cur + u.text, keys, font) > max) {
						lines.add(cur);
						cur = "";
					}
					cur += u.text;
				}
			}
			lines.add(cur);
		}
		return lines;
	}

	/** Sığmayan metni "…" ile kısaltır; emoji dizileri bölünmez. */
	static String ellipsize(String text, int max, Map<String, Integer> keys, ToIntFunction<String> font) {
		if (width(text, keys, font) <= max) return text;
		String cur = "";
		for (Run u : units(text, keys)) {
			if (width(cur + u.text + ELLIPSIS, keys, font) > max) break;
			cur += u.text;
		}
		return cur + ELLIPSIS;
	}

	private static final String ELLIPSIS = "…";

	// --- Oyundaki kullanım (atlas ve yazı tipiyle) ---

	public static String ellipsize(String text, int max) { return ellipsize(text, max, active(), Theme.font()::width); }

	/** Küçültülmüş satır (alıntı, yanıt çubuğu, sohbet listesi önizlemesi). */
	public static void drawScaled(Gfx g, String line, float x, float y, float scale, int color) {
		g.push();
		g.translate(x, y);
		g.scale(scale, scale);
		draw(g, line, 0, 0, color);
		g.pop();
	}

	private static Map<String, Integer> active() {
		load();
		return atlas == null ? Collections.<String, Integer>emptyMap() : loadedKeys;
	}

	public static int width(String text) { return width(text, active(), Theme.font()::width); }

	public static List<String> wrap(String text, int max) { return wrap(text, max, active(), Theme.font()::width); }

	/** Satırı çizer: metin yazı tipiyle, emojiler atlastan. */
	public static void draw(Gfx g, String line, int x, int y, int color) {
		Texture t = atlas;
		Map<String, Integer> keys = active();
		if (keys.isEmpty() || t == null) {
			g.text(line, x, y, color, false);
			return;
		}
		for (Run r : parse(line, keys)) {
			if (r.emoji < 0) {
				g.text(r.text, x, y, color, false);
				x += Theme.font().width(r.text);
			} else {
				int u = (r.emoji % cols) * cell, v = (r.emoji / cols) * cell;
				g.blit(t, x, y - 1, u, v, SIZE, SIZE, cell, cell, texW, texH);
				x += ADVANCE;
			}
		}
	}

	/** Hazırlanmış atlası doku olarak yükler (ana iş parçacığında). Geliştirme görüntüleri de bunu kullanır. */
	public static boolean install(Object prepared, int width, int height, Map<String, Integer> keys, int columns, int cellSize) {
		Texture t = Platform.textures().dynamic("emoji-atlas", prepared);
		if (t == null) return false;
		texW = width;
		texH = height;
		loadedKeys = keys;
		cols = columns;
		cell = cellSize;
		atlas = t;
		return true;
	}

	/** Twemoji dosya adlarından eşleşme anahtarları (geliştirme görüntüleri için). */
	public static Map<String, Integer> keysOf(List<String> names) { return keys(names); }

	/** Atlası launcher'dan bir kez ister; olmazsa bir süre sonra yeniden dener. */
	private static void load() {
		if (atlas != null || loading || System.currentTimeMillis() - failedAt < RETRY_MS) return;
		loading = true;
		Bridge.get("/v1/emoji").thenApply(json -> {
			JsonObject o = json.getAsJsonObject();
			try {
				BufferedImage img = ImageIO.read(new ByteArrayInputStream(java.util.Base64.getDecoder().decode(o.get("png").getAsString())));
				if (img == null) throw new IllegalStateException("emoji atlası okunamadı");
				JsonArray arr = o.getAsJsonArray("names");
				List<String> names = new ArrayList<>(arr.size());
				for (int i = 0; i < arr.size(); i++) names.add(arr.get(i).getAsString());
				return new Object[] { Platform.textures().prepare(img), img.getWidth(), img.getHeight(), keys(names), o.get("cols").getAsInt(), o.get("cell").getAsInt() };
			} catch (java.io.IOException e) {
				throw new IllegalStateException(e);
			}
		}).whenComplete((r, error) -> {
			if (error != null || r == null) {
				Platform.log().info("Emoji atlası alınamadı: {}", String.valueOf(error));
				failedAt = System.currentTimeMillis();
				loading = false;
				return;
			}
			Platform.game().execute(() -> {
				@SuppressWarnings("unchecked") Map<String, Integer> k = (Map<String, Integer>) r[3];
				if (!install(r[0], (Integer) r[1], (Integer) r[2], k, (Integer) r[4], (Integer) r[5])) failedAt = System.currentTimeMillis();
				loading = false;
			});
		});
	}
}
