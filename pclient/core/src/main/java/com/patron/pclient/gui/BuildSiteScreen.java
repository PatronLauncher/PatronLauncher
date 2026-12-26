package com.patron.pclient.gui;

import com.patron.pclient.L;
import com.patron.pclient.builds.Ghost;
import com.patron.pclient.builds.Materials;
import com.patron.pclient.builds.Progress;
import com.patron.pclient.builds.Workshop;
import com.patron.pclient.config.PClientConfig;
import com.patron.pclient.module.ModuleManager;
import com.patron.pclient.modules.BuildMaterialsModule;
import com.patron.pclient.modules.BuildsModule;
import com.patron.pclient.platform.Gfx;
import com.patron.pclient.platform.Keys;
import com.patron.pclient.platform.Platform;
import com.patron.pclient.platform.WorldPort;
import java.util.List;

/**
 * Dünyadaki yapının paneli (H): dünya arkada görünür, sağda düğmeler. Yapı oyunda taşınır (nişangahı izler); buradan döndürülür,
 * ince ayar yapılır, blokları değiştirilir, onaylanır. Onaylanınca aynı panel ilerleme, katman, malzeme ve yardımcıları gösterir.
 */
public final class BuildSiteScreen extends PcScreen {
	private static final int BOX = 0xE80B0C12, PANEL = 214;
	private static int step = 1;

	/** Yer onaylandı, nasıl kurulacağı soruluyor (yalnızca kendi dünyasında). */
	private boolean choosing;
	private String result;
	private boolean sliding;
	private double scroll, maxScroll;
	private int panelX1, listY1, listY2, sliderY1, sliderY2;
	/** Fare üstündeyken gösterilen yardımcı kartı ve yeri. */
	private String preview;
	private int previewY;

	public BuildSiteScreen() { super("title.builds", null); }

	/** Yer onaylanırken açılır: nasıl kurulacağı sorulur. */
	public static BuildSiteScreen choosing() {
		BuildSiteScreen s = new BuildSiteScreen();
		s.choosing = true;
		return s;
	}

	@Override protected String dock() { return null; }

	@Override public Background background() { return Background.NONE; }

	@Override public void onClose() {
		Workshop.save();
		Platform.screens().open(null);
		Platform.game().grabMouse();
	}

	private static String key() { return BuildControls.key(); }

	@Override protected void draw(Gfx g, int mx, int my) {
		panelX1 = width;
		preview = null;
		String r = Workshop.takeResult();
		if (r != null) result = r;
		if (Workshop.working() >= 0) working(g);
		else if (result != null) finished(g);
		else if (Workshop.site() == null) empty(g);
		else if (choosing) choose(g);
		else if (Workshop.site().editing()) editing(g);
		else if (Workshop.site().placing()) placing(g);
		else guide(g);
		if (preview != null) HelperPreview.card(g, preview, panelX1 - 196, Math.max(8, Math.min(height - 170, previewY)), 188);
	}

	private void box(Gfx g, int x1, int y1, int x2, int y2) {
		hit(x1, y1, x2, y2, () -> {});
		Theme.notched(g, x1, y1, x2, y2, 6, BOX);
		Theme.notchedOutline(g, x1, y1, x2, y2, 6, Theme.LINE_STRONG);
		g.fill(x1 + 6, y1, x1 + 40, y1 + 1, Theme.accent());
	}

