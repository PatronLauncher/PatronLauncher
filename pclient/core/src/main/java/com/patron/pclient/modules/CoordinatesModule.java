package com.patron.pclient.modules;

import com.patron.pclient.platform.PlayerView;
import com.patron.pclient.platform.Platform;
import com.patron.pclient.platform.Gfx;
import com.patron.pclient.L;
import com.patron.pclient.module.Category;
import com.patron.pclient.module.HudModule;
import com.patron.pclient.module.setting.BoolSetting;
import java.util.ArrayList;
import java.util.List;

/** Konum, bakış yönü ve biyom. */
public final class CoordinatesModule extends HudModule {
	public final BoolSetting direction = add(new BoolSetting("direction", "setting.direction", true));
	public final BoolSetting biome = add(new BoolSetting("biome", "setting.biome", true));
	public final BoolSetting compact = add(new BoolSetting("compact", "setting.compact", false));

	public CoordinatesModule() { super("coords", Category.HUD, "pin", true, 0.004, 0.006); }

	@Override protected void draw(Gfx g, boolean preview) {
		PlayerView p = Platform.game().player();
		int x = preview || p == null ? 500 : p.blockX(), y = preview || p == null ? 62 : p.blockY(),
			z = preview || p == null ? 250 : p.blockZ();
		String dir = preview || p == null ? "north" : p.facing();
		List<String> lines = new ArrayList<>();
		if (compact.on()) lines.add(L.t("hud.xyz", x, y, z));
		else {
			lines.add("X: " + x);
			lines.add("Y: " + y);
			lines.add("Z: " + z);
		}
		if (direction.on()) lines.add(L.t("hud.facing", L.t("dir." + dir), axis(dir)));
		if (biome.on()) {
			String name = "minecraft:plains";
			if (!preview && p != null) name = p.biome();
			lines.add(L.t("hud.biome", Platform.game().translate("biome." + name.replace(':', '.'))));
		}
		linesBox(g, lines);
	}

	private static String axis(String d) {
		return d.equals("north") ? "-Z" : d.equals("south") ? "+Z" : d.equals("east") ? "+X" : d.equals("west") ? "-X" : "";
	}
}
