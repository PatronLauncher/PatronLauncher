package com.patron.pclient.gui;

import com.patron.pclient.platform.Gfx;
import com.patron.pclient.platform.Platform;
import com.patron.pclient.L;
import com.patron.pclient.bridge.Media;

/** ESC menüsü: oyuna dönüş, Minecraft ayarları, PClient kısayolları ve çıkış. */
public final class PClientPauseScreen extends PcScreen {
	private final MusicPanel music = new MusicPanel(this);

	public PClientPauseScreen() { super("title.pause", null); }

	@Override public boolean isPauseScreen() { return true; }

	@Override protected String dock() { return "home"; }

	@Override public void onClose() {
		Platform.screens().open(null);
		Platform.game().grabMouse();
	}

	/** Minecraft'ın kendi çevirisiyle büyük harf etiket. */
	private static String mc(String key) { return L.upper(Platform.game().translate(key)); }

	@Override protected void draw(Gfx g, int mx, int my) {
		int cx = width / 2, w = 210, half = (w - 6) / 2, bh = 20;
		int y = Math.max(10, height / 2 - 100);
		Theme.logo(g, cx - 13, y, 26);
		y += 32;
		String p = "P", client = "CLIENT";
		int tw = font().width(p) + Theme.spacedWidth(client, 2) + 2;
		Theme.scaledText(g, p, cx - tw * 0.75f, y, 1.5f, Theme.accent(), true);
		g.push();
		g.translate(cx - tw * 0.75f + (font().width(p) + 1) * 1.5f, y);
		g.scale(1.5f, 1.5f);
		Theme.spaced(g, client, 0, 0, Theme.TEXT, 2);
		g.pop();
		y += 16;
		String server = Platform.game().currentServer();
		String where = Platform.game().isLocalServer() ? L.t("pause.singleplayer") : server != null ? server : L.t("pause.multiplayer");
		Draw.centeredText(g, Theme.ellipsize(where, w), cx, y, Theme.MUTED, true);
		y += 16;

		int x1 = cx - w / 2, x2 = cx + w / 2;
		button(g, x1, y, x2, y + 24, mc("menu.returnToGame"), Style.PRIMARY, this::onClose);
		y += 30;
		button(g, x1, y, x1 + half, y + bh, L.up("pause.minecraftOptions"), Style.SECONDARY,
			() -> open(Platform.screens().vanilla("options")));
		button(g, x2 - half, y, x2, y + bh, L.up("home.modules"), Style.SECONDARY,
			() -> Nav.open("modules", this));
		y += bh + 6;
		button(g, x1, y, x1 + half, y + bh, L.up("dock.hud"), Style.GHOST, () -> Nav.open("hud", this));
		button(g, x2 - half, y, x2, y + bh, L.up("dock.settings"), Style.GHOST, () -> Nav.open("settings", this));
		y += bh + 12;
		String quit = mc(Platform.game().isLocalServer() ? "menu.returnToMenu" : "menu.disconnect");
		button(g, x1, y, x2, y + bh, quit, Style.DANGER, () -> Platform.game().disconnect());
		drawMusic(g, cx - w / 2);
		accountWidget(g);
	}

	/** Çalan şarkı varsa sağ üstte oynatıcı; menüyle çakışmayacak genişliğe sığdırılır. */
	private void drawMusic(Gfx g, int menuLeft) {
		Media.poll(2000);
		Media.Track track = Media.track();
		int w = Math.min(280, menuLeft - 16);
		if (track == null || w < 150) return;
		boolean narrow = w - 19 - 60 < 170;
		int cover = narrow ? 40 : 60, h = narrow ? 92 : 80, x = width - w - 8, y = 8;
		Theme.notched(g, x, y, x + w, y + h, 5, 0xE00A0B10);
		Theme.notchedOutline(g, x, y, x + w, y + h, 5, Theme.withAlpha(MusicPanel.GREEN, 0x90));
		music.draw(g, track, x + 9, y + 10, x + w - 10, cover, false);
	}

	@Override public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
		return music.mouseDragged(x) || super.mouseDragged(x, y, button, dx, dy);
	}

	@Override public boolean mouseReleased(double x, double y, int button) {
		music.mouseReleased();
		return super.mouseReleased(x, y, button);
	}
}
