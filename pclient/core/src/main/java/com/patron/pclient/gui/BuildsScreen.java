package com.patron.pclient.gui;

import com.patron.pclient.L;
import com.patron.pclient.builds.Catalog;
import com.patron.pclient.builds.Workshop;
import com.patron.pclient.platform.Async;
import com.patron.pclient.platform.Gfx;
import com.patron.pclient.platform.Platform;
import com.patron.pclient.platform.ScreenRef;
import com.patron.pclient.platform.Texture;
import com.patron.pclient.util.Strings;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Yapı atölyesinin kataloğu: hazır yapılar kategorilere göre, oyuncunun kendi dosyaları ayrı sekmede. Karta basınca yapı incelenir. */
public final class BuildsScreen extends PcScreen {
	private static final int GAP = 8, CARD_MIN = 122;
	static final int GREEN = 0xFF3DDC84, AMBER = 0xFFFFB454, RED = 0xFFFF6B6B;

	private static boolean mine, exact;
	private static String category = "";
	private static double scroll;

	private final PcTextField search = new PcTextField(40, L.t("builds.search")).clearOnEscape();
	private List<String> files;
	private double target = scroll, maxScroll;
	private int gridX1, gridX2, gridY1, gridY2;
	private String note;
	private long noteAt;

	public BuildsScreen(ScreenRef parent) {
		super("title.builds", parent);
		search.onChange(v -> scroll = target = 0);
		Catalog.load();
		refresh();
	}

	@Override protected String dock() { return "schematics"; }

	private void refresh() {
		Async.io(Workshop::files).whenComplete((list, failure) -> Platform.game().execute(() -> {
			if (failure != null) Platform.log().warn("Yapı klasörü okunamadı", failure);
			files = list == null ? new ArrayList<String>() : list;
		}));
	}

	private void show(boolean own, String cat) {
		mine = own;
		category = cat;
		scroll = target = 0;
	}

	private List<Catalog.Entry> entries() {
		String q = Strings.strip(search.value()).toLowerCase(Locale.ROOT);
		List<Catalog.Entry> out = new ArrayList<>();
		for (Catalog.Entry e : Catalog.entries()) {
			if (!category.isEmpty() && !category.equals(e.category) || exact && e.fit() < 100) continue;
			if (q.isEmpty() || (e.name + " " + e.author + " " + e.pack + " " + L.t("builds.cat." + e.category)).toLowerCase(Locale.ROOT).contains(q)) out.add(e);
		}
		return out;
	}

	/** Sürüm uyumunun rengi: tam yeşil, küçük uyarlama sarı, yapının görünüşü değişecekse kırmızı. */
	static int color(int fit) { return fit >= 100 ? GREEN : fit >= 75 ? AMBER : RED; }

	static String fitText(int fit) { return fit >= 100 ? L.t("builds.fitFull") : L.t("builds.fitPart", fit); }

	// --- Çizim ---

	@Override protected void draw(Gfx g, int mx, int my) {
		String done = Workshop.takeResult();
		if (done != null) say(L.t("builds.result." + done));
		int x1 = width < 560 ? 8 : 14, y1 = 12, x2 = width - x1, y2 = height - 44, side = x1 + 148;
		panel(g, x1, y1, x2, y2);
		sidebar(g, x1 + 10, y1 + 12, side, y2 - 10);
		g.fill(side + 5, y1 + 10, side + 6, y2 - 10, Theme.LINE);
		int left = side + 14, right = x2 - 12, top = y1 + 12;
		textField(g, left, top, Math.min(left + 220, right - 24), top + 18, search, 14, "search");
		if (iconButton(g, right - 18, top, 18, parent != null ? "back" : "close", this::onClose)) tipNow(L.t(parent != null ? "common.back" : "common.close"));
		top = banner(g, left, top + 24, right);
		gridX1 = left;
		gridX2 = right;
		gridY1 = top;
		gridY2 = y2 - 8;
		if (mine) files(g);
		else catalog(g);
		if (note == null) return;
		if (System.nanoTime() - noteAt > 4_000_000_000L) {
			note = null;
			return;
		}
		int w = font().width(note) + 18, cx = (left + right) / 2;
		Theme.notched(g, cx - w / 2, y2 - 30, cx + w / 2, y2 - 12, 3, 0xF4101219);
		Theme.notchedOutline(g, cx - w / 2, y2 - 30, cx + w / 2, y2 - 12, 3, Theme.accent());
		Draw.centeredText(g, note, cx, y2 - 25, Theme.TEXT, false);
	}

