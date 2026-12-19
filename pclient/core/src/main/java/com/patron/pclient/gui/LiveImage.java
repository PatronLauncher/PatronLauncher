package com.patron.pclient.gui;

import com.patron.pclient.platform.Async;
import com.patron.pclient.platform.Platform;
import com.patron.pclient.platform.Texture;
import java.util.function.Consumer;

/**
 * Yazılımla çizilen canlı görüntü (gardırop vitrini). Kareler arka planda çizilir, ana iş parçacığı yalnızca biten kareyi
 * dokuya yükler: çizim yavaşlasa da menü takılmaz.
 */
final class LiveImage {
	private final String key;
	private int w, h;
	private int[] pixels = new int[0];
	private Texture texture;
	private boolean running;
	private volatile boolean done;

	LiveImage(String key) { this.key = key; }

	/** Yeni kare istenebilir mi: önceki çizim sürerken paint'in okuduğu nesneler değiştirilmemelidir. */
	boolean idle() {
		if (running && done) {
			running = done = false;
			texture = Platform.textures().stream(key, pixels, w, h);
		}
		return !running;
	}

	/** Kareyi çizdirir; yalnızca {@link #idle} true iken çağrılır. */
	void paint(int width, int height, Consumer<int[]> painter) {
		w = width;
		h = height;
		if (pixels.length != w * h) pixels = new int[w * h];
		final int[] target = pixels;
		running = true;
		Runnable work = () -> {
			try {
				painter.accept(target);
			} catch (RuntimeException e) {
				Platform.log().warn("Vitrin çizilemedi", e);
			}
			done = true;
		};
		// Ekran görüntüsü modunda kare hemen hazır olur.
		if (Platform.devShots()) {
			work.run();
			idle();
		} else Async.io().execute(work);
	}

	/** Son biten kare; henüz yoksa null. */
	Texture texture() { return texture; }
}
