package com.patron.pclient.gui;

import com.patron.pclient.platform.Gfx;
import com.patron.pclient.platform.Platform;
import com.patron.pclient.platform.ScreenRef;
import com.patron.pclient.platform.WorldInfo;
import com.patron.pclient.util.Lists;
import com.patron.pclient.L;
import java.nio.file.Files;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;

/** PClient tek oyunculu ekranı: dünya listesi, arama, oyna, sil ve yeni dünya. */
public final class PClientWorldsScreen extends PcScreen {
	private static final int ROW = 40;
	private final PcTextField search = new PcTextField(32, L.t("worlds.search")).clearOnEscape();
	private CompletableFuture<List<WorldInfo>> loading;
	private List<WorldInfo> worlds = Lists.of();
	private String error;
	private String selected;
	private long deleteArmedUntil;
	private double scroll, scrollTarget, maxScroll;
	private int listY1, listY2;
	/** Bu ekranda yüklenen simgelerin doku anahtarları (ekran kapanınca bırakılır). */
	private final java.util.Set<String> icons = new java.util.HashSet<>();
	private long lastClick;
	private String lastClicked;

	public PClientWorldsScreen(ScreenRef parent) { super("title.worlds", parent); }

	@Override protected String dock() { return !Platform.game().inWorld() ? "home" : null; }

	@Override protected void init() {
		search.onChange(v -> scrollTarget = 0);
		if (loading == null) reload();
	}

	private void reload() {
		error = null;
		loading = Platform.game().worlds();
	}

	@Override public void tick() {
		if (loading != null && loading.isDone()) {
			try {
				List<WorldInfo> list = loading.join();
				worlds = list;
				if (selected == null && !list.isEmpty()) selected = list.get(0).id;
			} catch (Exception e) {
				Platform.log().warn("Dünya listesi okunamadı", e);
				error = L.t("worlds.error");
			}
			loading = null;
		}
	}

	private List<WorldInfo> visible() {
		String q = search.value().toLowerCase(Locale.ROOT).trim();
		if (q.isEmpty()) return worlds;
		List<WorldInfo> out = new ArrayList<>();
		for (WorldInfo w : worlds)
			if ((w.name + " " + w.id).toLowerCase(Locale.ROOT).contains(q)) out.add(w);
		return out;
	}

	private WorldInfo selectedWorld() {
		for (WorldInfo w : worlds) if (w.id.equals(selected)) return w;
		return null;
	}

	@Override protected void draw(Gfx g, int mx, int my) {
		frame(g, 520, 320, L.up("worlds.title"));
		int x1 = fx + 12, x2 = fx + fw - 12, top = fy + FRAME_HEADER + 9;
		int nw = Theme.spacedWidth(L.up("worlds.create"), 1) + 30;
		textField(g, x1, top, Math.min(x1 + 190, x2 - nw - 8), top + 18, search, 11, "search");
		button(g, x2 - nw, top, x2, top + 18, "", Style.PRIMARY, () -> open(new PClientCreateWorldScreen(this)));
		PixelIcons.draw(g, "plus", x2 - nw + 7, top + 5, 1, Theme.TEXT);
		Theme.spaced(g, L.up("worlds.create"), x2 - nw + 19, top + 5, Theme.TEXT, 1);

		listY1 = top + 26;
		listY2 = fy + fh - 40;
		List<WorldInfo> list = visible();
		int contentH = list.size() * (ROW + 4);
		maxScroll = Math.max(0, contentH - (listY2 - listY1));
		scrollTarget = Math.max(0, Math.min(maxScroll, scrollTarget));
		scroll += (scrollTarget - scroll) * Math.min(1, dt * 16);
		if (loading != null) Draw.centeredText(g, L.t("worlds.loading"), (x1 + x2) / 2, listY1 + 30, Theme.MUTED, true);
		else if (error != null) Draw.centeredText(g, error, (x1 + x2) / 2, listY1 + 30, Theme.MUTED, true);
		else if (list.isEmpty()) {
			Draw.centeredText(g, L.t(worlds.isEmpty() ? "worlds.empty" : "worlds.noMatch"), (x1 + x2) / 2, listY1 + 30, Theme.MUTED, true);
		}
		g.scissor(x1 - 2, listY1, x2 + 2, listY2);
		for (int i = 0; i < list.size(); i++) {
			int y = listY1 + i * (ROW + 4) - (int) Math.round(scroll);
			if (y + ROW < listY1 || y > listY2) continue;
			row(g, list.get(i), x1, y, x2 - (maxScroll > 0 ? 6 : 0));
		}
		g.endScissor();
		if (maxScroll > 0) {
			int trackH = listY2 - listY1, barH = Math.max(18, trackH * trackH / contentH);
			int barY = listY1 + (int) ((trackH - barH) * (scroll / maxScroll));
			g.fill(x2 - 2, listY1, x2, listY2, 0x14FFFFFF);
			g.fill(x2 - 2, barY, x2, barY + barH, Theme.withAlpha(Theme.accent(), 0xB0));
		}

		// Alt çubuk: seçili dünya için işlemler.
		int by = fy + fh - 32;
		g.fill(fx + 1, by - 6, fx + fw - 1, by - 5, Theme.LINE);
		WorldInfo w = selectedWorld();
		boolean playable = w != null && w.playable;
		button(g, x2 - 130, by, x2, by + 22, L.up("worlds.play"), Style.PRIMARY, playable ? () -> play(w) : null);
		boolean armed = System.currentTimeMillis() < deleteArmedUntil;
		String del = L.up(armed ? "worlds.deleteConfirm" : "worlds.delete");
		int dw = Theme.spacedWidth(del, 1) + 22;
		button(g, x2 - 136 - dw, by, x2 - 136, by + 22, del, armed ? Style.DANGER : Style.GHOST,
			w != null && w.deletable ? () -> delete(w) : null);
		if (w != null) {
			g.text(Theme.ellipsize(w.name, x2 - 150 - dw - x1), x1, by + 2, Theme.TEXT, false);
			String info = w.locked ? L.t("worlds.locked") : w.info;
			g.text(Theme.ellipsize(info, x2 - 150 - dw - x1), x1, by + 13, Theme.FAINT, false);
		}
	}