	/** Sağdaki panel ve başlığı; içeriğin başladığı y döner. */
	private int panel(Gfx g, String subtitle) {
		final Workshop.Site site = Workshop.site();
		int x2 = width - 8, x1 = x2 - PANEL, l = x1 + 10, r = x2 - 10, y = 18;
		panelX1 = x1;
		box(g, x1, 8, x2, height - 8);
		g.text(Theme.ellipsize(site.name, r - l - 58), l, y, Theme.TEXT, false);
		if (iconButton(g, r - 16, y - 4, 16, "close", this::onClose)) tipNow(L.t("builds.walk", key()));
		if (iconButton(g, r - 34, y - 4, 16, "gear", () -> open(new BuildSettingsScreen(this)))) tip("settings", L.t("builds.settings"));
		if (Workshop.sites().size() < Workshop.MAX_SITES && iconButton(g, r - 52, y - 4, 16, "plus", () -> open(new BuildsScreen(null)))) tip("add", L.t("builds.addAnother"));
		y += 11;
		g.text(Theme.ellipsize(subtitle, r - l), l, y, Theme.MUTED, false);
		int count = Workshop.sites().size();
		if (count > 1) {
			// Birden çok yapı: seçili olan değiştirilir (dünyada bir yapıya bakıp H'ye basmak da onu seçer).
			y += 13;
			int at = Workshop.sites().indexOf(site) + 1;
			g.fill(l, y - 2, r, y + 14, 0x16FFFFFF);
			if (iconButton(g, l, y - 2, 16, "prev", () -> Workshop.selectNext(-1))) tip("prevSite", L.t("builds.prevSite"));
			if (iconButton(g, r - 16, y - 2, 16, "next", () -> Workshop.selectNext(1))) tip("nextSite", L.t("builds.nextSite"));
			Draw.centeredText(g, L.t("builds.siteOf", at, count), (l + r) / 2, y + 2, Theme.MUTED, false);
			if (hover(l + 18, y - 2, r - 18, y + 14)) tip("sites", L.t("builds.sitesTip", key()));
			y += 4;
		}
		return y + 14;
	}

	// --- Dünyada düzenleme ---

	private String exported;

	private void editing(Gfx g) {
		final Workshop.Site site = Workshop.site();
		final Ghost ghost = Workshop.ghost();
		int y = panel(g, L.t("builds.size", ghost.build.sx, ghost.build.sz, ghost.build.sy) + "  ·  " + L.t("builds.blocks", BuildsScreen.number(ghost.build.count()))), l = panelX1 + 10, r = width - 18;
		BuildsModule k = BuildsModule.get();
		for (String line : font().split(L.t("builds.editText", k.undoKey.display(), k.confirmKey.display()), r - l)) {
			g.text(line, l, y, Theme.MUTED, false);
			y += 10;
		}
		com.patron.pclient.builds.BlockDef brush = Workshop.brush();
		if (brush != null) {
			y += 4;
			com.patron.pclient.platform.ItemInfo i = Materials.info(brush);
			if (i != null && !i.empty) g.item(i.stack, l, y - 3);
			g.text(Theme.ellipsize(L.t("builds.edit.brush", i == null || i.empty ? brush.name.replace('_', ' ') : i.name), r - l - 20), l + 20, y + 2, Theme.TEXT, false);
			y += 16;
		}
		y = section(g, "builds.editTools", l, y + 6, r);
		int half = (l + r) / 2;
		if (button(g, l, y, half - 2, y + 20, L.t("builds.editUndo"), Style.SECONDARY, site.canUndoEdit() ? Workshop::undoEdit : null)) tip("editUndo", L.t("builds.editUndoTip", k.undoKey.display()));
		if (button(g, half + 2, y, r, y + 20, L.t("builds.capture"), Style.SECONDARY,
			() -> askConfirm("refresh", L.t("builds.captureTitle"), L.t("builds.captureText"), L.t("builds.capture"), Workshop::capture))) tip("capture", L.t("builds.captureTip"));
		y += 24;
		if (button(g, l, y, half - 2, y + 20, L.t("builds.export"), Style.SECONDARY, () -> {
			String file = Workshop.export();
			exported = file == null ? L.t("builds.exportFailed") : L.t("builds.exported", file);
		})) tip("export", L.t("builds.exportTip"));
		if (button(g, half + 2, y, r, y + 20, L.t("builds.revert"), Style.SECONDARY, site.modified()
			? () -> askConfirm("undo", L.t("builds.revertTitle"), L.t("builds.revertText"), L.t("builds.revert"), Workshop::revertEdits) : null)) tip("revert", L.t("builds.revertTip"));
		y += 24;
		if (exported != null) for (String line : font().split(exported, r - l)) {
			g.text(line, l, y, BuildsScreen.GREEN, false);
			y += 10;
		}
		int foot = height - 18 - 22;
		button(g, l, foot, r, foot + 22, L.up("builds.finishEdit"), Style.PRIMARY, () -> {
			Workshop.finishEdit();
			exported = null;
			Platform.game().playChime(1.3f, 0.5f);
		});
	}

	/** Bölüm başlığı. */
	private int section(Gfx g, String title, int l, int y, int r) {
		g.fill(l, y, r, y + 1, Theme.LINE);
		Theme.spaced(g, L.up(title), l, y + 6, Theme.FAINT, 1);
		return y + 18;
	}

