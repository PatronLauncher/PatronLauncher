package com.patron.pclient.gui;

import com.patron.pclient.platform.Async;
import com.patron.pclient.platform.Gfx;
import com.patron.pclient.platform.Http;
import com.patron.pclient.platform.Platform;
import com.patron.pclient.platform.Texture;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import javax.imageio.ImageIO;

/**
 * Çalışma anında yüklenen dokular (tema görselleri, kapak resimleri, mod simgeleri). Görsel arka planda indirilir ve
 * çözülür; oyunun doku kaydına yalnızca ana iş parçacığında yüklenir.
 */
public final class PcTextures {
	public static final class Image {
		private final Texture texture;
		private final int width, height;

		public Image(Texture texture, int width, int height) {
			this.texture = texture;
			this.width = width;
			this.height = height;
		}

		public Texture texture() { return texture; }

		public int width() { return width; }

		public int height() { return height; }

		public void blit(Gfx g, int x, int y, int w, int h) {
			g.blit(texture, x, y, 0, 0, w, h, width, height, width, height);
		}

		/** Alanı oranı bozmadan doldurur; taşan kenarlar kırpılır. */
		public void cover(Gfx g, int x, int y, int w, int h) {
			int regionW = width, regionH = width * h / w;
			if (regionH > height) {
				regionH = height;
				regionW = height * w / h;
			}
			g.blit(texture, x, y, (width - regionW) / 2f, (height - regionH) / 2f, w, h, regionW, regionH, width, height);
		}

		/** Alanın içine oranı bozmadan sığdırır ve ortalar. */
		public void contain(Gfx g, int x, int y, int w, int h) {
			float scale = Math.min(w / (float) width, h / (float) height);
			int drawW = Math.round(width * scale), drawH = Math.round(height * scale);
			blit(g, x + (w - drawW) / 2, y + (h - drawH) / 2, drawW, drawH);
		}
	}

	private static final Map<String, Image> LOADED = new ConcurrentHashMap<>();
	private static final Set<String> PENDING = Collections.newSetFromMap(new ConcurrentHashMap<String, Boolean>());
	private static final Set<String> FAILED = Collections.newSetFromMap(new ConcurrentHashMap<String, Boolean>());

	private PcTextures() {}

	/** Yüklenmişse dokuyu döner; değilse arka planda yüklemeyi başlatır ve null döner. */
	public static Image get(String key, Callable<byte[]> source) {
		Image image = LOADED.get(key);
		if (image != null || FAILED.contains(key) || !PENDING.add(key)) return image;
		Async.io(() -> {
			BufferedImage decoded = decode(source.call());
			return new Object[] { Platform.textures().prepare(decoded), decoded.getWidth(), decoded.getHeight() };
		}).whenComplete((pixels, error) -> {
			if (error != null || pixels == null) {
				Platform.log().debug("Görsel yüklenemedi: {}", key, error);
				FAILED.add(key);
				PENDING.remove(key);
				return;
			}
			Platform.game().execute(() -> {
				Texture texture = Platform.textures().dynamic(key, pixels[0]);
				if (texture == null) FAILED.add(key);
				else LOADED.put(key, new Image(texture, (Integer) pixels[1], (Integer) pixels[2]));
				PENDING.remove(key);
			});
		});
		return null;
	}

	/** Dokuyu bellekten atar; tekrar istenirse yeniden yüklenir. */
	public static void release(String key) {
		Image image = LOADED.remove(key);
		if (image != null) Platform.textures().release(image.texture);
		FAILED.remove(key);
	}

	private static BufferedImage decode(byte[] bytes) throws IOException {
		BufferedImage source = ImageIO.read(new ByteArrayInputStream(bytes));
		if (source == null) throw new IOException("biçim desteklenmiyor");
		return source;
	}

	/** Yalnızca https adreslerinden, boyut sınırıyla indirir. */
	public static byte[] download(String url) throws IOException {
		URI uri = URI.create(url);
		if (!"https".equals(uri.getScheme())) throw new IOException("yalnızca https");
		HttpURLConnection c = (HttpURLConnection) uri.toURL().openConnection();
		c.setConnectTimeout(5000);
		c.setReadTimeout(10_000);
		try (InputStream in = c.getInputStream()) {
			byte[] bytes = Http.readUpTo(in, 4 * 1024 * 1024 + 1);
			if (bytes.length > 4 * 1024 * 1024) throw new IOException("görsel çok büyük");
			return bytes;
		} finally {
			c.disconnect();
		}
	}
}
