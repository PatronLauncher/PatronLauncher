package com.patron.pclient.modules;

import com.patron.pclient.platform.PlayerView;
import com.patron.pclient.platform.Platform;
import com.patron.pclient.platform.Gfx;
import com.patron.pclient.L;
import com.patron.pclient.module.Category;
import com.patron.pclient.module.HudModule;
import com.patron.pclient.module.setting.BoolSetting;

/**
 * Koşma tuşunu basılı tutar; Minecraft'ın kendi "koşmayı aç/kapat" davranışıyla aynıdır,
 * sunucuya fazladan hiçbir şey göndermez.
 */
public final class ToggleSprintModule extends HudModule {
	public final BoolSetting showText = add(new BoolSetting("showText", "setting.showStatus", true));
	/** Minecraft'ın kendi "Eğilme: Aç/Kapat" ayarını kullanır; modül kapanınca eski hali geri gelir. */
	public final BoolSetting toggleSneak = add(new BoolSetting("toggleSneak", "setting.toggleSneak", false));
	private Boolean savedCrouch;

	public ToggleSprintModule() {
		super("sprint", Category.MECHANIC, "run", false, 0.004, 0.995);
		background.set(false);
	}

	@Override public void tick() {
		if (Platform.game().player() != null) Platform.game().setSprintDown(true);
		if (toggleSneak.on() && savedCrouch == null) {
			savedCrouch = Platform.game().toggleCrouch();
			Platform.game().setToggleCrouch(true);
		} else if (!toggleSneak.on() && savedCrouch != null) {
			Platform.game().setToggleCrouch(savedCrouch);
			savedCrouch = null;
		}
	}

	@Override protected void onDisable() {
		Platform.game().setSprintDown(false);
		if (savedCrouch != null) Platform.game().setToggleCrouch(savedCrouch);
		savedCrouch = null;
	}

	@Override public boolean visible(boolean preview) { return showText.on(); }

	@Override protected void draw(Gfx g, boolean preview) {
		PlayerView p = Platform.game().player();
		String key = !preview && p != null && p.sneaking() ? "hud.sneaking" : "hud.sprintToggled";
		textBox(g, "[" + L.t(key) + "]");
	}
}
