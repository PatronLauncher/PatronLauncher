package com.patron.pclient.gui;

import com.patron.pclient.cosmetics.Dress;
import com.patron.pclient.cosmetics.Mannequin;
import com.patron.pclient.cosmetics.Pixels;
import com.patron.pclient.cosmetics.Wardrobe;
import com.patron.pclient.platform.Platform;
import com.patron.pclient.platform.Texture;

/** Üstüne gelinen kozmetiğin canlı resmi: oyuncu hafifçe döner, kozmetiğin animasyonu ya da emote'un kendisi oynar. */
final class LivePortrait {
	private final LiveImage image;
	private final Mannequin figure = new Mannequin();
	/** painted arka planda çizilen, shown ekrandaki karenin kozmetiğidir. */
	private String current, painted, shown;
	private double clock;

	LivePortrait(String key) { image = new LiveImage(key); }

	/** Her karede, üstüne gelinen kozmetikle (yoksa null) bir kez çağrılır. İlk kare gelene kadar null döner. */
	Texture of(Wardrobe.Entry e, float dt) {
		String id = e == null ? null : e.id;
		if (id == null || !id.equals(current)) {
			current = id;
			clock = 0;
		}
		final Dress dress = e == null || Platform.devShots() ? null : Wardrobe.dress(e);
		if (dress == null) return null;
		clock += dt;
		if (image.idle()) {
			shown = painted;
			painted = id;
			// Emote'u izlerken oyuncu dönmez.
			figure.yaw = Portraits.yaw(e.slot) + (dress.emote() ? 0 : (float) (Math.sin(clock * 1.3) * 42));
			figure.pitch = Portraits.pitch(dress);
			final Pixels skin = FigureStage.skin();
			final boolean slim = FigureStage.slim();
			final double time = dress.emote() ? clock : dress.still() + clock;
			image.paint(Portraits.W, Portraits.H, out -> figure.portrait(out, Portraits.W, Portraits.H, skin, slim, dress, time));
		}
		return id.equals(shown) ? image.texture() : null;
	}
}
