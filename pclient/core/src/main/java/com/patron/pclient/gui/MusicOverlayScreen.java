package com.patron.pclient.gui;

import com.patron.pclient.platform.Gfx;
import com.patron.pclient.L;
import com.patron.pclient.bridge.Media;
import com.patron.pclient.module.ModuleManager;
import com.patron.pclient.module.setting.KeySetting;
import com.patron.pclient.platform.Platform;

/** Oyun sürerken imleci açan hafif müzik kontrol katmanı. Aynı tuş ya da ESC ile oyuna dönülür. */
public final class MusicOverlayScreen extends PcScreen {
	private final MusicPanel panel = new MusicPanel(this);

	public MusicOverlayScreen() { super("title.music", null); }

	@Override protected String dock() { return null; }

	/** Oyun karartılmadan görünür. */
	@Override public Background background() { return Background.NONE; }

	private static KeySetting controlsKey() { return (KeySetting) ModuleManager.byId("music").setting("controlsKey"); }

	@Override public void onClose() {
		Platform.screens().open(null);
		Platform.game().grabMouse();
	}

	@Override protected void draw(Gfx g, int mx, int my) {
		Media.poll(1500);
		int w = Math.min(width - 16, 280), h = 80, x = (width - w) / 2, y = height - h - 58;
		Theme.notched(g, x, y, x + w, y + h, 5, 0xF00A0B10);
		Theme.notchedOutline(g, x, y, x + w, y + h, 5, Theme.withAlpha(MusicPanel.GREEN, 0x90));
		Media.Track track = Media.track();
		if (track != null) panel.draw(g, track, x + 9, y + 10, x + w - 10, 60, false);
		else Draw.centeredText(g, Theme.ellipsize(L.t(!Media.reachable() ? "music.launcher" : !Media.known() ? "music.loading" : "music.nothing"), w - 20), x + w / 2, y + 36, Theme.MUTED, true);
		String hint = L.t("music.overlayHint", controlsKey().display());
		Draw.centeredText(g, hint, width / 2, y - 12, Theme.TEXT, true);
	}

	@Override public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
		return panel.mouseDragged(x) || super.mouseDragged(x, y, button, dx, dy);
	}

	@Override public boolean mouseReleased(double x, double y, int button) {
		panel.mouseReleased();
		return super.mouseReleased(x, y, button);
	}

	@Override public boolean keyPressed(int key, int scancode, int mods) {
		if (key == controlsKey().get()) {
			onClose();
			return true;
		}
		return super.keyPressed(key, scancode, mods);
	}
}
