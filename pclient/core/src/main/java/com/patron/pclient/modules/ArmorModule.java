package com.patron.pclient.modules;

import com.patron.pclient.platform.ItemInfo;
import com.patron.pclient.platform.PlayerView;
import com.patron.pclient.platform.Platform;
import com.patron.pclient.gui.PixelIcons;
import com.patron.pclient.gui.Theme;
import com.patron.pclient.platform.Gfx;
import com.patron.pclient.module.Category;
import com.patron.pclient.module.HudModule;
import com.patron.pclient.module.setting.BoolSetting;
import java.util.ArrayList;
import java.util.List;

/** Zırh parçaları ve eldeki eşya; dayanıklılık sayı veya yüzde olarak. */
public final class ArmorModule extends HudModule {
	private static final String[] SLOTS = {"head", "chest", "legs", "feet"};
	public final BoolSetting mainHand = add(new BoolSetting("mainHand", "setting.mainHand", true));
	public final BoolSetting percent = add(new BoolSetting("percent", "setting.percent", false));

	public ArmorModule() { super("armor", Category.HUD, "armor", true, 0.996, 0.97); }

	private List<ItemInfo> stacks(boolean preview) {
		List<ItemInfo> out = new ArrayList<>();
		if (preview) {
			if (mainHand.on()) out.add(Platform.game().item("minecraft:netherite_sword"));
			out.add(Platform.game().item("minecraft:diamond_helmet"));
			out.add(Platform.game().item("minecraft:diamond_chestplate"));
			out.add(Platform.game().item("minecraft:diamond_leggings"));
			out.add(Platform.game().item("minecraft:diamond_boots"));
			return out;
		}
		PlayerView p = Platform.game().player();
		if (p == null) return out;
		if (mainHand.on() && !p.mainHand().empty) out.add(p.mainHand());
		for (String s : SLOTS) if (!p.slot(s).empty) out.add(p.slot(s));
		return out;
	}

	@Override public boolean visible(boolean preview) { return worldless(preview) || !stacks(preview).isEmpty(); }

	/** Dünya yüklenmeden eşya oluşturulamaz (bileşenler bağlı değil); önizleme simgeyle çizilir. */
	private static boolean worldless(boolean preview) { return preview && !Platform.game().inWorld(); }

	private static final String[] SAMPLE = {"1561", "363", "528", "495", "429"};

	private String label(ItemInfo s) {
		if (s.damageable) {
			int left = s.maxDamage - s.damage;
			return percent.on() ? Math.round(left * 100f / s.maxDamage) + "%" : String.valueOf(left);
		}
		return s.count > 1 ? String.valueOf(s.count) : "";
	}

	private int labelColor(ItemInfo s) {
		if (!s.damageable) return color.get();
		float f = (s.maxDamage - s.damage) / (float) s.maxDamage;
		return f > 0.5f ? color.get() : f > 0.2f ? 0xFFFFD43B : 0xFFFF2A3D;
	}

	@Override protected void draw(Gfx g, boolean preview) {
		if (worldless(preview)) {
			int n = mainHand.on() ? 5 : 4;
			w = 16 + 4 + g.fonts().width("1561") + 6;
			h = n * 18 + 2;
			if (background.on()) Theme.hudBox(g, 0, 0, w, h);
			for (int i = 0; i < n; i++) {
				int y = 1 + i * 18;
				PixelIcons.draw(g, i == 0 && n == 5 ? "speed" : "armor", 4, y + 3, 1, 0xFF7DD3FC);
				g.text(SAMPLE[i + 5 - n], 22, y + 5, color.get(), true);
			}
			return;
		}
		List<ItemInfo> list = stacks(preview);
		int textW = 0;
		for (ItemInfo s : list) textW = Math.max(textW, g.fonts().width(label(s)));
		w = 16 + 4 + textW + 6;
		h = list.size() * 18 + 2;
		if (background.on()) Theme.hudBox(g, 0, 0, w, h);
		for (int i = 0; i < list.size(); i++) {
			ItemInfo s = list.get(i);
			int y = 1 + i * 18;
			g.item(s.stack, 3, y);
			g.text(label(s), 22, y + 5, labelColor(s), true);
		}
	}
}
