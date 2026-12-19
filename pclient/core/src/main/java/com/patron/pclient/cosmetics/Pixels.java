package com.patron.pclient.cosmetics;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import javax.imageio.ImageIO;

/** Vitrin çiziminde okunan doku: ARGB pikseller. */
public final class Pixels {
	final int w, h;
	final int[] argb;
	/** Yarı saydam pikseli var mı (varsa ikinci geçişte karıştırılarak çizilir). */
	final boolean translucent;

	public Pixels(BufferedImage image) {
		w = image.getWidth();
		h = image.getHeight();
		argb = image.getRGB(0, 0, w, h, null, 0, w);
		boolean mixed = false;
		for (int p : argb) {
			int a = p >>> 24;
			if (a >= Mannequin.CUT && a < Mannequin.SOLID) mixed = true;
		}
		translucent = mixed;
	}

	/** Dörtgenin okuduğu alanda görünen piksel var mı. */
	boolean painted(float[] v) {
		int c = 2 * CosmeticPack.STRIDE;
		for (int y = Math.round(v[4] * h); y < Math.round(v[c + 4] * h); y++)
			for (int x = Math.round(v[3] * w); x < Math.round(v[c + 3] * w); x++) if (argb[y * w + x] >>> 24 >= Mannequin.CUT) return true;
		return false;
	}

	static Pixels of(byte[] png) throws IOException {
		BufferedImage image = ImageIO.read(new ByteArrayInputStream(png));
		if (image == null || image.getWidth() > 1024 || image.getHeight() > 1024) throw new IOException("doku okunamadı");
		return new Pixels(image);
	}
}