	private void say(String text) {
		note = text;
		noteAt = System.nanoTime();
	}

	private void sidebar(Gfx g, int x1, int y, int x2, int y2) {
		PixelIcons.draw(g, "house", x1, y, 1, Theme.accent());
		Theme.spaced(g, Theme.ellipsize(L.up("module.schematics.name"), x2 - x1 - 34), x1 + 14, y + 1, Theme.TEXT, 1);
		y += 18;
		int total = Catalog.entries().size(), rows = 2;
		for (int n : Catalog.categories().values()) if (n > 0) rows++;
		// Alçak pencerede satırlar sıkışır ki son kategoriler de görünsün.
		int rowH = Math.max(11, Math.min(16, (y2 - 32 - y) / rows));
		row(g, x1, y, x2, rowH - 1, L.t("builds.all"), total, !mine && category.isEmpty(), () -> show(false, ""));
		y += rowH;
		for (final Map.Entry<String, Integer> c : Catalog.categories().entrySet()) {
			if (c.getValue() == 0 || y > y2 - 32 - 2 * rowH) continue;
			row(g, x1, y, x2, rowH - 1, L.t("builds.cat." + c.getKey()), c.getValue(), !mine && category.equals(c.getKey()), () -> show(false, c.getKey()));
			y += rowH;
		}
		g.fill(x1, y + 3, x2, y + 4, Theme.LINE);
		y += 8;
		row(g, x1, y, x2, rowH - 1, L.t("builds.mine"), files == null ? 0 : files.size(), mine, () -> show(true, ""));
		// Sürüme tam uymayan yapılar da kurulur; bu yalnızca bir süzgeçtir.
		if (!mine) {
			toggleSwitch(g, x1 + 2, y2 - 18, exact, () -> {
				exact = !exact;
				scroll = target = 0;
			});
			int ty = y2 - 21;
			for (String l : font().split(L.t("builds.exact", Platform.game().minecraftVersion()), x2 - x1 - 34)) {
				g.text(l, x1 + 32, ty, exact ? Theme.TEXT : Theme.MUTED, false);
				ty += 10;
			}
		}
	}

	private void row(Gfx g, int x1, int y, int x2, int h, String label, int count, boolean on, Runnable action) {
		boolean hov = hit(x1, y, x2, y + h, action);
		if (on || hov) Theme.notched(g, x1, y, x2, y + h, 3, on ? Theme.withAlpha(Theme.accent(), 0x34) : 0x14FFFFFF);
		if (on) g.fill(x1, y + 3, x1 + 2, y + h - 3, Theme.accent());
		String n = Integer.toString(count);
		g.text(Theme.ellipsize(label, x2 - x1 - 16 - font().width(n)), x1 + 6, y + (h - 7) / 2, on || hov ? Theme.TEXT : Theme.MUTED, false);
		g.text(n, x2 - 5 - font().width(n), y + (h - 7) / 2, Theme.FAINT, false);
	}

	/** Dünyada duran yapı ve geri alınabilecek kurulum için şerit; altındaki ilk boş satırı verir. */
	private int banner(Gfx g, int x1, int y, int x2) {
		final Workshop.Site site = Workshop.site();
		String undo = Workshop.ownWorld() ? Workshop.undoable() : null;
		if (site == null && undo == null && Workshop.working() < 0) return y;
		Theme.notched(g, x1, y, x2, y + 22, 3, Theme.withAlpha(Theme.accent(), 0x1C));
		Theme.notchedOutline(g, x1, y, x2, y + 22, 3, Theme.withAlpha(Theme.accent(), 0x70));
		int right = x2 - 3;
		if (Workshop.working() >= 0) {
			String text = L.t(Workshop.undoing() ? "builds.undoing" : "builds.building", Math.round(Workshop.working() * 100));
			g.text(text, x1 + 8, y + 7, Theme.TEXT, false);
			int from = x1 + font().width(text) + 18;
			g.fill(from, y + 10, right - 6, y + 12, Theme.OFF_HOVER);
			g.fill(from, y + 10, from + (int) ((right - 6 - from) * Workshop.working()), y + 12, Theme.accent());
		} else if (site != null) {
			right = small(g, right, y, L.t("builds.remove"), Style.GHOST, Workshop::remove);
			right = small(g, right, y, L.t("builds.continue"), Style.PRIMARY, () -> open(new BuildSiteScreen()));
			g.text(Theme.ellipsize(L.t("builds.standing", site.name), right - x1 - 14), x1 + 8, y + 7, Theme.TEXT, false);
		} else {
			right = small(g, right, y, L.t("builds.undo"), Style.SECONDARY, () -> askUndo(undo));
			g.text(Theme.ellipsize(L.t("builds.last", undo), right - x1 - 14), x1 + 8, y + 7, Theme.MUTED, false);
		}
		return y + 28;
	}

