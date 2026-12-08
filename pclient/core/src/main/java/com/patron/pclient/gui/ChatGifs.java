package com.patron.pclient.gui;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.patron.pclient.bridge.Bridge;
import com.patron.pclient.platform.Async;
import com.patron.pclient.platform.Gfx;
import com.patron.pclient.platform.Platform;
import com.patron.pclient.platform.Texture;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.metadata.IIOMetadata;
import javax.imageio.stream.ImageInputStream;
import org.w3c.dom.Node;

/**
 * Sohbetteki hareketli GIF'ler. GIF sitenin vekilinden indirilir (oyuncunun adresi GIF sağlayıcısına gitmez), kareler
 * küçültülüp tek bir dikey şerit dokuya dizilir ve çizilirken zamana göre kare seçilir. Önce launcher indirip karelere
 * ayırır (oyunun Java sürümünden bağımsız, boyut sınırı yok); launcher'a ulaşılamazsa oyun kendisi indirip çözer. Yalnızca ekranda görünen
 * mesajlar yüklenir; bellek için kare ve boyut sınırı vardır, en eski kullanılan GIF'ler bırakılır.
 */
public final class ChatGifs {
	/** Kare sınırı (uzun GIF'lerin yalnızca başı oynar) ve karelerin en büyük boyutu. */
	static final int MAX_FRAMES = 48, MAX_W = 160, MAX_H = 120;
	private static final int KEEP = 24;
	/** Çözmeden önce reddedilen boyut: kenar ve toplam piksel sınırı (bellek tüketen GIF'lere karşı). */
	static final int MAX_SIDE = 1024, MAX_PIXELS = 1024 * 1024;

	public static final class Anim {
		private final Texture texture;
		private final int w, h, frames;
		/** Her karenin bittiği an (ms, birikimli). */
		private final int[] ends;

		Anim(Texture texture, int w, int h, int[] ends) {
			this.texture = texture;
			this.w = w;
			this.h = h;
			this.frames = ends.length;
			this.ends = ends;
		}

		public int width() { return w; }

		public int height() { return h; }

		/** Verilen andaki kare. */
		int frameAt(long ms) { return ChatGifs.frameAt(ends, ms); }

		/** Geçerli kareyi verilen alana çizer. */
		public void draw(Gfx g, int x, int y, int dw, int dh) {
			int f = frameAt(System.currentTimeMillis());
			g.blit(texture, x, y, 0, f * h, dw, dh, w, h, w, h * frames);
		}
	}

	private static final Map<String, Anim> LOADED = Collections.synchronizedMap(new LinkedHashMap<>(16, 0.75f, true));
	private static final Set<String> PENDING = ConcurrentHashMap.newKeySet();
	private static final Set<String> FAILED = ConcurrentHashMap.newKeySet();

	private ChatGifs() {}

	/** Birikimli bitiş anlarına göre o andaki kare (döngülü). */
	static int frameAt(int[] ends, long ms) {
		int n = ends.length, total = ends[n - 1];
		if (n == 1 || total <= 0) return 0;
		long t = Math.floorMod(ms, (long) total);
		for (int i = 0; i < n; i++) if (t < ends[i]) return i;
		return n - 1;
	}

	/** Yüklenmişse GIF'i döner; yüklemeyi başlatmaz (ekran dışındaki mesajların boyutu için). */
	public static Anim peek(String url) { return url == null ? null : LOADED.get(url); }

