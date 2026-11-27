package com.patron.pclient.gui;

import com.patron.pclient.util.Lists;
import com.patron.pclient.platform.Gfx;
import com.patron.pclient.platform.Platform;
import com.patron.pclient.L;
import com.patron.pclient.config.PClientConfig;
import java.util.ArrayList;
import java.util.List;

/**
 * Arkadaş mesajı bildirimleri (Steam tarzı): sağ üstte, sağdan kayarak gelen kart; birkaç saniye kalır, sonra kayarak
 * çıkar. En çok üç kart üst üste durur. Ses ve bildirim PClient ayarlarından kapatılabilir.
 */
public final class MessageToasts {
	private static final class Toast {
		private final String from;
		private final String body;
		private final long shownAt;

		public Toast(String from, String body, long shownAt) {
			this.from = from;
			this.body = body;
			this.shownAt = shownAt;
		}

		public String from() { return from; }

		public String body() { return body; }

		public long shownAt() { return shownAt; }

		@Override public boolean equals(Object o) {
			if (this == o) return true;
			if (!(o instanceof Toast)) return false;
			Toast other = (Toast) o;
			return java.util.Objects.equals(from, other.from) && java.util.Objects.equals(body, other.body) && java.util.Objects.equals(shownAt, other.shownAt);
		}

		@Override public int hashCode() { return java.util.Objects.hash(from, body, shownAt); }

		@Override public String toString() { return "Toast[" + "from=" + from + ", " + "body=" + body + ", " + "shownAt=" + shownAt + "]"; }
	}

	private static final List<Toast> ACTIVE = new ArrayList<>();
	private static final long IN_MS = 260, STAY_MS = 5200, OUT_MS = 320;
	private static final int W = 210, MAX = 3;

	private MessageToasts() {}

	/** Yeni mesaj bildirimi (oyun iş parçacığında çağrılır). */
	public static void show(String from, String body) {
		if (!PClientConfig.get().messageToasts) return;
		synchronized (ACTIVE) {
			ACTIVE.add(new Toast(from, body, System.currentTimeMillis()));
			while (ACTIVE.size() > MAX) ACTIVE.remove(0);
		}
		if (PClientConfig.get().messageSound) Platform.game().playChime(1.7F, 0.9F);
	}

	/** 0→1 yumuşak yavaşlayan eğri. */
	private static float ease(float t) {
		t = Math.max(0, Math.min(1, t));
		return 1 - (1 - t) * (1 - t) * (1 - t);
	}

	/** HUD'dan ve PClient menülerinden her karede çağrılır. */
	public static void render(Gfx g) {
		List<Toast> list;
		long now = System.currentTimeMillis();
		synchronized (ACTIVE) {
			ACTIVE.removeIf(t -> now - t.shownAt > IN_MS + STAY_MS + OUT_MS);
			if (ACTIVE.isEmpty()) return;
			list = Lists.copyOf(ACTIVE);
		}
		int screenW = g.width();
		int y = 8;
		g.nextLayer();
		for (int i = list.size() - 1; i >= 0; i--) {
			Toast t = list.get(i);
			long age = now - t.shownAt;
			float slide = age < IN_MS ? ease(age / (float) IN_MS) : age > IN_MS + STAY_MS ? 1 - ease((age - IN_MS - STAY_MS) / (float) OUT_MS) : 1;
			List<String> lines = g.fonts().split(t.body, W - 46);
			if (lines.size() > 2) lines = lines.subList(0, 2);
			int h = 26 + lines.size() * 10;
			int x = screenW - 8 - Math.round(W * slide);
			Theme.notched(g, x, y, x + W, y + h, 4, 0xF20A0B10);
			Theme.notchedOutline(g, x, y, x + W, y + h, 4, Theme.LINE_STRONG);
			g.fill(x, y + 4, x + 2, y + h - 4, Theme.accent());
			// Avatar: adın ilk harfi.
			Theme.notched(g, x + 8, y + 7, x + 28, y + 27, 3, Theme.withAlpha(Theme.accent(), 0x48));
			String letter = t.from.isEmpty() ? "?" : t.from.substring(0, 1).toUpperCase();
			g.text(letter, x + 18 - g.fonts().width(letter) / 2, y + 13, Theme.TEXT, false);
			g.text(Theme.ellipsize(t.from, W - 90), x + 34, y + 7, Theme.TEXT, false);
			String hint = L.t("friends.openHint");
			Theme.scaledText(g, hint, x + W - 8 - g.fonts().width(hint) * 0.7f, y + 8, 0.7f, Theme.FAINT, false);
			int ly = y + 19;
			for (String l : lines) {
				g.text(l, x + 34, ly, Theme.MUTED, false);
				ly += 10;
			}
			// Kalan süre çubuğu.
			float left = 1 - Math.min(1, Math.max(0, (age - IN_MS) / (float) STAY_MS));
			g.fill(x + 6, y + h - 3, x + 6 + Math.round((W - 12) * left), y + h - 2, Theme.withAlpha(Theme.accent(), 0x90));
			y += h + 6;
		}
	}
}