	private void askUndo(String name) { askConfirm("undo", L.t("builds.undoTitle"), L.t("builds.undoText", name), L.t("builds.undo"), Workshop::undo); }

	private int small(Gfx g, int right, int y, String label, Style style, Runnable action) {
		int w = font().width(label) + 16;
		button(g, right - w, y + 3, right, y + 19, label, style, action);
		return right - w - 4;
	}

	private void catalog(Gfx g) {
		Catalog.State state = Catalog.state();
		if (state != Catalog.State.READY) {
			boolean failed = state == Catalog.State.FAILED;
			message(g, failed ? "cloud" : "hourglass", L.t(failed ? "builds.offline" : "builds.loading"), L.t(failed ? "builds.offlineText" : "builds.loadingText"),
				failed ? L.up("builds.retry") : null, Catalog::load);
			return;
		}
		final List<Catalog.Entry> list = entries();
		if (list.isEmpty()) {
			message(g, "search", L.t("builds.none"), L.t(exact ? "builds.noneExact" : "builds.noneText"), null, null);
			return;
		}
		grid(g, list.size(), (i, x1, y1, x2, y2) -> {
			final Catalog.Entry e = list.get(i);
			card(g, x1, y1, x2, y2, BuildPictures.of(e), e.name, L.t("builds.size", e.w, e.l, e.h) + "  ·  " + number(e.blocks), e.fit(), () -> open(new BuildScreen(e, this)));
		});
	}

	private void files(Gfx g) {
		button(g, gridX1, gridY1, gridX1 + 110, gridY1 + 18, L.t("builds.openFolder"), Style.SECONDARY, () -> Platform.game().openPath(Workshop.folder()));
		button(g, gridX1 + 114, gridY1, gridX1 + 184, gridY1 + 18, L.t("builds.reload"), Style.GHOST, () -> {
			BuildPictures.forgetFiles();
			refresh();
		});
		g.text(Theme.ellipsize(L.t("builds.formats"), gridX2 - gridX1 - 194), gridX1 + 194, gridY1 + 5, Theme.FAINT, false);
		gridY1 += 26;
		String q = Strings.strip(search.value()).toLowerCase(Locale.ROOT);
		final List<String> list = new ArrayList<>();
		if (files != null) for (String f : files) if (f.toLowerCase(Locale.ROOT).contains(q)) list.add(f);
		if (list.isEmpty()) {
			message(g, "folder", L.t(files == null ? "builds.loading" : "builds.noFiles"), files == null ? "" : L.t("builds.noFilesText"), null, null);
			return;
		}
		grid(g, list.size(), (i, x1, y1, x2, y2) -> {
			final String f = list.get(i), name = fileName(f);
			boolean broken = BuildPictures.broken(f);
			card(g, x1, y1, x2, y2, BuildPictures.ofFile(f), name, BuildPictures.tooBig(f) ? L.t("builds.tooBig") : broken ? L.t("builds.broken") : f.substring(f.lastIndexOf('.') + 1), -1, broken ? null : () -> open(new BuildScreen(f, name, this)));
		});
	}

	static String fileName(String path) { return path.substring(path.lastIndexOf('/') + 1, path.lastIndexOf('.')); }

	static String number(int n) { return String.format(Platform.game().languageCode().startsWith("tr") ? Locale.forLanguageTag("tr") : Locale.ROOT, "%,d", n); }

