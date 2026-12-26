package com.patron.pclient.modules;

import com.patron.pclient.L;
import com.patron.pclient.builds.BlockDef;
import com.patron.pclient.builds.Ghost;
import com.patron.pclient.builds.Materials;
import com.patron.pclient.builds.Progress;
import com.patron.pclient.builds.Workshop;
import com.patron.pclient.gui.BuildSiteScreen;
import com.patron.pclient.gui.BuildsScreen;
import com.patron.pclient.gui.Theme;
import com.patron.pclient.module.Category;
import com.patron.pclient.module.HudModule;
import com.patron.pclient.module.ModuleManager;
import com.patron.pclient.module.setting.KeySetting;
import com.patron.pclient.platform.Gfx;
import com.patron.pclient.platform.ItemInfo;
import com.patron.pclient.platform.Keys;
import com.patron.pclient.platform.Platform;

/**
 * Yapı atölyesinin tuşu ve ekrandaki ilerleme kutusu. Kutu yalnızca oyuncu bir yapıyı kendisi kurarken görünür: ilerleme,
 * katman ve bakılan yere hangi bloğun geleceği. Modül kapatılınca yalnızca kutu kalkar; tuş her zaman çalışır.
 */
public final class BuildsModule extends HudModule {
	public final KeySetting openKey = add(new KeySetting("openKey", "setting.builds.openKey", Keys.H));
	/** Yerleştirirken ve düzenlerken kullanılan tuşlar (Yapı atölyesi ayarlarından değiştirilir). */
	public final KeySetting rotateKey = add(new KeySetting("rotateKey", "setting.builds.rotateKey", Keys.R));
	public final KeySetting raiseKey = add(new KeySetting("raiseKey", "setting.builds.raiseKey", Keys.PAGE_UP));
	public final KeySetting lowerKey = add(new KeySetting("lowerKey", "setting.builds.lowerKey", Keys.PAGE_DOWN));
	public final KeySetting confirmKey = add(new KeySetting("confirmKey", "setting.builds.confirmKey", Keys.ENTER));
	public final KeySetting aheadKey = add(new KeySetting("aheadKey", "setting.builds.aheadKey", Keys.UP));
	public final KeySetting backKey = add(new KeySetting("backKey", "setting.builds.backKey", Keys.DOWN));
	public final KeySetting leftKey = add(new KeySetting("leftKey", "setting.builds.leftKey", Keys.LEFT));
	public final KeySetting rightKey = add(new KeySetting("rightKey", "setting.builds.rightKey", Keys.RIGHT));
	public final KeySetting nextKey = add(new KeySetting("nextKey", "setting.builds.nextKey", Keys.UNKNOWN));
	public final KeySetting undoKey = add(new KeySetting("undoKey", "setting.builds.undoKey", Keys.BACKSPACE));
	private BlockDef wanted;
	private ItemInfo item;
	private Object itemWorld;

	public BuildsModule() { super("schematics", Category.MECHANIC, "house", true, 0.5, 0.27); }

	/** Tuş bu mu. Modül yalnızca ekrandaki ilerleme kutusudur: kapalıyken de tuş çalışır. */
	public static boolean opens(int key) {
		BuildsModule m = ModuleManager.get(BuildsModule.class);
		return m != null && key == m.openKey.get();
	}

	/** Dünyada yapı varsa onun ekranı, yoksa katalog. */
	public static void open() {
		// Bir yapıya bakarak açılırsa o yapı seçilir.
		Workshop.Site aimed = Workshop.aimed();
		if (aimed != null) Workshop.select(aimed);
		Platform.screens().open(Workshop.site() != null || Workshop.working() >= 0 ? new BuildSiteScreen() : new BuildsScreen(null));
	}

	public static BuildsModule get() { return ModuleManager.get(BuildsModule.class); }

	/** Basılan tuş bu ayara mı atanmış (Enter, sayısal tuş takımının Enter'ını da kapsar). */
	public static boolean is(KeySetting k, int key) {
		return key != Keys.UNKNOWN && (k.get() == key || k.get() == Keys.ENTER && key == Keys.KP_ENTER);
	}

	/** Yerleştirirken ekranın altındaki ipucu çubuğu yeter; kutu yalnızca kendisi kurarken görünür. */
	@Override public boolean visible(boolean preview) { return preview || Workshop.site() != null && Workshop.ghost() != null && !Workshop.site().placing(); }

	@Override protected void draw(Gfx g, boolean preview) {
		Workshop.Site site = preview ? null : Workshop.site();
		Ghost ghost = preview ? null : Workshop.ghost();
		Progress p = ghost == null ? null : ghost.progress();
		Progress.Target t = preview ? null : Workshop.target();
		String name = site == null ? "Starter Oak House" : site.name, hint = L.t("builds.hudOpen", openKey.display());
		String line = preview || p == null ? L.t("builds.layer", 3, 9) + "  ·  42%" : (site.whole() ? "" : L.t("builds.layer", site.layer() + 1, ghost.build.sy) + "  ·  ")
			+ (p.total() == 0 ? 0 : (int) (100L * p.finished() / p.total())) + "%";
		String target = t == null ? null : t.extra ? L.t("builds.hudExtra") : t.turned ? L.t("builds.hudTurned", name(t.want)) : t.wrong ? L.t("builds.hudWrong", name(t.want)) : name(t.want);
		w = Math.max(130, Math.max(g.fonts().width(name), Math.max(g.fonts().width(line), g.fonts().width(hint))) + 14);
		if (target != null) w = Math.max(w, g.fonts().width(target) + 36);
		h = 41 + (target == null ? 0 : 21);
		if (background.on()) Theme.hudBox(g, 0, 0, w, h);
		g.text(name, 7, 5, color.get(), true);
		g.text(line, 7, 16, Theme.MUTED, true);
		g.fill(7, 26, w - 7, 28, 0x50FFFFFF);
		float part = preview ? 0.42f : p == null || p.total() == 0 ? 0 : p.finished() / (float) p.total();
		g.fill(7, 26, 7 + Math.round((w - 14) * part), 28, 0xFF3DDC84);
		g.text(hint, 7, 31, 0xFFA8ADB8, true);
		if (target == null) return;
		ItemInfo icon = t.want == null ? null : item(t.want);
		if (icon != null && !icon.empty) g.item(icon.stack, 7, 42);
		g.text(target, icon != null && !icon.empty ? 27 : 7, 46, t.wrong || t.extra ? 0xFFFF6B6B : t.turned ? 0xFFFFB454 : 0xFFFFFFFF, true);
	}

	private ItemInfo item(BlockDef def) {
		if (!def.equals(wanted) || itemWorld != Platform.game().levelToken()) {
			wanted = def;
			itemWorld = Platform.game().levelToken();
			item = Materials.info(def);
		}
		return item;
	}

	private String name(BlockDef def) {
		ItemInfo i = def == null ? null : item(def);
		return i == null || i.empty ? def == null ? "" : def.name.replace('_', ' ') : i.name;
	}
}
