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

	/** Metnin sığan son kısmı (uzun mesajda imleç görünür kalır); emoji dizileri bölünmez. */
	static String tail(String text, int max, Map<String, Integer> keys, ToIntFunction<String> font) {
		if (width(text, keys, font) <= max) return text;
		List<Run> units = units(text, keys);
		int from = units.size(), w = 0;
		while (from > 0) {
			Run u = units.get(from - 1);
			w += u.emoji >= 0 ? ADVANCE : font.applyAsInt(u.text);
			if (w > max) break;
			from--;
		}
		StringBuilder out = new StringBuilder();
		for (Run u : units.subList(from, units.size())) out.append(u.text);
		return out.toString();
	}

	/** Sondaki harfi ya da (kaç karakterden oluşursa oluşsun) emojiyi siler. */
	static String dropLast(String text, Map<String, Integer> keys) {
		List<Run> units = units(text, keys);
		return units.isEmpty() ? "" : text.substring(0, text.length() - units.get(units.size() - 1).text.length());
	}

	// --- Oyundaki kullanım (atlas ve yazı tipiyle) ---

	public static String ellipsize(String text, int max) { return ellipsize(text, max, active(), Theme.font()::width); }

	/** Oyun içi emoji seçicisindeki emojiler (Twemoji dosya adları; en çok kullanılanlar önce). */
	private static final String[] PICK_NAMES = (
		"1f602 1f923 1f60a 1f60d 1f970 1f618 1f60e 1f914 1f644 1f62d 1f621 1f631 1f633 1f97a 1f60f 1f605 1f601 1f600 "
		+ "1f604 1f606 1f609 1f60b 1f61c 1f92a 1f917 1f92b 1f92d 1f610 1f611 1f636 1f634 1f924 1f637 1f912 1f922 1f92e "
		+ "1f975 1f976 1f974 1f635 1f92f 1f920 1f973 1f978 1f913 1f9d0 1f615 1f61f 1f641 1f62e 1f632 1f628 1f630 1f625 "
		+ "1f622 1f629 1f62b 1f971 1f624 1f620 1f92c 1f608 1f480 1f4a9 1f921 1f47b 1f47d 1f916 "
		+ "2764 1f9e1 1f49b 1f49a 1f499 1f49c 1f5a4 1f90d 1f494 1f495 1f49e 1f496 1f4af 1f4a5 1f4a2 1f4a6 1f4a8 1f525 "
		+ "2728 2b50 1f31f 1f389 1f38a 1f381 1f3c6 1f947 1f3ae 1f3af 1f3b5 1f3b6 "
		+ "1f44d 1f44e 1f44c 270c 1f91e 1f91f 1f918 1f919 1f44b 1f44f 1f64c 1f450 1f64f 1f91d 1f4aa 1f448 1f449 1f446 "
		+ "1f447 261d 270b 1f44a 1f91b 1f91c 1f440 1f9e0 "
		+ "2694 1f5e1 1f3f9 1f6e1 26cf 1f528 1f48e 1f9ea 1f4b0 1f3e0 1f30d 2600 1f319 26a1 2744 1f308 1f30a 1f332 "
		+ "1f344 1f33e 1f34e 1f36a 1f382 1f355 1f354 2615 1f37a 1f43a 1f431 1f436 1f437 1f414 1f40d 1f577 1f41f "
		+ "1f680 2705 274c 2757 2753 1f4a4 1f6ab 1f1f9-1f1f7").split(" ");

	/** Seçicide gösterilecek emojiler (metin hali); atlas yoksa boş. */
	public static List<String> picks() {
		if (active().isEmpty()) return Collections.emptyList();
		List<String> out = new ArrayList<>(PICK_NAMES.length);
		for (String name : PICK_NAMES) {
			StringBuilder b = new StringBuilder();
			for (String part : name.split("-")) b.appendCodePoint(Integer.parseInt(part, 16));
			// Yazı tipinde de olan simgeler (❤, ☀…) emoji olarak eşleşsin diye FE0F eklenir.
			if (b.codePointCount(0, b.length()) == 1 && b.codePointAt(0) < 0x1F000) b.appendCodePoint(0xFE0F);
			out.add(b.toString());
		}
		return out;
	}

	/** Tek bir emojiyi verilen boyutta çizer (seçici ve buton); atlas yoksa false. */
	public static boolean drawEmoji(Gfx g, String emoji, int x, int y, int size) {
		Texture t = atlas;
		Map<String, Integer> keys = active();
		if (t == null || keys.isEmpty()) return false;
		for (Run r : parse(emoji, keys)) {
			if (r.emoji < 0) continue;
			g.blit(t, x, y, (r.emoji % cols) * cell, (r.emoji / cols) * cell, size, size, cell, cell, texW, texH);
			return true;
		}
		return false;
	}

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

	static String tail(String text, int max) { return tail(text, max, active(), Theme.font()::width); }

	static String dropLast(String text) { return dropLast(text, active()); }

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
