package com.patron.pclient.gui;

import com.patron.pclient.cosmetics.Dress;
import com.patron.pclient.cosmetics.Mannequin;
import com.patron.pclient.cosmetics.Pixels;
import com.patron.pclient.cosmetics.Wardrobe;
import com.patron.pclient.platform.Async;
import com.patron.pclient.platform.Platform;
import com.patron.pclient.platform.Texture;
import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.Map;

/** Market kartlarının resimleri: kozmetik, oyuncunun kendi skininin üstünde. Her biri arka planda bir kez çizilir. */
final class Portraits {
	/** Resmin piksel boyu (kartta yarısı kadar birim kaplar). */
	static final int W = 208, H = 184;

	private static final Map<String, Texture> READY = new HashMap<>();
	private static Pixels skin;
	private static boolean working;

	private Portraits() {}

	/** Kartın resmi; hazır olana kadar null. Ana iş parçacığında, her karede çağrılabilir. */
	static Texture of(Wardrobe.Entry e) {
		final Pixels now = FigureStage.skin();
		if (now != skin) {
			for (Texture t : READY.values()) if (t != null) Platform.textures().release(t);
			READY.clear();
			skin = now;
		}
		final String key = e.version();
		// Çizilemeyen resim null kalır: her karede yeniden denenmesin.
		if (working || READY.containsKey(key)) return READY.get(key);
		final Dress dress = Wardrobe.dress(e);
		if (dress == null) return null;
		working = true;
		final boolean slim = FigureStage.slim();
		Async.io(() -> Platform.textures().prepare(draw(dress, now, slim, yaw(dress.slot), dress.still()))).whenComplete((image, failure) -> Platform.game().execute(() -> {
			working = false;
			if (now != skin) return;
			if (image == null) Platform.log().error("Kozmetik resmi çizilemedi: {}", key, failure);
			READY.put(key, image == null ? null : Platform.textures().dynamic("wardrobe:" + key, image, true));
		}));
		return null;
	}

	/** Kozmetiğin göründüğü bakış yönü. */
	static float yaw(String slot) { return Dress.behind(slot) ? 205 : 26; }

	/** Auranın yerdeki halkası yukarıdan görünür. */
	static float pitch(Dress dress) { return dress.aura() ? 12 : -9; }

	/** İki kat büyük çizilip küçültülür: kenarlar yumuşak olur. */
	private static BufferedImage draw(Dress dress, Pixels skin, boolean slim, float yaw, double time) {
		int w = W * 2, h = H * 2;
		int[] big = new int[w * h], small = new int[W * H];
		Mannequin m = new Mannequin();
		m.yaw = yaw;
		m.pitch = pitch(dress);
		m.portrait(big, w, h, skin, slim, dress, time);
		for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) {
			int a = 0, r = 0, g = 0, b = 0;
			for (int i = 0; i < 4; i++) {
				int p = big[(y * 2 + i / 2) * w + x * 2 + i % 2], pa = p >>> 24;
				a += pa;
				r += (p >> 16 & 255) * pa;
				g += (p >> 8 & 255) * pa;
				b += (p & 255) * pa;
			}
			small[y * W + x] = a == 0 ? 0 : a / 4 << 24 | r / a << 16 | g / a << 8 | b / a;
		}
		BufferedImage out = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB);
		out.setRGB(0, 0, W, H, small, 0, W);
		return out;
	}
}