	private interface Cell {
		void draw(int index, int x1, int y1, int x2, int y2);
	}

	/** Kaydırılan kart ızgarası; yalnızca görünen kartlar çizilir. */
	private void grid(Gfx g, int count, Cell cell) {
		int room = gridX2 - gridX1 - 6, cols = Math.max(2, (room + GAP) / (CARD_MIN + GAP)), w = (room - (cols - 1) * GAP) / cols, h = w * BuildPictures.H / BuildPictures.W + 32;
		int content = (count + cols - 1) / cols * (h + GAP) - GAP, view = gridY2 - gridY1;
		maxScroll = Math.max(0, content - view);
		target = Math.max(0, Math.min(maxScroll, target));
		scroll = Platform.devShots() ? target : Math.min(maxScroll, scroll + (target - scroll) * Math.min(1, dt * 16));
		g.scissor(gridX1 - 1, gridY1, gridX2 + 1, gridY2);
		for (int i = 0; i < count; i++) {
			int x = gridX1 + i % cols * (w + GAP), y = gridY1 + i / cols * (h + GAP) - (int) Math.round(scroll);
			if (y + h > gridY1 && y < gridY2) cell.draw(i, x, y, x + w, y + h);
		}
		g.endScissor();
		if (maxScroll == 0) return;
		int thumb = Math.max(16, view * view / content), y = gridY1 + (int) ((view - thumb) * scroll / maxScroll);
		g.fill(gridX2 - 2, gridY1, gridX2, gridY2, 0x10FFFFFF);
		g.fill(gridX2 - 2, y, gridX2, y + thumb, Theme.LINE_STRONG);
	}

	private void card(Gfx g, int x1, int y1, int x2, int y2, Texture picture, String name, String detail, int fit, Runnable action) {
		int clip1 = Math.max(gridY1, y1), clip2 = Math.min(gridY2, y2), art = y2 - 32;
		boolean hov = action != null && clip2 > clip1 && hit(x1, clip1, x2, clip2, action);
		Theme.notched(g, x1, y1, x2, y2, 4, hov ? Theme.CARD_HOVER : Theme.CARD);
		if (picture != null) g.blit(picture, x1 + 1, y1 + 1, 0, 0, x2 - x1 - 2, art - y1 - 1, picture.width(), picture.height(), picture.width(), picture.height());
		else PixelIcons.drawCentered(g, action == null ? "close" : "house", (x1 + x2) / 2, (y1 + art) / 2, 2, 0x30FFFFFF);
		Theme.notchedOutline(g, x1, y1, x2, y2, 4, hov ? Theme.accent() : Theme.LINE);
		g.text(Theme.ellipsize(name, x2 - x1 - 12), x1 + 6, art + 6, Theme.TEXT, false);
		Theme.scaledText(g, Theme.ellipsize(detail, (int) ((x2 - x1 - 24) / 0.8f)), x1 + 6, art + 19, 0.8f, Theme.MUTED, false);
		if (fit < 0) return;
		g.fill(x2 - 12, art + 19, x2 - 6, art + 25, color(fit));
		if (hov && mouseY >= art) tipNow(fitText(fit) + " — " + Platform.game().minecraftVersion());
	}

	private void message(Gfx g, String icon, String title, String text, String action, Runnable run) {
		int cx = (gridX1 + gridX2) / 2, y = (gridY1 + gridY2) / 2 - 34;
		PixelIcons.drawCentered(g, icon, cx, y, 3, Theme.FAINT);
		Draw.centeredText(g, title, cx, y + 24, Theme.TEXT, false);
		y += 38;
		for (String l : font().split(text, Math.min(280, gridX2 - gridX1 - 20))) {
			Draw.centeredText(g, l, cx, y, Theme.MUTED, false);
			y += 10;
		}
		if (action != null) button(g, cx - 60, y + 8, cx + 60, y + 26, action, Style.PRIMARY, run);
	}

	@Override public boolean mouseScrolled(double x, double y, double h, double v) {
		if (x < gridX1 || y < gridY1 || y >= gridY2) return super.mouseScrolled(x, y, h, v);
		target = Math.max(0, Math.min(maxScroll, target - v * 48));
		return true;
	}
}