	// --- Yerleştirme ---

	private void placing(Gfx g) {
		final Ghost ghost = Workshop.ghost();
		int outside = Workshop.outside();
		String size = outside > 0 ? L.t("builds.outside", BuildsScreen.number(outside))
			: L.t("builds.size", ghost.build.sx, ghost.build.sz, ghost.build.sy) + "  ·  " + L.t("builds.blocks", BuildsScreen.number(ghost.build.count()));
		int y = panel(g, size), l = panelX1 + 10, r = width - 18;
		// Taşıma: en kolay yol; yanında ne olacağını gösteren kart.
		boolean carryHov = button(g, l, y, r, y + 24, L.up("builds.carry"), Style.PRIMARY, () -> {
			Workshop.pickUp();
			onClose();
		});
		if (carryHov) showPreview(HelperPreview.CARRY, y);
		y += 28;
		for (String line : font().split(L.t("builds.carryText"), r - l)) {
			g.text(line, l, y, Theme.MUTED, false);
			y += 10;
		}
		y = section(g, "builds.adjust", l, y + 6, r);
		int half = (l + r) / 2;
		button(g, l, y, half - 2, y + 20, L.t("builds.turn"), Style.SECONDARY, Workshop::turn);
		button(g, half + 2, y, r, y + 20, L.t("builds.mirror"), Workshop.mirrored() ? Style.PRIMARY : Style.SECONDARY, Workshop::mirror);
		y += 26;
		// Oklar bakışa göre kaydırır; yükselt/alçalt sağda. Adım altta, kendi satırında.
		int s = 22, x = l;
		x = arrow(g, x, y, s, "left", "builds.left", () -> nudge(0, -1, 0));
		x = arrow(g, x, y, s, "up", "builds.away", () -> nudge(1, 0, 0));
		x = arrow(g, x, y, s, "down", "builds.closer", () -> nudge(-1, 0, 0));
		arrow(g, x, y, s, "right", "builds.right", () -> nudge(0, 1, 0));
		arrow(g, r - 2 * s - 2, y, s, "raise", "builds.raise", () -> nudge(0, 0, 1));
		arrow(g, r - s, y, s, "lower", "builds.lower", () -> nudge(0, 0, -1));
		y += s + 5;
		g.text(L.t("builds.step"), l, y + 4, Theme.MUTED, false);
		if (hover(l, y, r, y + 16)) tip("step", L.t("builds.stepTip"));
		segmented(g, r - 96, y, r, y + 16, "build-step", new String[] { "1", "5", "10" }, step == 1 ? 0 : step == 5 ? 1 : 2, i -> step = i == 0 ? 1 : i == 1 ? 5 : 10);
		y += 22;
		for (String line : font().split(L.t("builds.keysText"), r - l)) {
			g.text(line, l, y, Theme.FAINT, false);
			y += 10;
		}
		y = section(g, "builds.editTitle", l, y + 4, r);
		int mid = (l + r) / 2;
		button(g, l, y, mid - 2, y + 20, L.t("builds.edit"), Style.SECONDARY, () -> open(new BuildEditScreen(this)));
		if (button(g, mid + 2, y, r, y + 20, L.t("builds.editWorld"), Style.SECONDARY, this::editInWorld)) showPreview(HelperPreview.EDIT, y);
		y += 24;
		if (!Workshop.site().swaps().isEmpty()) g.text(L.t("builds.edited", Workshop.site().swaps().size()), l, y, BuildsScreen.AMBER, false);
		int foot = height - 18 - 22;
		button(g, l, foot, l + 70, foot + 22, L.t("builds.cancel"), Style.GHOST, () -> {
			if (!Workshop.cancel()) onClose();
		});
		button(g, l + 76, foot, r, foot + 22, L.up("builds.confirm"), Style.PRIMARY, this::confirm);
	}

	/** Yapı dünyada düzenlenir: panel kapanır, tıklamalar yapının kendisini değiştirir. */
	private void editInWorld() {
		Workshop.startEdit();
		onClose();
	}

	private void showPreview(String kind, int y) {
		preview = kind;
		previewY = y - 20;
	}

