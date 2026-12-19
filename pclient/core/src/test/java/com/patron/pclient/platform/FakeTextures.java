package com.patron.pclient.platform;

import java.awt.image.BufferedImage;

/** Testlerde doku katmanı: her doku boyutu bilinen boş bir kayıttır (çizim RecordingGfx'e "blit" olarak düşer). */
public final class FakeTextures implements Textures {
	private static Texture of(final int w, final int h) {
		return new Texture() {
			@Override public int width() { return w; }
			@Override public int height() { return h; }
		};
	}

	@Override public Texture asset(String path) { return of(16, 16); }
	@Override public Object prepare(BufferedImage image) { return image; }
	@Override public Texture dynamic(String key, Object prepared, boolean smooth) {
		BufferedImage img = (BufferedImage) prepared;
		return of(img.getWidth(), img.getHeight());
	}
	@Override public Texture stream(String key, int[] argb, int w, int h) { return of(w, h); }
	@Override public void release(Texture t) {}
}
