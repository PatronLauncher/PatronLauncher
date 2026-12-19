package com.patron.pclient.gui;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.patron.pclient.bridge.Bridge;
import com.patron.pclient.cosmetics.Pixels;
import com.patron.pclient.platform.Async;
import com.patron.pclient.platform.Platform;
import com.patron.pclient.platform.Texture;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Base64;
import javax.imageio.ImageIO;

/**
 * Oyundaki hesabın skini (3D oyuncu modeli için). Launcher'dan köprüyle istenir: Microsoft hesabında oyuncunun kendi
 * skini, yerel hesapta ada kayıtlı lisanslı hesabın skini. Oyun bunu kendisi bulamaz; yerel hesabın kimliği uydurma
 * olduğundan Mojang'da karşılığı yoktur ve model rastgele Steve/Alex olarak kalırdı.
 */
public final class AccountSkin {
	/** Modele giydirilecek skin: 64×64 doku ve kol biçimi. */
	public static final class Skin {
		public final Texture texture;
		/** İnce kollu (Alex) model. */
		public final boolean slim;
		/** Gardırop vitrini için okunabilir kopya. */
		public final Pixels pixels;

		Skin(Texture texture, boolean slim, Pixels pixels) {
			this.texture = texture;
			this.slim = slim;
			this.pixels = pixels;
		}
	}

	/** Launcher kapalıysa ya da skin alınamadıysa bu kadar sonra yeniden denenir. */
	private static final long RETRY_MS = 20_000;

	private static String key;
	private static Skin skin;
	private static boolean loading;
	private static long retryAt;

	private AccountSkin() {}

	/** Etkin hesabın skini; henüz gelmediyse ya da hesabın skini yoksa null. Ana iş parçacığında çağrılır. */
	public static Skin current() {
		String name = Platform.game().playerName(), uuid = String.valueOf(Platform.game().playerUuid());
		final String now = name + "/" + uuid;
		if (!now.equals(key)) {
			key = now;
			skin = null;
			loading = false;
			retryAt = 0;
		}
		if (!loading && System.currentTimeMillis() >= retryAt) load(now, name, uuid);
		return skin;
	}

	private static void load(final String wanted, String name, String uuid) {
		loading = true;
		retryAt = Long.MAX_VALUE;
		JsonObject body = new JsonObject();
		body.addProperty("name", name);
		body.addProperty("uuid", uuid);
		Async.io(() -> {
			JsonObject reply = Bridge.post("/v1/skin", body, 20_000).join().getAsJsonObject();
			JsonElement png = reply.get("png");
			// Ada kayıtlı lisanslı hesap yok: varsayılan skin kalır, yeniden sorulmaz.
			if (png == null || png.isJsonNull()) return null;
			BufferedImage image = ImageIO.read(new ByteArrayInputStream(Base64.getDecoder().decode(png.getAsString())));
			if (image == null) throw new IOException("skin çözülemedi");
			BufferedImage modern = modern(image);
			return new Object[] { Platform.textures().prepare(modern), reply.has("slim") && reply.get("slim").getAsBoolean(), new Pixels(modern) };
		}).whenComplete((loaded, error) -> Platform.game().execute(() -> {
			if (!wanted.equals(key)) return;
			loading = false;
			if (error != null) {
				Platform.log().debug("Hesap skini alınamadı", error);
				retryAt = System.currentTimeMillis() + RETRY_MS;
			} else if (loaded != null) {
				Texture texture = Platform.textures().dynamic("account-skin", loaded[0], false);
				if (texture != null) skin = new Skin(texture, (Boolean) loaded[1], (Pixels) loaded[2]);
			}
		}));
	}

	/**
	 * Skini oyunun beklediği 64×64 biçime getirir. Eski 64×32 skinlerde sol kol ve bacak yoktur: sağdakiler aynalanır.
	 * Taban katman her zaman opaktır; şapka katmanı tamamen opaksa (eski editörler arka planı siyah bırakır) silinir.
	 */
	static BufferedImage modern(BufferedImage in) {
		int k = Math.max(1, in.getWidth() / 64);
		boolean old = in.getHeight() * 2 == in.getWidth();
		BufferedImage out = new BufferedImage(64 * k, 64 * k, BufferedImage.TYPE_INT_ARGB);
		for (int y = 0; y < Math.min(in.getHeight(), 64 * k); y++)
			for (int x = 0; x < Math.min(in.getWidth(), 64 * k); x++) out.setRGB(x, y, in.getRGB(x, y));
		if (old) {
			limb(out, k, 0, 16, 16, 48);
			limb(out, k, 40, 16, 32, 48);
			if (opaque(out, 32 * k, 0, 64 * k, 16 * k)) clear(out, 32 * k, 0, 64 * k, 16 * k);
		}
		solid(out, 0, 0, 32 * k, 16 * k);
		solid(out, 0, 16 * k, 64 * k, 32 * k);
		solid(out, 16 * k, 48 * k, 48 * k, 64 * k);
		return out;
	}

	/** Sağ uzvun açılımını (4×12×4) sol uzvun yerine aynalayarak kopyalar; dış ve iç yüzler yer değiştirir. */
	private static void limb(BufferedImage im, int k, int sx, int sy, int dx, int dy) {
		mirror(im, k, sx + 4, sy, dx + 4, dy, 4, 4);
		mirror(im, k, sx + 8, sy, dx + 8, dy, 4, 4);
		mirror(im, k, sx, sy + 4, dx + 8, dy + 4, 4, 12);
		mirror(im, k, sx + 4, sy + 4, dx + 4, dy + 4, 4, 12);
		mirror(im, k, sx + 8, sy + 4, dx, dy + 4, 4, 12);
		mirror(im, k, sx + 12, sy + 4, dx + 12, dy + 4, 4, 12);
	}

	private static void mirror(BufferedImage im, int k, int sx, int sy, int dx, int dy, int w, int h) {
		for (int y = 0; y < h * k; y++)
			for (int x = 0; x < w * k; x++) im.setRGB(dx * k + w * k - 1 - x, dy * k + y, im.getRGB(sx * k + x, sy * k + y));
	}

	private static boolean opaque(BufferedImage im, int x1, int y1, int x2, int y2) {
		for (int y = y1; y < y2; y++)
			for (int x = x1; x < x2; x++) if (im.getRGB(x, y) >>> 24 < 128) return false;
		return true;
	}

	private static void clear(BufferedImage im, int x1, int y1, int x2, int y2) {
		for (int y = y1; y < y2; y++)
			for (int x = x1; x < x2; x++) im.setRGB(x, y, im.getRGB(x, y) & 0xFFFFFF);
	}

	private static void solid(BufferedImage im, int x1, int y1, int x2, int y2) {
		for (int y = y1; y < y2; y++)
			for (int x = x1; x < x2; x++) im.setRGB(x, y, im.getRGB(x, y) | 0xFF000000);
	}
}
