package com.patron.pclient.modules;

import com.patron.pclient.gui.MusicPanel;
import com.patron.pclient.platform.Keys;
import com.patron.pclient.platform.Gfx;
import com.patron.pclient.L;
import com.patron.pclient.bridge.Media;
import com.patron.pclient.gui.PcTextures;
import com.patron.pclient.gui.Theme;
import com.patron.pclient.module.Category;
import com.patron.pclient.module.HudModule;
import com.patron.pclient.module.setting.BoolSetting;
import com.patron.pclient.module.setting.KeySetting;

/** Bilgisayarda çalan şarkıyı (Spotify, YouTube Music, Deezer…) ekranda gösterir. Kontroller alt çubuktaki müzik ekranındadır. */
public final class MusicModule extends HudModule {
	private static final int WIDTH = 156, HEIGHT = 38;
	public final BoolSetting showCover = add(new BoolSetting("cover", "setting.musicCover", true));
	public final BoolSetting showProgress = add(new BoolSetting("progress", "setting.musicProgress", true));
	public final KeySetting controlsKey = add(new KeySetting("controlsKey", "setting.musicControls", Keys.J));

	public MusicModule() { super("music", Category.HUD, "music", false, 0.004, 0.62); }

	@Override public void tick() { Media.poll(4000); }

	@Override public boolean visible(boolean preview) { return preview || Media.track() != null; }

	@Override protected void draw(Gfx g, boolean preview) {
		Media.Track t = Media.track();
		String title = t != null ? t.title() : L.t("music.previewTitle"), artists = t != null ? t.artists() : L.t("music.previewArtist");
		w = WIDTH;
		h = HEIGHT;
		if (background.on()) Theme.hudBox(g, 0, 0, w, h);
		int textX = 6;
		if (showCover.on()) {
			PcTextures.Image cover = t == null || t.image().isEmpty() ? null : MusicPanel.cover(t.image());
			if (cover != null) cover.blit(g, 4, 4, 30, 30);
			else g.fill(4, 4, 34, 34, 0x30FFFFFF);
			textX = 39;
		}
		int room = w - textX - 5;
		g.text(Theme.ellipsize(title, room), textX, 6, color.get(), true);
		g.text(Theme.ellipsize(artists, room), textX, 17, 0xFFB5BAC6, true);
		if (showProgress.on()) {
			double fraction = t == null || t.durationMs() <= 0 ? 0.42 : Math.min(1, t.position() / (double) t.durationMs());
			g.fill(textX, 30, w - 5, 32, 0x50FFFFFF);
			g.fill(textX, 30, textX + (int) ((w - 5 - textX) * fraction), 32, 0xFF1ED760);
		}
	}
}
