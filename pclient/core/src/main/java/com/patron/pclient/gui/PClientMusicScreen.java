package com.patron.pclient.gui;

import com.patron.pclient.platform.Gfx;
import com.patron.pclient.platform.ScreenRef;
import com.patron.pclient.L;
import com.patron.pclient.bridge.Media;
import com.patron.pclient.module.ModuleManager;
import com.patron.pclient.module.setting.KeySetting;
import com.patron.pclient.modules.MusicModule;

/** Oyun içi müzik (bilgisayarda çalan oynatıcı): çalan şarkı, kapak, oynatma kontrolleri, ses ve HUD ayarları. */
public final class PClientMusicScreen extends PcScreen {
	private final MusicPanel panel = new MusicPanel(this);

	public PClientMusicScreen(ScreenRef parent) { super("title.music", parent); }

	@Override protected String dock() { return "music"; }

	@Override protected void draw(Gfx g, int mx, int my) {
		Media.poll(1500);
		frame(g, 430, 230, L.up("music.title"));
		int x1 = fx + 16, x2 = fx + fw - 16, top = fy + FRAME_HEADER + 14;
		if (!Media.reachable()) notice(g, "music.launcher", null, null);
		else if (!Media.known()) notice(g, "music.loading", null, null);
		else if (Media.track() == null) notice(g, "music.nothing", null, null);
		else {
			panel.draw(g, Media.track(), x1, top, x2, 92, true);
			if (Media.error() != null) g.text(Theme.ellipsize(Media.error(), x2 - x1), x1, top + 100, 0xFFE5A04D, false);
		}
		footer(g, x1, x2);
	}

	private void notice(Gfx g, String key, String button, Runnable action) {
		int cx = fx + fw / 2, y = fy + FRAME_HEADER + 34;
		PixelIcons.drawCentered(g, "music", cx, y + 10, 3, Theme.FAINT);
		java.util.List<String> lines = font().split(L.t(key), fw - 60);
		y += 34;
		for (String line : lines) {
			Draw.centeredText(g, line, cx, y, Theme.MUTED, true);
			y += 11;
		}
		if (button != null) {
			int w = Theme.spacedWidth(button, 1) + 28;
			button(g, cx - w / 2, y + 8, cx + w / 2, y + 28, button, Style.PRIMARY, action);
		}
	}

	private void footer(Gfx g, int x1, int x2) {
		final MusicModule module = ModuleManager.get(MusicModule.class);
		int y = fy + fh - 24;
		String name = module.isEnabled() ? L.t("music.keyHint", ((KeySetting) module.setting("controlsKey")).display())
			: L.t("music.hud");
		String settings = L.up("card.settings");
		int sw = Theme.spacedWidth(settings, 1) + 18;
		button(g, x2 - sw, y, x2, y + 16, settings, Style.GHOST, () -> open(new ModuleSettingsScreen(module, this)));
		// Kontrol tuşu (modül) ile ekrandaki kutu ayrı açılıp kapanır.
		final boolean on = module.isEnabled(), shown = on && module.player.on();
		String hud = L.up(shown ? "music.hudOn" : "music.hudOff"), key = L.up(on ? "music.keyOn" : "music.keyOff");
		int hx = x2 - sw - 6 - Theme.spacedWidth(hud, 1) - 18, kx = hx - 6 - Theme.spacedWidth(key, 1) - 18;
		button(g, hx, y, x2 - sw - 6, y + 16, hud, shown ? Style.PRIMARY : Style.SECONDARY, () -> {
			module.player.set(!shown);
			if (!shown) module.setEnabled(true);
			com.patron.pclient.config.PClientConfig.touch(module.id);
		});
		button(g, kx, y, hx - 6, y + 16, key, on ? Style.PRIMARY : Style.SECONDARY, () -> {
			module.setEnabled(!on);
			com.patron.pclient.config.PClientConfig.touch(module.id);
		});
		g.text(Theme.ellipsize(name, kx - x1 - 8), x1, y + 4, Theme.FAINT, false);
	}

	@Override public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
		return panel.mouseDragged(x) || super.mouseDragged(x, y, button, dx, dy);
	}

	@Override public boolean mouseReleased(double x, double y, int button) {
		panel.mouseReleased();
		return super.mouseReleased(x, y, button);
	}
}
