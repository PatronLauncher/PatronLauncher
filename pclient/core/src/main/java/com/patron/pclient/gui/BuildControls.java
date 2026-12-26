package com.patron.pclient.gui;

import com.patron.pclient.L;
import com.patron.pclient.builds.Workshop;
import com.patron.pclient.config.PClientConfig;
import com.patron.pclient.module.setting.KeySetting;
import com.patron.pclient.modules.BuildsModule;
import com.patron.pclient.platform.Gfx;
import com.patron.pclient.platform.Keys;
import com.patron.pclient.platform.Platform;
import java.util.ArrayList;
import java.util.List;

/**
 * Yapı atölyesinin oyun içindeki denetimleri (ekran açık değilken): yapı taşınırken nişangahı izler, oyuncu yürüyüp
 * bakınabilir; kolay yerleştirmede sağ tık (basılı tutunca durmadan) gereken bloğu koyar; düzenlerken tıklamalar yapının
 * kendisini değiştirir. Ekranın altındaki ipucu çubuğu o an hangi tuşun ne yaptığını gösterir; ezber gerekmez. Tuşlar Yapı
 * atölyesi ayarlarından değiştirilir.
 */
public final class BuildControls {
	/** Basılı tutulan ok tuşu: kısa bir beklemeden sonra kendini tekrarlar. */
	private static final long FIRST = 380, EVERY = 110;
	/** Sağ tık basılı tutulunca blok koyma aralığı (tik): yavaş, normal, hızlı. */
	private static final int[] HOLD = { 6, 4, 2 };
	private static int held;
	private static long repeatAt;
	/** Kolay yerleştirmede sağ tık basılı: tik sayacı. */
	private static boolean holding;
	private static int holdTicks;
	/** Yüksek çözünürlüklü tekerlekler bir çentikte birkaç küçük olay gönderir: tam çentik birikince bir kez döner. */
	private static double wheel;

	private BuildControls() {}

	private static boolean active() { return Workshop.site() != null && Workshop.working() < 0 && Workshop.ghost() != null; }

	private static BuildsModule keys() { return BuildsModule.get(); }

	/** Fare düğmesine basıldı (oyunda, ekran yokken); true: tıklama oyuna gitmez. */
	public static boolean click(int button) {
		holding = false;
		if (Workshop.working() >= 0) return false;
		Workshop.Site site = Workshop.site();
		if (site != null && site.ghost() != null && site.placing()) {
			if (button != Keys.MOUSE_LEFT) return false;
			if (site.carried()) {
				Workshop.drop();
				Platform.game().playChime(1.2f, 0.35f);
				return true;
			}
			if (Workshop.aimsAtGhost()) {
				Workshop.pickUp();
				return true;
			}
			return false;
		}
		if (site != null && site.editing()) {
			if (button == Keys.MOUSE_LEFT) return Workshop.editRemove();
			if (button == Keys.MOUSE_RIGHT) return Workshop.editPlace();
			if (button == Keys.MOUSE_MIDDLE) return Workshop.editCopy();
			return false;
		}
		if (button != Keys.MOUSE_RIGHT || !Workshop.easyPlace()) return false;
		// Basılı tutulursa durmadan koyar (oyuna giden tıklama yok: oyunun kendi tekrarı da yok).
		holding = PClientConfig.get().buildsHold;
		holdTicks = 0;
		return true;
	}

	/** Fare düğmesi bırakıldı (oyunda). */
	public static void release(int button) {
		if (button == Keys.MOUSE_RIGHT) holding = false;
	}

	/** Tekerlek (oyunda); true: eşya seçimi değişmez. Yalnızca yapı taşınırken döndürür. */
	public static boolean scroll(double amount) {
		if (!active() || !PClientConfig.get().buildsWheel || !Workshop.site().placing() || !Workshop.site().carried() || Platform.game().screenOpen()) {
			wheel = 0;
			return false;
		}
		wheel += amount;
		while (wheel >= 1) {
			wheel -= 1;
			Workshop.turnBack();
		}
		while (wheel <= -1) {
			wheel += 1;
			Workshop.turn();
		}
		return true;
	}

	/** Tuşa basıldı (oyunda, ekran yokken); true: tuş oyuna gitmez. */
	public static boolean key(int key) {
		BuildsModule k = keys();
		if (k == null || key == Keys.UNKNOWN || Workshop.working() >= 0) return false;
		if (BuildsModule.is(k.nextKey, key) && Workshop.sites().size() > 1) {
			Workshop.selectNext(1);
			Platform.game().actionBar(L.t("builds.selected", Workshop.site().name, Workshop.sites().indexOf(Workshop.site()) + 1, Workshop.sites().size()));
			return true;
		}
		if (!active()) return false;
		Workshop.Site site = Workshop.site();
		if (site.editing()) {
			if (BuildsModule.is(k.undoKey, key)) {
				if (!Workshop.undoEdit()) Platform.game().actionBar(L.t("builds.edit.nothing"));
				return true;
			}
			if (BuildsModule.is(k.confirmKey, key)) {
				Workshop.finishEdit();
				Platform.game().playChime(1.3f, 0.5f);
				Platform.game().actionBar(L.t("builds.edit.done", site.name));
				return true;
			}
			return false;
		}
		if (!site.placing()) return false;
		if (BuildsModule.is(k.confirmKey, key)) {
			confirm();
			return true;
		}
		if (!act(key)) return false;
		held = key;
		repeatAt = System.currentTimeMillis() + FIRST;
		return true;
	}