	private void row(Gfx g, WorldInfo w, int x1, int y, int x2) {
		boolean sel = w.id.equals(selected), inList = mouseY >= listY1 && mouseY < listY2;
		int cy1 = Math.max(y, listY1), cy2 = Math.min(y + ROW, listY2);
		boolean hov = inList && cy2 > cy1 && hit(x1, cy1, x2, cy2, () -> pick(w));
		Theme.notched(g, x1, y, x2, y + ROW, 4, sel ? Theme.withAlpha(Theme.accent(), 0x2A) : hov ? Theme.CARD_HOVER : Theme.CARD);
		Theme.notchedOutline(g, x1, y, x2, y + ROW, 4, sel ? Theme.withAlpha(Theme.accent(), 0xB0) : hov ? Theme.LINE_STRONG : Theme.LINE);
		int ix = x1 + 4, iy = y + 4;
		Theme.notched(g, ix, iy, ix + 32, iy + 32, 2, 0xFF16181F);
		PcTextures.Image icon = icon(w);
		if (icon != null) icon.blit(g, ix, iy, 32, 32);
		else PixelIcons.drawCentered(g, "grass", ix + 16, iy + 16, 2, Theme.FAINT);
		int tx = ix + 40, room = x2 - tx - 8;
		g.text(Theme.ellipsize(w.name, room), tx, y + 6, Theme.TEXT, false);
		String when = w.lastPlayed > 0
			? DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, locale()).format(new Date(w.lastPlayed))
			: "";
		g.text(Theme.ellipsize(w.id + (when.isEmpty() ? "" : "  ·  " + when), room), tx, y + 17, Theme.MUTED, false);
		String mode = w.hardcore ? L.t("worlds.hardcore") : w.gameModeName;
		if (w.cheats) mode += "  ·  " + L.t("worlds.cheats");
		mode += "  ·  " + w.versionName;
		g.text(Theme.ellipsize(mode, room), tx, y + 28, w.hardcore ? 0xFFE5484D : Theme.FAINT, false);
		if (hov && !sel) tip("world:" + w.id, L.t("worlds.doubleClick"));
	}

	private static Locale locale() {
		String code = Platform.game().languageCode();
		return code == null ? Locale.ROOT : Locale.forLanguageTag(code.replace('_', '-'));
	}

	/** Dünya simgesi (arka planda yüklenir); simge dosyası yoksa ya da henüz yüklenmediyse null (yer tutucu çizilir). */
	private PcTextures.Image icon(final WorldInfo w) {
		if (w.icon == null) return null;
		String key = "world:" + w.id;
		icons.add(key);
		return PcTextures.get(key, () -> Files.readAllBytes(w.icon));
	}

	private void pick(WorldInfo w) {
		long now = System.currentTimeMillis();
		if (w.id.equals(lastClicked) && now - lastClick < 350 && w.playable) {
			play(w);
			return;
		}
		lastClicked = w.id;
		lastClick = now;
		selected = w.id;
		deleteArmedUntil = 0;
	}

	private void play(WorldInfo w) { Platform.game().openWorld(w.id, this); }

	private void delete(WorldInfo w) {
		if (System.currentTimeMillis() >= deleteArmedUntil) {
			deleteArmedUntil = System.currentTimeMillis() + 3000;
			return;
		}
		deleteArmedUntil = 0;
		if (!Platform.game().deleteWorld(w.id)) error = L.t("worlds.deleteFailed");
		PcTextures.release("world:" + w.id);
		icons.remove("world:" + w.id);
		selected = null;
		reload();
	}

	@Override public boolean mouseScrolled(double x, double y, double h, double v) {
		scrollTarget = Math.max(0, Math.min(maxScroll, scrollTarget - v * 30));
		return true;
	}

	@Override public void removed() {
		super.removed();
		for (String key : icons) PcTextures.release(key);
		icons.clear();
	}
}
