package com.patron.pclient.modules;

import com.patron.pclient.L;
import com.patron.pclient.builds.Materials;
import com.patron.pclient.builds.Workshop;
import com.patron.pclient.gui.Theme;
import com.patron.pclient.module.Category;
import com.patron.pclient.module.HudModule;
import com.patron.pclient.module.setting.SliderSetting;
import com.patron.pclient.platform.Gfx;
import com.patron.pclient.platform.ItemInfo;
import com.patron.pclient.platform.Platform;
import com.patron.pclient.platform.WorldPort;
import java.util.ArrayList;
import java.util.List;

/**
 * Kurulan yapının kalan malzemeleri ekranda: en çok gerekenler önce, yanında üstündeki sayı. İsteğe bağlıdır; aynı liste yapı
 * panelinde (H) her zaman vardır.
 */
public final class BuildMaterialsModule extends HudModule {
	public final SliderSetting rows = add(new SliderSetting("rows", "setting.buildMaterials.rows", 6, 3, 12, 1, "%.0f"));

	public BuildMaterialsModule() { super("buildMaterials", Category.MECHANIC, "layers", false, 0.99, 0.3); }

	@Override public boolean visible(boolean preview) { return preview || Workshop.site() != null && Workshop.ghost() != null && !Workshop.site().placing(); }

	@Override protected void draw(Gfx g, boolean preview) {
		List<Materials.Line> left = new ArrayList<>();
		if (!preview) for (Materials.Line m : Workshop.materials()) if (m.left > 0) left.add(m);
		left.sort((a, b) -> Integer.compare(b.left, a.left));
		int max = (int) Math.round(rows.get()), shown = preview ? 3 : Math.min(max, left.size());
		String title = L.t("builds.remaining");
		w = 150;
		h = 16 + Math.max(1, shown) * 17 + (left.size() > shown ? 10 : 0);
		if (background.on()) Theme.hudBox(g, 0, 0, w, h);
		g.text(title, 7, 5, color.get(), true);
		if (!preview && left.isEmpty()) {
			g.text(L.t("builds.allDone"), 7, 19, 0xFF3DDC84, true);
			return;
		}
		WorldPort port = Platform.world();
		for (int i = 0; i < shown; i++) {
			int y = 15 + i * 17;
			ItemInfo info = preview ? null : left.get(i).info();
			int need = preview ? 64 - i * 20 : left.get(i).left, have = preview ? 12 * i : info == null || port == null ? 0 : port.carried(info.stack);
			String name = preview ? (i == 0 ? "Oak Planks" : i == 1 ? "Cobblestone" : "Glass Pane") : info == null || info.empty ? left.get(i).item : info.name;
			if (info != null && !info.empty) g.item(info.stack, 5, y);
			String amount = have + "/" + need;
			int aw = g.fonts().width(amount);
			g.text(Theme.ellipsize(name, w - 34 - aw - 8), 25, y + 5, Theme.MUTED, true);
			g.text(amount, w - 6 - aw, y + 5, have >= need ? 0xFF3DDC84 : have > 0 ? 0xFFFFB454 : 0xFFFFFFFF, true);
		}
		if (left.size() > shown) g.text(L.t("builds.moreMaterials", left.size() - shown), 7, h - 11, 0xFFA8ADB8, true);
	}
}