	/** Yüklenmişse GIF'i döner; değilse arka planda yüklemeyi başlatır ve null döner. */
	public static Anim get(String url) {
		if (url == null) return null;
		Anim a = LOADED.get(url);
		if (a != null || FAILED.contains(url) || !PENDING.add(url)) return a;
		Async.io(() -> {
			Strip s;
			try {
				s = fromLauncher(Bridge.post("/v1/gif", body(url), 30_000).get().getAsJsonObject());
			} catch (Exception viaLauncher) {
				Platform.log().info("GIF launcher üzerinden alınamadı, oyun kendisi indiriyor: {}", String.valueOf(viaLauncher.getMessage()));
				try {
					s = decode(PcTextures.download(url));
				} catch (OutOfMemoryError e) {
					throw new IOException("GIF belleğe sığmadı");
				}
			}
			return new Object[] { Platform.textures().prepare(s.image), s.w, s.h, s.ends };
		}).whenComplete((r, error) -> {
			if (error != null || r == null) {
				Platform.log().warn("GIF yüklenemedi: {}", String.valueOf(error));
				FAILED.add(url);
				PENDING.remove(url);
				return;
			}
			Platform.game().execute(() -> {
				Texture t = Platform.textures().dynamic("gif:" + Integer.toHexString(url.hashCode()), r[0]);
				if (t == null) FAILED.add(url);
				else {
					LOADED.put(url, new Anim(t, (Integer) r[1], (Integer) r[2], (int[]) r[3]));
					trim();
				}
				PENDING.remove(url);
			});
		});
		return null;
	}

	private static void trim() {
		synchronized (LOADED) {
			Iterator<Map.Entry<String, Anim>> it = LOADED.entrySet().iterator();
			while (LOADED.size() > KEEP && it.hasNext()) {
				Platform.textures().release(it.next().getValue().texture);
				it.remove();
			}
		}
	}

	/** Ekran kapanınca tüm GIF dokuları bırakılır. */
	public static void clear() {
		synchronized (LOADED) {
			for (Anim a : LOADED.values()) Platform.textures().release(a.texture);
			LOADED.clear();
		}
		FAILED.clear();
	}

	static final class Strip {
		final BufferedImage image;
		final int w, h;
		final int[] ends;

		Strip(BufferedImage image, int w, int h, int[] ends) {
			this.image = image;
			this.w = w;
			this.h = h;
			this.ends = ends;
		}
	}

	private static JsonObject body(String url) {
		JsonObject o = new JsonObject();
		o.addProperty("url", url);
		return o;
	}

	/** Launcher'ın hazırladığı şerit: { png (base64, dikey şerit), w, h, ends (ms, birikimli) }. */
	static Strip fromLauncher(JsonObject o) throws IOException {
		byte[] png = java.util.Base64.getDecoder().decode(o.get("png").getAsString());
		BufferedImage image = ImageIO.read(new ByteArrayInputStream(png));
		int w = o.get("w").getAsInt(), h = o.get("h").getAsInt();
		JsonArray arr = o.getAsJsonArray("ends");
		int[] ends = new int[arr.size()];
		for (int i = 0; i < ends.length; i++) ends[i] = arr.get(i).getAsInt();
		if (image == null || ends.length == 0 || w <= 0 || h <= 0 || image.getWidth() != w || image.getHeight() != h * ends.length)
			throw new IOException("GIF şeridi bozuk");
		return new Strip(image, w, h, ends);
	}

