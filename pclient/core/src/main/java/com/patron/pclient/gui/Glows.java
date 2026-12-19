package com.patron.pclient.gui;

import com.patron.pclient.platform.Platform;
import com.patron.pclient.platform.Texture;
import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.Map;

/** Gardırop sahnesinin ışık ve halka dokuları; her renk için bir kez üretilir. */
final class Glows {
	private static final Map<String, Texture> READY = new HashMap<>();

	private interface Shape {
		/** x, y: -1..1; sonuç opaklık 0..1. */
		double alpha(double x, double y);
	}

	private Glows() {}

	/** Ortadan kenara sönen yuvarlak ışık. */
	static Texture light(int color) {
		return get("light", color, 96, 96, (x, y) -> {
			double d = Math.max(0, 1 - Math.sqrt(x * x + y * y));
			return d * d * 0.5;
		});
	}

	/** Ayak altındaki parlak halka (basık çizilir). */
	static Texture ring(int color) {
		return get("ring", color, 160, 48, (x, y) -> {
			double d = Math.sqrt(x * x + y * y), edge = Math.max(0, 1 - Math.abs(d - 0.86) / 0.1);
			return Math.max(edge * 0.75, d < 0.86 ? 0.16 * d : 0);
		});
	}

	private static Texture get(String name, int color, int w, int h, Shape shape) {
		String key = "wardrobe-" + name + "-" + Integer.toHexString(color);
		if (READY.containsKey(key)) return READY.get(key);
		BufferedImage image = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
		for (int y = 0; y < h; y++) for (int x = 0; x < w; x++)
			image.setRGB(x, y, Theme.withAlpha(color, (int) (255 * Math.min(1, shape.alpha((x + 0.5) * 2 / w - 1, (y + 0.5) * 2 / h - 1)))));
		Texture t = Platform.textures().dynamic(key, Platform.textures().prepare(image), true);
		READY.put(key, t);
		return t;
	}
}