	private static boolean act(int key) {
		BuildsModule k = keys();
		if (BuildsModule.is(k.aheadKey, key)) Workshop.nudge(1, 0);
		else if (BuildsModule.is(k.backKey, key)) Workshop.nudge(-1, 0);
		else if (BuildsModule.is(k.leftKey, key)) Workshop.nudge(0, -1);
		else if (BuildsModule.is(k.rightKey, key)) Workshop.nudge(0, 1);
		else if (BuildsModule.is(k.raiseKey, key)) Workshop.lift(1);
		else if (BuildsModule.is(k.lowerKey, key)) Workshop.lift(-1);
		else if (BuildsModule.is(k.rotateKey, key)) Workshop.turn();
		else return false;
		return true;
	}

	/** Yer onaylandı: kendi dünyasında nasıl kurulacağı sorulur, başka yerde rehber başlar. */
	public static void confirm() {
		Workshop.drop();
		if (Workshop.ownWorld()) {
			Platform.screens().open(BuildSiteScreen.choosing());
			return;
		}
		Workshop.confirm();
		Platform.game().playChime(1.3f, 0.5f);
		Platform.game().actionBar(L.t("builds.guideStarted", key()));
	}

	/** Oyun tikinde: basılı tutulan tuşun ve sağ tıkın tekrarı. */
	public static void tick() {
		if (holding) {
			if (Platform.game().screenOpen() || Workshop.working() >= 0 || !PClientConfig.get().buildsHold) holding = false;
			else if (++holdTicks >= HOLD[Math.max(0, Math.min(2, PClientConfig.get().buildsSpeed))] && Workshop.easyPlaceAgain()) holdTicks = 0;
		}
		if (held == 0) return;
		if (!active() || Platform.game().screenOpen() || !Platform.game().isKeyDown(held)) {
			held = 0;
			return;
		}
		long now = System.currentTimeMillis();
		if (now < repeatAt) return;
		act(held);
		repeatAt = now + EVERY;
	}

	/** Sağ tık basılı tutularak yerleştiriliyor mu. */
	public static boolean holding() { return holding; }

	static String key() { return keys().openKey.display(); }

	private static String name(KeySetting k) { return k.get() == Keys.UNKNOWN ? "—" : k.display(); }

	// --- İpucu çubuğu ---

	/** Bir ipucu: tuşlar (ya da fare simgesi) ve ne yaptığı. mouse: "left", "right", "middle", "wheel" ya da null. */
	private static final class Chip {
		final String mouse, text;
		final String[] keys;

		Chip(String mouse, String text, String... keys) {
			this.mouse = mouse;
			this.text = text;
			this.keys = keys;
		}
	}