	/** GIF karelerini (konum ve bırakma kurallarıyla) birleştirir, küçültür ve dikey şeride dizer. */
	static Strip decode(byte[] bytes) throws IOException {
		try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
			Iterator<ImageReader> readers = ImageIO.getImageReadersByFormatName("gif");
			if (!readers.hasNext()) throw new IOException("GIF okuyucu yok");
			ImageReader reader = readers.next();
			try {
				reader.setInput(in, false);
				int sw = reader.getWidth(0), sh = reader.getHeight(0);
				IIOMetadata stream = reader.getStreamMetadata();
				Node screen = child(stream == null ? null : stream.getAsTree("javax_imageio_gif_stream_1.0"), "LogicalScreenDescriptor");
				if (screen != null) {
					sw = Math.max(sw, intAttr(screen, "logicalScreenWidth", sw));
					sh = Math.max(sh, intAttr(screen, "logicalScreenHeight", sh));
				}
				checkSize(sw, sh);
				int count = Math.min(MAX_FRAMES, Math.max(1, reader.getNumImages(true)));
				BufferedImage first = reader.read(0);
				float scale = Math.min(1f, Math.min(MAX_W / (float) sw, MAX_H / (float) sh));
				int w = Math.max(1, Math.round(sw * scale)), h = Math.max(1, Math.round(sh * scale));
				BufferedImage canvas = new BufferedImage(sw, sh, BufferedImage.TYPE_INT_ARGB);
				List<BufferedImage> frames = new ArrayList<>();
				int[] ends = new int[count];
				int time = 0;
				for (int i = 0; i < count; i++) {
					if (i > 0) checkSize(reader.getWidth(i), reader.getHeight(i));
					BufferedImage frame = i == 0 ? first : reader.read(i);
					Node root = reader.getImageMetadata(i).getAsTree("javax_imageio_gif_image_1.0");
					Node desc = child(root, "ImageDescriptor"), gce = child(root, "GraphicControlExtension");
					int fx = desc == null ? 0 : intAttr(desc, "imageLeftPosition", 0), fy = desc == null ? 0 : intAttr(desc, "imageTopPosition", 0);
					String disposal = gce == null ? "none" : attr(gce, "disposalMethod", "none");
					int delay = gce == null ? 10 : intAttr(gce, "delayTime", 10);
					// Tarayıcılar gibi: 0-1 (×10 ms) gecikme 100 ms sayılır.
					time += (delay <= 1 ? 10 : delay) * 10;
					ends[i] = time;
					BufferedImage before = "restoreToPrevious".equals(disposal) ? copy(canvas) : null;
					Graphics2D cg = canvas.createGraphics();
					cg.drawImage(frame, fx, fy, null);
					cg.dispose();
					frames.add(scaled(canvas, w, h));
					if ("restoreToBackgroundColor".equals(disposal)) {
						Graphics2D clear = canvas.createGraphics();
						clear.setComposite(java.awt.AlphaComposite.Clear);
						clear.fillRect(fx, fy, frame.getWidth(), frame.getHeight());
						clear.dispose();
					} else if (before != null) canvas = before;
				}
				BufferedImage strip = new BufferedImage(w, h * frames.size(), BufferedImage.TYPE_INT_ARGB);
				Graphics2D sg = strip.createGraphics();
				for (int i = 0; i < frames.size(); i++) sg.drawImage(frames.get(i), 0, i * h, null);
				sg.dispose();
				return new Strip(strip, w, h, ends);
			} finally {
				reader.dispose();
			}
		}
	}

	private static void checkSize(int w, int h) throws IOException {
		if (w <= 0 || h <= 0 || w > MAX_SIDE || h > MAX_SIDE || (long) w * h > MAX_PIXELS) throw new IOException("GIF çok büyük");
	}

	private static BufferedImage copy(BufferedImage src) {
		BufferedImage out = new BufferedImage(src.getWidth(), src.getHeight(), BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = out.createGraphics();
		g.drawImage(src, 0, 0, null);
		g.dispose();
		return out;
	}

	private static BufferedImage scaled(BufferedImage src, int w, int h) {
		BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = out.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
		g.drawImage(src, 0, 0, w, h, null);
		g.dispose();
		return out;
	}

	private static Node child(Node parent, String name) {
		if (parent == null) return null;
		for (Node n = parent.getFirstChild(); n != null; n = n.getNextSibling()) if (name.equals(n.getNodeName())) return n;
		return null;
	}

	private static String attr(Node n, String name, String def) {
		Node a = n.getAttributes() == null ? null : n.getAttributes().getNamedItem(name);
		return a == null ? def : a.getNodeValue();
	}

	private static int intAttr(Node n, String name, int def) {
		try {
			return Integer.parseInt(attr(n, name, String.valueOf(def)));
		} catch (NumberFormatException e) {
			return def;
		}
	}
}