	private int arrow(Gfx g, int x, int y, int size, String icon, String tip, Runnable action) {
		if (iconButton(g, x, y, size, icon, action)) tip(tip, L.t(tip));
		return x + size + 2;
	}

	/** Bakışa göre: ileri, sağa, yukarı (seçili adımla). */
	private static void nudge(int ahead, int right, int up) {
		// Panelden ince ayar: taşınan yapı önce yerine bırakılır, düğmeler onu kaydırır.
		Workshop.drop();
		for (int i = 0; i < step; i++) {
			if (up != 0) Workshop.lift(up);
			else Workshop.nudge(ahead, right);
		}
	}

	private void confirm() {
		if (Workshop.ownWorld()) choosing = true;
		else {
			Workshop.confirm();
			Platform.game().playChime(1.3f, 0.5f);
		}
	}

	// --- Nasıl kurulacak ---

	private void choose(Gfx g) {
		int w = Math.min(width - 16, 400), x1 = (width - w) / 2, x2 = x1 + w, y2 = height - 10, y1 = y2 - 104, mid = width / 2;
		boolean blocked = Workshop.onPlayer();
		box(g, x1, y1, x2, y2);
		Draw.centeredText(g, L.t("builds.how"), mid, y1 + 10, Theme.TEXT, false);
		choice(g, x1 + 10, y1 + 26, mid - 4, y1 + 74, "wand", L.up("builds.instant"), L.t(blocked ? "builds.standInside" : "builds.instantText"), blocked ? null : this::build, true);
		choice(g, mid + 4, y1 + 26, x2 - 10, y1 + 74, "layers", L.up("builds.myself"), L.t("builds.myselfText"), () -> {
			choosing = false;
			Workshop.confirm();
		}, false);
		button(g, x1 + 10, y2 - 24, x1 + 90, y2 - 6, L.t("common.back"), Style.GHOST, () -> choosing = false);
	}

	private void build() {
		choosing = false;
		Workshop.build();
	}

	private void choice(Gfx g, int x1, int y1, int x2, int y2, String icon, String title, String text, Runnable action, boolean primary) {
		boolean hov = action != null && hit(x1, y1, x2, y2, action);
		int accent = primary ? Theme.accent() : Theme.LINE_STRONG;
		Theme.notched(g, x1, y1, x2, y2, 4, hov ? Theme.withAlpha(primary ? accent : 0xFFFFFFFF, primary ? 0x50 : 0x22) : primary && action != null ? Theme.withAlpha(accent, 0x28) : 0x12FFFFFF);
		Theme.notchedOutline(g, x1, y1, x2, y2, 4, action == null ? Theme.LINE : accent);
		PixelIcons.drawCentered(g, icon, x1 + 15, y1 + 13, 1, action == null ? Theme.FAINT : Theme.TEXT);
		g.text(Theme.ellipsize(title, x2 - x1 - 36), x1 + 27, y1 + 9, action == null ? Theme.MUTED : Theme.TEXT, false);
		int y = y1 + 23;
		for (String l : font().split(text, (int) ((x2 - x1 - 18) / 0.85f))) {
			Theme.scaledText(g, l, x1 + 9, y, 0.85f, action == null ? BuildsScreen.AMBER : Theme.MUTED, false);
			y += 9;
		}
	}

	private void working(Gfx g) {
		int w = Math.min(width - 16, 300), x1 = (width - w) / 2, x2 = x1 + w, y2 = height - 10, y1 = y2 - 44;
		float part = Workshop.working();
		box(g, x1, y1, x2, y2);
		Draw.centeredText(g, L.t(Workshop.undoing() ? "builds.undoing" : "builds.building", Math.round(part * 100)), width / 2, y1 + 11, Theme.TEXT, false);
		bar(g, x1 + 12, y1 + 28, x2 - 12, part, Theme.accent());
	}

	private static void bar(Gfx g, int x1, int y, int x2, float part, int color) {
		g.fill(x1, y, x2, y + 4, Theme.OFF_HOVER);
		g.fill(x1, y, x1 + Math.round((x2 - x1) * Math.max(0, Math.min(1, part))), y + 4, color);
	}