	/** HUD'un üstünde, oyuncu bir yapı yerleştirirken ya da düzenlerken. */
	public static void render(Gfx g) {
		if (!active() || Platform.game().screenOpen() || !PClientConfig.get().buildsHints) return;
		Workshop.Site site = Workshop.site();
		BuildsModule k = keys();
		List<Chip> chips = new ArrayList<>();
		String title;
		boolean warn = false, tip = false;
		if (site.editing()) {
			title = L.t("builds.hint.editing", site.name);
			chips.add(new Chip("left", L.t("builds.hint.remove")));
			chips.add(new Chip("right", L.t("builds.hint.add")));
			chips.add(new Chip("middle", L.t("builds.hint.copy")));
			chips.add(new Chip(null, L.t("builds.hint.undo"), name(k.undoKey)));
			chips.add(new Chip(null, L.t("builds.hint.finish"), name(k.confirmKey)));
		} else if (site.placing()) {
			if (site.carried()) {
				chips.add(new Chip("left", L.t("builds.hint.drop")));
				if (PClientConfig.get().buildsWheel) chips.add(new Chip("wheel", L.t("builds.hint.turn")));
				else chips.add(new Chip(null, L.t("builds.hint.turn"), name(k.rotateKey)));
			} else {
				chips.add(new Chip("left", L.t("builds.hint.grab")));
				chips.add(new Chip(null, L.t("builds.hint.nudge"), name(k.leftKey), name(k.aheadKey), name(k.backKey), name(k.rightKey)));
				chips.add(new Chip(null, L.t("builds.hint.turn"), name(k.rotateKey)));
			}
			chips.add(new Chip(null, L.t("builds.hint.lift"), name(k.raiseKey), name(k.lowerKey)));
			chips.add(new Chip(null, L.t("builds.hint.confirm"), name(k.confirmKey)));
			title = site.carried() ? L.t("builds.hint.carrying", site.name) : L.t("builds.hint.placed", site.name);
			int outside = Workshop.outside();
			if (outside > 0) {
				title = L.t("builds.outside", BuildsScreen.number(outside));
				warn = true;
			}
			tip = PClientConfig.get().buildsTips <= 3 && site.carried();
		} else return;
		chips.add(new Chip(null, L.t("builds.hint.menu"), key()));
		if (Workshop.sites().size() > 1 && k.nextKey.get() != Keys.UNKNOWN) chips.add(new Chip(null, L.t("builds.hint.next"), name(k.nextKey)));
		// Satırlar ekranın ortasında dar kalır (oyunun HUD'una binmesin): sığmayan ipucu alt satıra geçer.
		int gap = 10, max = Math.min(g.width() - 24, 330);
		List<int[]> rows = new ArrayList<>();
		int from = 0, w = 0;
		for (int i = 0; i < chips.size(); i++) {
			int cw = width(g, chips.get(i));
			if (i > from && w + gap + cw > max) {
				rows.add(new int[] { from, i });
				from = i;
				w = cw;
			} else w = i == from ? cw : w + gap + cw;
		}
		rows.add(new int[] { from, chips.size() });
		int bottom = g.height() - 86, rowH = 15, top = bottom - rows.size() * rowH - 5;
		String walk = L.t("builds.hint.walk");
		int titleY = top - 12 - (tip ? 10 : 0);
		int widest = 0;
		for (int[] r : rows) widest = Math.max(widest, rowWidth(g, chips, r[0], r[1], gap));
		int boxW = Math.max(widest, Math.max(g.fonts().width(title), tip ? g.fonts().width(walk) : 0)) + 16, x1 = (g.width() - boxW) / 2;
		g.fill(x1, titleY - 5, x1 + boxW, bottom, 0xD80B0C12);
		g.fill(x1, titleY - 5, x1 + 34, titleY - 4, site.editing() ? BuildsScreen.AMBER : Theme.accent());
		g.text(title, (g.width() - g.fonts().width(title)) / 2, titleY, warn ? BuildsScreen.AMBER : Theme.TEXT, true);
		if (tip) g.text(walk, (g.width() - g.fonts().width(walk)) / 2, titleY + 10, 0xFFA8ADB8, true);
		for (int r = 0; r < rows.size(); r++) {
			int[] at = rows.get(r);
			int x = (g.width() - rowWidth(g, chips, at[0], at[1], gap)) / 2, y = top + 3 + r * rowH;
			for (int i = at[0]; i < at[1]; i++) x = draw(g, chips.get(i), x, y) + gap;
		}
	}

	private static int rowWidth(Gfx g, List<Chip> chips, int from, int to, int gap) {
		int w = -gap;
		for (int i = from; i < to; i++) w += width(g, chips.get(i)) + gap;
		return Math.max(0, w);
	}

	private static int width(Gfx g, Chip c) {
		int w = c.mouse != null ? 9 : 0;
		for (String k : c.keys) w += cap(g, k) + 2;
		return w + 2 + g.fonts().width(c.text);
	}

	private static int cap(Gfx g, String k) { return Math.max(11, g.fonts().width(k) + 6); }

	private static int draw(Gfx g, Chip c, int x, int y) {
		if (c.mouse != null) {
			mouse(g, x, y, c.mouse);
			x += 9;
		}
		for (String k : c.keys) {
			int w = cap(g, k);
			g.fill(x, y, x + w, y + 11, 0xFF2A2D38);
			g.fill(x, y + 10, x + w, y + 11, 0xFF15161C);
			g.outline(x, y, w, 11, 0xFF4A4F60);
			g.text(k, x + (w - g.fonts().width(k)) / 2 + 1, y + 2, 0xFFFFFFFF, false);
			x += w + 2;
		}
		g.text(c.text, x + 2, y + 2, 0xFFD5D8E0, true);
		return x + 2 + g.fonts().width(c.text);
	}

	/** Küçük fare: basılacak düğme vurgulu. */
	static void mouse(Gfx g, int x, int y, String which) {
		int c = 0xFF8C92A3, on = Theme.accent();
		g.fill(x + 1, y, x + 6, y + 1, c);
		g.fill(x, y + 1, x + 1, y + 10, c);
		g.fill(x + 6, y + 1, x + 7, y + 10, c);
		g.fill(x + 1, y + 10, x + 6, y + 11, c);
		g.fill(x + 1, y + 4, x + 6, y + 5, c);
		g.fill(x + 3, y + 1, x + 4, y + 4, c);
		if (which.equals("left")) g.fill(x + 1, y + 1, x + 3, y + 4, on);
		else if (which.equals("right")) g.fill(x + 4, y + 1, x + 6, y + 4, on);
		else if (which.equals("wheel") || which.equals("middle")) g.fill(x + 3, y + 1, x + 4, y + 4, on);
	}
}
