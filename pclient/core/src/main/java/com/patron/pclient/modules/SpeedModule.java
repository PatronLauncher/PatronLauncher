package com.patron.pclient.modules;

import com.patron.pclient.platform.PlayerView;
import com.patron.pclient.platform.Platform;
import com.patron.pclient.platform.Gfx;
import com.patron.pclient.L;
import com.patron.pclient.module.Category;
import com.patron.pclient.module.HudModule;

/** Yatay hız (blok/saniye), konum farkından hesaplanır. */
public final class SpeedModule extends HudModule {
	/** Son tikteki konum {x, z}; oyuncu yokken null. */
	private double[] last;
	private double speed;

	public SpeedModule() { super("speed", Category.HUD, "speed", false, 0.004, 0.45); }

	@Override public void tick() {
		PlayerView p = Platform.game().player();
		if (p == null) {
			last = null;
			speed = 0;
			return;
		}
		double[] now = { p.x(), p.z() };
		if (last != null) {
			double dx = now[0] - last[0], dz = now[1] - last[1];
			// Hafif yumuşatma: sayının titremesini önler.
			speed = speed * 0.5 + Math.sqrt(dx * dx + dz * dz) * 20 * 0.5;
		}
		last = now;
	}

	@Override protected void draw(Gfx g, boolean preview) {
		textBox(g, L.t("hud.speed", String.format(java.util.Locale.ROOT, "%.2f", preview ? 5.61 : speed)));
	}
}