	private void finished(Gfx g) {
		int w = Math.min(width - 16, 320), x1 = (width - w) / 2, x2 = x1 + w, y2 = height - 10, y1 = y2 - 58;
		boolean failed = result.equals("failed"), undo = Workshop.undoable() != null && !result.equals("undone");
		box(g, x1, y1, x2, y2);
		PixelIcons.drawCentered(g, failed ? "close" : "check", x1 + 18, y1 + 15, 1, failed ? BuildsScreen.RED : BuildsScreen.GREEN);
		g.text(Theme.ellipsize(L.t("builds.result." + result), w - 40), x1 + 30, y1 + 11, Theme.TEXT, false);
		if (undo) button(g, x1 + 10, y2 - 28, x1 + 130, y2 - 8, L.t("builds.undo"), Style.SECONDARY, () -> {
			result = null;
			Workshop.undo();
		});
		button(g, x2 - 110, y2 - 28, x2 - 10, y2 - 8, L.up("builds.ok"), Style.PRIMARY, () -> {
			result = null;
			if (Workshop.site() == null) onClose();
		});
	}

	private void empty(Gfx g) {
		int w = 240, x1 = (width - w) / 2, y2 = height - 10, y1 = y2 - 54;
		box(g, x1, y1, x1 + w, y2);
		Draw.centeredText(g, L.t("builds.nothing"), width / 2, y1 + 11, Theme.MUTED, false);
		button(g, x1 + 10, y2 - 28, x1 + w / 2 - 3, y2 - 8, L.t("common.close"), Style.GHOST, this::onClose);
		button(g, x1 + w / 2 + 3, y2 - 28, x1 + w - 10, y2 - 8, L.t("builds.choose"), Style.PRIMARY, () -> open(new BuildsScreen(null)));
	}

	// --- Kendisi kurarken ---

	private void guide(Gfx g) {
		final Workshop.Site site = Workshop.site();
		final Ghost ghost = Workshop.ghost();
		final Progress p = ghost.progress();
		float part = p.total() == 0 ? 0 : p.finished() / (float) p.total();
		int y = panel(g, L.t("builds.progress", BuildsScreen.number(p.finished()), BuildsScreen.number(p.total()))), l = panelX1 + 10, r = width - 18;
		bar(g, l, y - 2, r - 30, part, BuildsScreen.GREEN);
		String percent = (int) (part * 100) + "%";
		g.text(percent, r - font().width(percent), y - 5, Theme.TEXT, false);
		y += 8;
		if (p.wrong() + p.extra() > 0) y = mark(g, l, y, 0xFFFF3040, L.t("builds.wrongCount", BuildsScreen.number(p.wrong() + p.extra())));
		if (p.turned() > 0) y = mark(g, l, y, 0xFFFF9A1F, L.t("builds.turnedCount", BuildsScreen.number(p.turned())));
		y = layers(g, site, ghost, p, l, y + 2, r);
		// Alt kısım: ekranda gösterilenler, yardımcılar ve düğmeler; malzeme listesi aradaki yeri doldurur.
		boolean own = Workshop.ownWorld();
		int foot = height - 18 - 20 - (own ? 24 : 0) - 24, helpers = foot - 6 - 18 - 4 * 16;
		materials(g, l, y + 4, r, helpers - 4);
		y = section(g, "builds.helpers", l, helpers, r);
		y = row(g, l, y, r, L.t("builds.showProgress"), ModuleManager.get(BuildsModule.class).isEnabled(), () -> flip(BuildsModule.class), null);
		y = row(g, l, y, r, L.t("builds.showMaterials"), ModuleManager.get(BuildMaterialsModule.class).isEnabled(), () -> flip(BuildMaterialsModule.class), null);
		y = row(g, l, y, r, L.t("builds.easyPlace"), PClientConfig.get().buildsEasyPlace, () -> {
			PClientConfig.get().buildsEasyPlace = !PClientConfig.get().buildsEasyPlace;
			PClientConfig.save();
		}, HelperPreview.EASY);
		row(g, l, y, r, L.t("builds.outlines"), PClientConfig.get().buildsOutlines, () -> {
			PClientConfig.get().buildsOutlines = !PClientConfig.get().buildsOutlines;
			PClientConfig.save();
		}, HelperPreview.LINES);
		if (own) {
			boolean blocked = Workshop.onPlayer();
			if (button(g, l, foot, r, foot + 20, L.up("builds.instant"), blocked ? Style.SECONDARY : Style.PRIMARY, blocked ? null : this::build) || blocked && hover(l, foot, r, foot + 20))
				tip("instant", L.t(blocked ? "builds.standInside" : "builds.instantText"));
			foot += 24;
		}
		if (button(g, l, foot, r, foot + 20, L.t("builds.editWorld"), Style.SECONDARY, this::editInWorld)) showPreview(HelperPreview.EDIT, foot - 60);
		foot += 24;
		// Taşı, blokları değiştir ve kaldır (çöp kutusu, sorarak) tek satırda: malzeme listesine yer kalır.
		int bin = r - 20, half = (l + bin - 4) / 2;
		// Kurulmaya başlanmış yapı yerinde kalır: panel yer/yön düğmelerine geçer, nişangaha bağlanmaz.
		button(g, l, foot, half - 2, foot + 20, L.t("builds.move"), Style.SECONDARY, Workshop::replace);
		button(g, half + 2, foot, bin - 4, foot + 20, L.t("builds.edit"), Style.SECONDARY, () -> open(new BuildEditScreen(this)));
		if (iconButton(g, bin, foot, 20, "trash", () -> askConfirm("trash", L.t("builds.removeTitle"), L.t("builds.removeText"), L.t("builds.remove"), () -> {
			Workshop.remove();
			onClose();
		}))) tip("remove", L.t("builds.remove"));
	}

