package com.patron.pclient.modules;

import com.patron.pclient.platform.PlayerView;
import com.patron.pclient.platform.Keys;
import com.patron.pclient.platform.Platform;
import com.patron.pclient.platform.Gfx;
import com.patron.pclient.L;
import com.patron.pclient.gui.Theme;
import com.patron.pclient.module.Category;
import com.patron.pclient.module.Module;
import com.patron.pclient.module.ModuleManager;
import com.patron.pclient.module.Overlay;
import com.patron.pclient.module.setting.BoolSetting;
import com.patron.pclient.module.setting.KeySetting;
import com.patron.pclient.module.setting.SliderSetting;

/**
 * Yol noktalarını dünyada işaret olarak gösterir; tuşla bulunduğun yere nokta ekler ve ölünce
 * ölüm noktası bırakır. Noktalar menüdeki "Yol Noktaları" sekmesinden yönetilir.
 */
public final class WaypointsModule extends Module implements Overlay {
	public final KeySetting quickKey = add(new KeySetting("quickKey", "setting.quickWaypoint", Keys.N));
	public final BoolSetting markers = add(new BoolSetting("markers", "setting.showMarkers", true));
	public final BoolSetting distance = add(new BoolSetting("distance", "setting.showDistance", true));
	public final SliderSetting maxDistance = add(new SliderSetting("maxDistance", "setting.maxDistance", 5000, 100, 10000, 100, "%.0f"));
	public final BoolSetting deathPoint = add(new BoolSetting("deathPoint", "setting.deathPoint", true));
	private boolean wasDown, wasDead;

	public WaypointsModule() { super("waypoints", Category.MECHANIC, "flag", true); }

	public static WaypointsModule instance() { return ModuleManager.get(WaypointsModule.class); }

	@Override public void tick() {
		PlayerView p = Platform.game().player();
		if (p == null) {
			wasDead = false;
			return;
		}
		boolean down = !Platform.game().screenOpen() && quickKey.isDown();
		if (down && !wasDown) {
			Waypoints.Waypoint w = Waypoints.addHere(L.t("waypoints.defaultName", Waypoints.current().size() + 1), Waypoints.nextColor(), false);
			if (w != null) Platform.game().actionBar(L.t("waypoints.added", w.name, w.x, w.y, w.z));
		}
		wasDown = down;
		boolean dead = p.dead();
		if (dead && !wasDead && deathPoint.on()) Waypoints.addHere(L.t("waypoints.death"), 0xFFFF4D5E, true);
		wasDead = dead;
	}

	@Override public void renderOverlay(Gfx g) {
		PlayerView p = Platform.game().player();
		if (!markers.on() || p == null || !Platform.game().inWorld()) return;
		String dim = Waypoints.dimension();
		for (Waypoints.Waypoint w : Waypoints.current()) {
			if (!w.visible || !w.dimension.equals(dim)) continue;
			double dist = w.distanceTo(p.x(), p.y(), p.z());
			if (dist > maxDistance.get()) continue;
			int[] at = Platform.game().project(w.x + 0.5, w.y + 1.2, w.z + 0.5, g.width(), g.height());
			if (at == null) continue;
			int sx = at[0], sy = at[1];
			// Elmas işaret + ad + mesafe
			int c = w.color;
			for (int i = 0; i < 5; i++) g.fill(sx - i, sy - 5 + i, sx + i + 1, sy - 4 + i, c);
			for (int i = 0; i < 4; i++) g.fill(sx - 3 + i, sy + i, sx + 4 - i, sy + i + 1, c);
			String label = distance.on() ? w.name + "  " + Math.round(dist) + "m" : w.name;
			int lw = g.fonts().width(label) + 8;
			g.fill(sx - lw / 2, sy - 19, sx + lw / 2, sy - 8, 0x90000000);
			g.fill(sx - lw / 2, sy - 9, sx + lw / 2, sy - 8, Theme.withAlpha(c, 0xFF));
			g.text(label, sx - lw / 2 + 4, sy - 17, 0xFFFFFFFF, false);
		}
	}
}
