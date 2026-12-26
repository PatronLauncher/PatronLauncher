package com.patron.pclient.gui;

import com.patron.pclient.L;
import com.patron.pclient.config.PClientConfig;
import com.patron.pclient.module.ModuleManager;
import com.patron.pclient.module.setting.KeySetting;
import com.patron.pclient.modules.BuildMaterialsModule;
import com.patron.pclient.modules.BuildsModule;
import com.patron.pclient.platform.Gfx;
import com.patron.pclient.platform.Keys;
import com.patron.pclient.platform.ScreenRef;
import java.util.List;

/**
 * Yapı atölyesinin ayarları: her seçenek ne yaptığını tek cümleyle anlatır, üstüne gelince küçük bir canlı resim gösterir.
 * Kolay yerleştirme, ekranda görünenler, taşıma ve bütün tuşlar burada; değişiklik hemen geçerli olur.
 */
public final class BuildSettingsScreen extends PcScreen {
	private KeySetting listening;
	private double scroll, maxScroll;
	private int px, pw, bodyY1, bodyY2;
	private String preview;
	private int previewY;

	public BuildSettingsScreen(ScreenRef parent) { super("title.builds", parent); }

	@Override protected String dock() { return null; }

	@Override public Background background() { return Background.NONE; }

	private interface Flag {
		boolean get();

		void flip();
	}

	@Override protected void draw(Gfx g, int mx, int my) {
		preview = null;
		pw = Math.min(width - 24, 400);
		px = width - pw - 8;
		int py = 8, ph = height - 16;
		panel(g, px, py, px + pw, py + ph);
		if (iconButton(g, px + 10, py + 10, 18, "back", this::onClose)) tipNow(L.t("common.back"));
		g.text(L.t("builds.settings"), px + 36, py + 12, Theme.TEXT, false);
		g.text(Theme.ellipsize(L.t("builds.settingsSub"), pw - 50), px + 36, py + 23, Theme.MUTED, false);
		bodyY1 = py + 40;
		bodyY2 = py + ph - 34;
		final PClientConfig c = PClientConfig.get();
		final BuildsModule k = BuildsModule.get();
		int l = px + 14, r = px + pw - 18, y = bodyY1 - (int) scroll;
		g.scissor(px + 1, bodyY1, px + pw - 1, bodyY2);
		y = section(g, "builds.set.easy", l, y, r);
		y = toggle(g, l, y, r, "easyPlace", HelperPreview.EASY, new Flag() {
			public boolean get() { return c.buildsEasyPlace; }

			public void flip() { c.buildsEasyPlace = !c.buildsEasyPlace; }
		});
		y = toggle(g, l, y, r, "hold", HelperPreview.HOLD, new Flag() {
			public boolean get() { return c.buildsHold; }

			public void flip() { c.buildsHold = !c.buildsHold; }
		});
		g.text(L.t("builds.set.speed"), l + 8, y + 4, c.buildsHold ? Theme.TEXT : Theme.FAINT, false);
		if (visible(y, 16)) segmented(g, r - 150, y, r, y + 16, "build-speed", new String[] { L.t("builds.set.slow"), L.t("builds.set.normal"), L.t("builds.set.fast") }, c.buildsSpeed, i -> {
			c.buildsSpeed = i;
			PClientConfig.save();
		});
		y += 24;
		y = toggle(g, l, y, r, "autoPick", HelperPreview.PICK, new Flag() {
			public boolean get() { return c.buildsAutoPick; }

			public void flip() { c.buildsAutoPick = !c.buildsAutoPick; }
		});
		y = toggle(g, l, y, r, "guard", HelperPreview.GUARD, new Flag() {
			public boolean get() { return c.buildsGuard; }

			public void flip() { c.buildsGuard = !c.buildsGuard; }
		});
		y = section(g, "builds.set.show", l, y + 4, r);
		y = toggle(g, l, y, r, "outlines", HelperPreview.LINES, new Flag() {
			public boolean get() { return c.buildsOutlines; }

			public void flip() { c.buildsOutlines = !c.buildsOutlines; }
		});
		y = toggle(g, l, y, r, "hints", null, new Flag() {
			public boolean get() { return c.buildsHints; }

			public void flip() { c.buildsHints = !c.buildsHints; }
		});
		y = toggle(g, l, y, r, "progress", null, new Flag() {
			public boolean get() { return k.isEnabled(); }

			public void flip() { k.setEnabled(!k.isEnabled()); }
		});
		y = toggle(g, l, y, r, "materials", null, new Flag() {
			public boolean get() { return ModuleManager.get(BuildMaterialsModule.class).isEnabled(); }

			public void flip() {
				BuildMaterialsModule m = ModuleManager.get(BuildMaterialsModule.class);
				m.setEnabled(!m.isEnabled());
			}
		});
		y = section(g, "builds.set.move", l, y + 4, r);
		y = toggle(g, l, y, r, "wheel", HelperPreview.CARRY, new Flag() {
			public boolean get() { return c.buildsWheel; }

			public void flip() { c.buildsWheel = !c.buildsWheel; }
		});
		y = section(g, "builds.set.keys", l, y + 4, r);
		for (String line : font().split(L.t("builds.set.keysText"), r - l)) {
			g.text(line, l, y, Theme.MUTED, false);
			y += 10;
		}
		y += 4;
		final KeySetting[] keys = { k.openKey, k.rotateKey, k.raiseKey, k.lowerKey, k.aheadKey, k.backKey, k.leftKey, k.rightKey, k.confirmKey, k.nextKey, k.undoKey };
		for (KeySetting key : keys) y = keyRow(g, l, y, r, key, keys);
		if (visible(y + 2, 18)) button(g, l, y + 2, l + 140, y + 20, L.t("builds.set.resetKeys"), Style.GHOST, () -> {
			for (KeySetting key : keys) key.reset();
			PClientConfig.save();
		});
		y += 28;
		g.endScissor();
		maxScroll = Math.max(0, y + scroll - bodyY2);
		scroll = Math.max(0, Math.min(maxScroll, scroll));
		BuildScreen.scrollbar(g, px + pw - 8, bodyY1, bodyY2, (int) (y + scroll - bodyY1), scroll, maxScroll);
		int foot = py + ph - 28;
		button(g, px + pw - 110, foot, px + pw - 12, foot + 20, L.up("builds.done"), Style.PRIMARY, this::onClose);
		if (listening != null) Draw.centeredText(g, Theme.ellipsize(L.t("builds.set.listening"), pw - 140), px + (pw - 100) / 2, foot + 6, BuildsScreen.AMBER, false);
		if (preview != null) HelperPreview.card(g, preview, Math.max(8, px - 196), Math.max(8, Math.min(height - 170, previewY)), 188);
	}