	private static void flip(Class<? extends com.patron.pclient.module.Module> type) {
		com.patron.pclient.module.Module m = ModuleManager.get(type);
		m.setEnabled(!m.isEnabled());
		PClientConfig.save();
	}

	/** Açıklamalı aç/kapat satırı; kind: üstüne gelince gösterilen canlı resim. */
	private int row(Gfx g, int l, int y, int r, String label, boolean on, Runnable flip, String kind) {
		int textRoom = r - l - 30 - (kind != null ? 12 : 0);
		g.text(Theme.ellipsize(label, textRoom), l, y + 2, Theme.TEXT, false);
		if (kind != null) {
			int qx = l + Math.min(font().width(label), textRoom) + 4;
			PixelIcons.draw(g, "help", qx, y + 2, 1, Theme.FAINT);
			if (hover(l, y - 2, r - 28, y + 13)) showPreview(kind, y);
		}
		toggleSwitch(g, r - 24, y, on, flip);
		return y + 16;
	}

	private int mark(Gfx g, int x, int y, int color, String text) {
		g.fill(x, y, x + 7, y + 7, color);
		g.text(text, x + 12, y, Theme.MUTED, false);
		return y + 12;
	}

	private int layers(Gfx g, Workshop.Site site, Ghost ghost, Progress p, int l, int y, int r) {
		y = section(g, "builds.layers", l, y, r);
		g.text(L.t("builds.byLayer"), l, y + 2, Theme.TEXT, false);
		toggleSwitch(g, r - 24, y, !site.whole(), () -> Workshop.whole(!site.whole()));
		y += 18;
		sliderY1 = sliderY2 = -1;
		if (site.whole()) return y;
		int at = site.layer(), size = ghost.build.sy;
		iconButton(g, l, y, 16, "minus", () -> Workshop.layer(at - 1));
		iconButton(g, r - 16, y, 16, "plus", () -> Workshop.layer(at + 1));
		int from = l + 22, to = r - 22, x = from + (size < 2 ? 0 : (to - from - 4) * at / (size - 1));
		sliderY1 = y;
		sliderY2 = y + 16;
		g.fill(from, y + 7, to, y + 9, Theme.OFF_HOVER);
		g.fill(from, y + 7, x, y + 9, Theme.accent());
		g.fill(x, y + 3, x + 4, y + 13, Theme.TEXT);
		hit(from, y, to, y + 16, () -> slide(mouseX));
		y += 20;
		int left = p.left(at);
		g.text(L.t("builds.layer", at + 1, size), l, y, Theme.TEXT, false);
		String rest = left == 0 ? L.t("builds.layerDone") : L.t("builds.layerLeft", BuildsScreen.number(left));
		g.text(rest, r - font().width(rest), y, left == 0 ? BuildsScreen.GREEN : Theme.MUTED, false);
		y += 14;
		g.text(Theme.ellipsize(L.t("builds.auto"), r - l - 30), l, y + 2, Theme.MUTED, false);
		toggleSwitch(g, r - 24, y, site.auto(), () -> Workshop.auto(!site.auto()));
		return y + 18;
	}

