package com.patron.pclient.modules;

import com.patron.pclient.platform.EffectInfo;
import com.patron.pclient.platform.PlayerView;
import com.patron.pclient.platform.Platform;
import com.patron.pclient.util.Lists;
import com.patron.pclient.gui.Theme;
import com.patron.pclient.platform.Gfx;
import com.patron.pclient.module.Category;
import com.patron.pclient.module.HudModule;
import com.patron.pclient.module.setting.BoolSetting;
import java.util.ArrayList;
import java.util.List;

/** Etkin iksirler: simge, ad + seviye ve kalan süre. */
public final class EffectsModule extends HudModule {
	private static final String[] ROMAN = {"", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"};
	public final BoolSetting icons = add(new BoolSetting("icons", "setting.icons", true));
	public final BoolSetting blink = add(new BoolSetting("blink", "setting.blink", true));

	public EffectsModule() { super("effects", Category.HUD, "potion", true, 0.004, 0.86); }

	private List<EffectInfo> effects(boolean preview) {
		if (preview) return Lists.of(Platform.game().effect("minecraft:speed", 1, 20 * 95), Platform.game().effect("minecraft:strength", 0, 20 * 48));
		PlayerView p = Platform.game().player();
		return p == null ? Lists.<EffectInfo>of() : new ArrayList<>(p.effects());
	}

	@Override public boolean visible(boolean preview) { return !effects(preview).isEmpty(); }

	private static String time(EffectInfo e) {
		if (e.infinite) return "∞";
		int s = e.durationTicks / 20;
		return String.format("%d:%02d", s / 60, s % 60);
	}

	@Override protected void draw(Gfx g, boolean preview) {
		List<EffectInfo> list = effects(preview);
		int textX = icons.on() ? 24 : 5, maxW = 0;
		for (EffectInfo e : list) maxW = Math.max(maxW, g.fonts().width(name(e)));
		w = textX + maxW + 6;
		h = list.size() * 24 + 2;
		if (background.on()) Theme.hudBox(g, 0, 0, w, h);
		for (int i = 0; i < list.size(); i++) {
			EffectInfo e = list.get(i);
			int y = 2 + i * 24;
			// Son 10 saniyede yanıp söner.
			boolean dim = blink.on() && !e.infinite && e.durationTicks < 200 && (e.durationTicks / 10) % 2 == 0;
			if (icons.on()) g.effectIcon(e.id, 3, y + 2, 18);
			g.text(name(e), textX, y + 2, dim ? 0xFF8A8F9C : color.get(), true);
			g.text(time(e), textX, y + 12, 0xFFAEB3BF, true);
		}
	}

	private static String name(EffectInfo e) {
		String n = e.name;
		int a = e.amplifier;
		return a > 0 && a < ROMAN.length ? n + " " + ROMAN[a] : n;
	}
}