	private boolean visible(int y, int h) { return y >= bodyY1 && y + h <= bodyY2; }

	private int section(Gfx g, String title, int l, int y, int r) {
		g.fill(l, y, r, y + 1, Theme.LINE);
		Theme.spaced(g, L.up(title), l, y + 6, Theme.FAINT, 1);
		return y + 20;
	}

	/** Açıklamalı aç/kapat satırı: ad, bir cümlelik açıklama, sağda düğme; kind: üstüne gelince gösterilen canlı resim. */
	private int toggle(Gfx g, int l, int y, int r, String id, String kind, final Flag flag) {
		int textW = r - l - 34;
		g.text(Theme.ellipsize(L.t("builds.set." + id), textW), l, y, Theme.TEXT, false);
		List<String> text = font().split(L.t("builds.set." + id + ".text"), textW);
		int ty = y + 11;
		for (String line : text) {
			g.text(line, l, ty, Theme.MUTED, false);
			ty += 10;
		}
		if (visible(y - 2, 16)) toggleSwitch(g, r - 24, y - 1, flag.get(), () -> {
			flag.flip();
			PClientConfig.save();
		});
		if (kind != null && hover(l, y - 2, r - 28, ty) && y >= bodyY1 && ty <= bodyY2 + 10) {
			preview = kind;
			previewY = y - 20;
		}
		return ty + 8;
	}

	/** Tuş satırı: ne yaptığı ve atanmış tuş; aynı tuş başka işe de atanmışsa uyarır. */
	private int keyRow(Gfx g, int l, int y, int r, final KeySetting key, KeySetting[] all) {
		boolean clash = false;
		for (KeySetting other : all) if (other != key && other.get().intValue() == key.get().intValue() && key.get() != Keys.UNKNOWN) clash = true;
		g.text(Theme.ellipsize(L.t(key.labelKey), r - l - 110), l, y + 4, clash ? BuildsScreen.AMBER : Theme.TEXT, false);
		String v = listening == key ? L.t("settings.pressKey") : key.get() == Keys.UNKNOWN ? L.t("settings.unbound") : key.display();
		int w = Math.max(80, font().width(v) + 16);
		if (visible(y + 1, 16)) {
			if (button(g, r - w, y + 1, r, y + 17, v, listening == key ? Style.PRIMARY : Style.SECONDARY, () -> listening = listening == key ? null : key) && clash)
				tip("clash", L.t("builds.set.clash"));
		}
		return y + 20;
	}

	@Override public boolean mouseScrolled(double x, double y, double h, double v) {
		scroll = Math.max(0, Math.min(maxScroll, scroll - v * 30));
		return true;
	}

	@Override public boolean keyPressed(int key, int scancode, int mods) {
		if (listening != null) {
			// ESC tuşu kaldırır.
			listening.set(key == Keys.ESCAPE ? Keys.UNKNOWN : key);
			listening = null;
			PClientConfig.save();
			return true;
		}
		return super.keyPressed(key, scancode, mods);
	}
}
