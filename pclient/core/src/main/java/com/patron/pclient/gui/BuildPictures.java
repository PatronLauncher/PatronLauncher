package com.patron.pclient.gui;

import com.patron.pclient.builds.Catalog;
import com.patron.pclient.builds.Miniature;
import com.patron.pclient.builds.Workshop;
import com.patron.pclient.platform.Async;
import com.patron.pclient.platform.Platform;
import com.patron.pclient.platform.Texture;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.Callable;
import javax.imageio.ImageIO;

/** Yapı kartlarının resimleri: katalogdakiler hazır gelir, oyuncunun kendi dosyaları arka planda çizilir. Son görülenler bellekte kalır. */
final class BuildPictures {
	static final int W = 280, H = 210;
	private static final int KEEP = 96, AT_ONCE = 3;

	/** Açılamayan dosyanın resmi null kalır ve yeniden denenmez. */
	private static final Map<String, Texture> READY = new LinkedHashMap<>(64, 0.75f, true);
	private static final java.util.Set<String> WORKING = new java.util.HashSet<>();
	/** Atölyenin sınırlarını aşan dosyalar. */
	private static final java.util.Set<String> TOO_BIG = new java.util.HashSet<>();

	private BuildPictures() {}

	/** Oyunun dokuları okunabiliyorsa kart onlarla çizilir; yoksa ve ayrıca inen büyük yapılarda katalogdaki hazır resim. */
	static Texture of(final Catalog.Entry e) {
		final boolean textured = e.sha == null && Platform.game().resources() != null;
		return get("catalog:" + e.id, () -> textured ? draw(Catalog.build(e)) : ImageIO.read(new ByteArrayInputStream(Catalog.picture(e))));
	}

	static Texture ofFile(final String path) { return get("file:" + path, () -> draw(Workshop.open("file:" + path))); }

	private static BufferedImage draw(com.patron.pclient.builds.Blueprint build) {
		int w = W * 3 / 2, h = H * 3 / 2;
		int[] pixels = new int[w * h];
		new Miniature(build).draw(pixels, w, h, 35, 28, 1, true);
		BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
		out.setRGB(0, 0, w, h, pixels, 0, w);
		return out;
	}

	/** Dosya okunamadı mı (resmi denendi ve olmadı). */
	static boolean broken(String path) { return READY.containsKey("file:" + path) && READY.get("file:" + path) == null; }

	/** Dosya atölyenin sınırlarını aşıyor mu (resmi denendi). */
	static boolean tooBig(String path) { return TOO_BIG.contains("file:" + path); }

	/** Klasör yenilenince: değişmiş olabilecek dosya resimleri bırakılır. */
	static void forgetFiles() {
		for (Iterator<Map.Entry<String, Texture>> i = READY.entrySet().iterator(); i.hasNext(); ) {
			Map.Entry<String, Texture> e = i.next();
			if (!e.getKey().startsWith("file:")) continue;
			TOO_BIG.remove(e.getKey());
			if (e.getValue() != null) Platform.textures().release(e.getValue());
			i.remove();
		}
	}

	private static Texture get(final String key, final Callable<BufferedImage> draw) {
		if (READY.containsKey(key)) return READY.get(key);
		if (WORKING.size() >= AT_ONCE || !WORKING.add(key)) return null;
		Async.io(() -> {
			BufferedImage image = draw.call();
			if (image == null) throw new IOException("resim okunamadı");
			return Platform.textures().prepare(image);
		}).whenComplete((image, failure) -> Platform.game().execute(() -> {
			WORKING.remove(key);
			if (image == null) Platform.log().warn("Yapı resmi hazırlanamadı: {}", key, failure);
			if (com.patron.pclient.builds.Blueprint.tooBig(failure)) TOO_BIG.add(key);
			READY.put(key, image == null ? null : Platform.textures().dynamic("build:" + key, image, true));
			Iterator<Map.Entry<String, Texture>> i = READY.entrySet().iterator();
			while (READY.size() > KEEP) {
				Texture old = i.next().getValue();
				if (old != null) Platform.textures().release(old);
				i.remove();
			}
		}));
		return null;
	}
}