	private void slide(double x) {
		int from = panelX1 + 10 + 22, to = width - 18 - 22;
		sliding = true;
		Workshop.layer((int) Math.round((x - from - 2) / Math.max(1, to - from - 4) * (Workshop.ghost().build.sy - 1)));
	}

	private void materials(Gfx g, int x1, int y1, int x2, int y2) {
		listY1 = listY2 = -1;
		if (y2 - y1 < 40) return;
		List<Materials.Line> all = Workshop.materials();
		Theme.spaced(g, L.up("builds.remaining"), x1, y1, Theme.FAINT, 1);
		if (hover(x1, y1 - 2, x2, y1 + 10)) tip("have", L.t("builds.remainingTip"));
		listY1 = y1 + 12;
		listY2 = y2;
		int rows = 0;
		for (Materials.Line m : all) if (m.left > 0) rows++;
		maxScroll = Math.max(0, rows * 17 - (y2 - listY1));
		scroll = Math.max(0, Math.min(maxScroll, scroll));
		WorldPort port = Platform.world();
		g.scissor(x1, listY1, x2, y2);
		int y = listY1 - (int) scroll;
		for (Materials.Line m : all) {
			if (m.left <= 0) continue;
			if (y + 17 > listY1 && y < y2) {
				int have = m.info() == null ? 0 : port.carried(m.info().stack);
				BuildScreen.material(g, m, x1, y, x2, have + " / " + BuildsScreen.number(m.left), have >= m.left ? BuildsScreen.GREEN : have > 0 ? BuildsScreen.AMBER : Theme.TEXT);
			}
			y += 17;
		}
		g.endScissor();
		if (rows == 0) g.text(L.t("builds.allDone"), x1, listY1 + 4, BuildsScreen.GREEN, false);
		BuildScreen.scrollbar(g, x2, listY1, y2, rows * 17, scroll, maxScroll);
	}

	// --- Girdi ---

	private boolean movable() { return !choosing && result == null && Workshop.working() < 0 && Workshop.site() != null && Workshop.site().placing(); }

	@Override public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
		if (!sliding) return false;
		slide(x);
		return true;
	}

	@Override public boolean mouseReleased(double x, double y, int button) {
		sliding = false;
		return super.mouseReleased(x, y, button);
	}

	@Override public boolean mouseScrolled(double x, double y, double h, double v) {
		if (x >= panelX1 && Workshop.site() != null && !Workshop.site().placing()) {
			if (listY1 >= 0 && y >= listY1 && y < listY2) scroll = Math.max(0, Math.min(maxScroll, scroll - v * 34));
			else if (sliderY1 >= 0 && y >= sliderY1 && y < sliderY2) Workshop.layer(Workshop.site().layer() + (v > 0 ? 1 : -1));
		}
		return true;
	}

	@Override public boolean keyPressed(int key, int scancode, int mods) {
		if (key == Keys.ESCAPE && choosing && !overlayOpen()) {
			choosing = false;
			return true;
		}
		BuildsModule k = BuildsModule.get();
		if (key == k.openKey.get() && !overlayOpen()) {
			onClose();
			return true;
		}
		if (movable() && !overlayOpen()) {
			if (BuildsModule.is(k.aheadKey, key)) nudge(1, 0, 0);
			else if (BuildsModule.is(k.backKey, key)) nudge(-1, 0, 0);
			else if (BuildsModule.is(k.leftKey, key)) nudge(0, -1, 0);
			else if (BuildsModule.is(k.rightKey, key)) nudge(0, 1, 0);
			else if (BuildsModule.is(k.raiseKey, key)) nudge(0, 0, 1);
			else if (BuildsModule.is(k.lowerKey, key)) nudge(0, 0, -1);
			else if (BuildsModule.is(k.rotateKey, key)) Workshop.turn();
			else if (BuildsModule.is(k.confirmKey, key)) confirm();
			else return super.keyPressed(key, scancode, mods);
			return true;
		}
		if (!overlayOpen() && Workshop.site() != null && Workshop.site().editing() && BuildsModule.is(k.undoKey, key)) {
			Workshop.undoEdit();
			return true;
		}
		return super.keyPressed(key, scancode, mods);
	}
}
