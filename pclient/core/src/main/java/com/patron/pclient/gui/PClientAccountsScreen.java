package com.patron.pclient.gui;

import com.patron.pclient.L;
import com.patron.pclient.bridge.Accounts;
import com.patron.pclient.platform.Gfx;
import com.patron.pclient.platform.Platform;
import com.patron.pclient.platform.ScreenRef;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Hesap yönetimi: launcher'daki Minecraft hesaplarını listeler; arama ve sekmeler (Tümü, Microsoft, Yerel, Gizli),
 * sıra değiştirme (↑ ↓, A→Z), gizleme ve silme. Liste launcher'dadır; her değişiklik köprüyle orada yapılır.
 */
public final class PClientAccountsScreen extends PcScreen {
	public enum Tab { ALL, MICROSOFT, LOCAL, HIDDEN }

	/** Hesap verisinin kaynağı (testlerde sahtesi verilir). */
	interface Store {
		List<Accounts.Entry> list();
		boolean busy();
		String error();
		int localCount();
		void refresh();
		void move(String id, int to);
		void setHidden(String id, boolean hidden);
		void remove(String id);
		void sort();
		void select(String id);
	}

	static Store store = new Store() {
		@Override public List<Accounts.Entry> list() { return Accounts.list(); }
		@Override public boolean busy() { return Accounts.busy(); }
		@Override public String error() { return Accounts.error(); }
		@Override public int localCount() { return Accounts.localCount(); }
		@Override public void refresh() { Accounts.refresh(); }
		@Override public void move(String id, int to) { Accounts.move(id, to); }
		@Override public void setHidden(String id, boolean hidden) { Accounts.setHidden(id, hidden); }
		@Override public void remove(String id) { Accounts.remove(id); }
		@Override public void sort() { Accounts.sort(); }
		@Override public void select(String id) { Accounts.select(id); }
	};

	private static final int ROW = 24;
	private Tab tab = Tab.ALL;
	private final PcTextField search = new PcTextField(16, L.t("accounts.search"));
	private int scroll, maxScroll, listX1, listX2, listTop, listBottom;

	public PClientAccountsScreen(ScreenRef parent) { super("title.accounts", parent); }

	@Override protected void init() {
		super.init();
		store.refresh();
	}

	/** Sekmeye ve aramaya uyan hesaplar (tam listedeki sırayla). Gizli hesaplar yalnızca "Gizli" sekmesinde. */
	static List<Accounts.Entry> visible(List<Accounts.Entry> all, Tab tab, String query) {
		String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
		List<Accounts.Entry> out = new ArrayList<>();
		for (Accounts.Entry e : all) {
			boolean inTab = tab == Tab.HIDDEN ? e.hidden()
				: !e.hidden() && (tab == Tab.ALL || (tab == Tab.MICROSOFT) == e.microsoft());
			if (inTab && (q.isEmpty() || e.name().toLowerCase(Locale.ROOT).contains(q))) out.add(e);
		}
		return out;
	}

	private List<Accounts.Entry> view() { return visible(store.list(), tab, search.value()); }

	private static int indexOf(List<Accounts.Entry> list, Accounts.Entry e) {
		for (int i = 0; i < list.size(); i++) if (list.get(i).id().equals(e.id())) return i;
		return -1;
	}

	/** Görünen listede bir öncekinin üstüne taşır (tam listedeki yerine); görünen ilk hesap taşınmaz. */
	void moveUp(Accounts.Entry e) {
		List<Accounts.Entry> view = view();
		int i = indexOf(view, e);
		if (i <= 0) return;
		store.move(e.id(), indexOf(store.list(), view.get(i - 1)));
	}

	/** Görünen listede bir sonrakinin altına taşır; görünen son hesap taşınmaz. */
	void moveDown(Accounts.Entry e) {
		List<Accounts.Entry> view = view();
		int i = indexOf(view, e);
		if (i < 0 || i >= view.size() - 1) return;
		store.move(e.id(), indexOf(store.list(), view.get(i + 1)));
	}

	/** Oyunun kullandığı hesap silinemez. */
	boolean canRemove(Accounts.Entry e) {
		UUID current = Platform.game().playerUuid();
		return !e.uuid().equals(current);
	}

	private void askRemove(final Accounts.Entry e) {
		String text = L.t(e.microsoft() ? "accounts.removeMicrosoft" : "accounts.removeText");
		askConfirm("trash", L.t("accounts.removeTitle", e.name()), text, L.t("accounts.remove"), () -> store.remove(e.id()));
	}

	@Override public boolean mouseScrolled(double x, double y, double h, double v) {
		if (!overlayOpen() && x >= listX1 && x < listX2 && y >= listTop && y < listBottom) {
			scroll = Math.max(0, Math.min(maxScroll, scroll - (int) Math.round(v * ROW)));
			return true;
		}
		return super.mouseScrolled(x, y, h, v);
	}

	@Override protected void draw(Gfx g, int mx, int my) {
		frame(g, 460, 330, L.up("accounts.title"));
		int x1 = fx + 12, x2 = fx + fw - 12, y = fy + FRAME_HEADER + 10;
		boolean busy = store.busy();

		// Arama ve sekmeler.
		int searchW = Math.min(150, (x2 - x1) / 3);
		textField(g, x1, y, x1 + searchW, y + 18, search, 14, "search");
		String[] labels = { L.t("accounts.tab.all"), L.t("accounts.tab.microsoft"), L.t("accounts.tab.local"), L.t("accounts.tab.hidden") };
		segmented(g, x1 + searchW + 8, y, x2, y + 18, "accounts-tab", labels, tab.ordinal(), i -> {
			tab = Tab.values()[i];
			scroll = 0;
		});
		y += 26;

		// Liste.
		List<Accounts.Entry> view = view();
		int footer = 28;
		listX1 = x1;
		listX2 = x2;
		listTop = y;
		listBottom = fy + fh - footer - 6;
		maxScroll = Math.max(0, view.size() * ROW - (listBottom - listTop));
		scroll = Math.min(scroll, maxScroll);
		if (view.isEmpty()) {
			String empty = L.t(search.value().trim().isEmpty() ? "accounts.empty" : "accounts.noMatch");
			g.text(empty, (x1 + x2) / 2 - font().width(empty) / 2, y + 20, Theme.MUTED, false);
		}
		g.scissor(x1, listTop, x2, listBottom);
		UUID current = Platform.game().playerUuid();
		int ry = listTop - scroll;
		for (int i = 0; i < view.size(); i++, ry += ROW) {
			if (ry + ROW < listTop || ry > listBottom) continue;
			// Yarısı listenin dışında kalan satır tıklama almaz (kırpılan düğmeler sekmelerin üstüne düşmesin).
			boolean inside = ry >= listTop && ry + ROW <= listBottom;
			row(g, view.get(i), x1, ry, x2, i == 0, i == view.size() - 1, current, busy || !inside);
		}
		g.endScissor();

		// Alt satır: sayaç, hata ve A→Z.
		int fyB = fy + fh - footer;
		g.fill(x1, fyB - 4, x2, fyB - 3, Theme.LINE);
		g.text(L.t("accounts.count", store.localCount() + " / " + Accounts.LOCAL_LIMIT), x1, fyB + 6, Theme.MUTED, false);
		String error = store.error();
		String sortLabel = L.up("accounts.sort");
		int bw = font().width(sortLabel) + 26;
		if (error != null) g.text(Theme.ellipsize(error, x2 - x1 - bw - 140), x1 + 120, fyB + 6, 0xFFE5A04D, false);
		if (button(g, x2 - bw, fyB + 1, x2, fyB + 19, sortLabel, Style.SECONDARY, busy ? null : store::sort)) tipNow(L.t("accounts.sortTip"));
	}

	private void row(Gfx g, final Accounts.Entry e, int x1, int y, int x2, boolean first, boolean last, UUID current, boolean busy) {
		boolean on = e.uuid().equals(current);
		// Satıra tıklamak o hesaba geçer (gizli hesaplar da buradan seçilir); düğmeler sonra kaydedildiği için önceliklidir.
		boolean selectable = !busy && !on && !Platform.game().inWorld();
		boolean rowHover = hit(x1, y + 1, x2, y + ROW - 1, selectable ? () -> store.select(e.id()) : null);
		if (rowHover && selectable) tipNow(L.t("accounts.selectTip"));
		Theme.notched(g, x1, y + 1, x2, y + ROW - 1, 3, on ? Theme.withAlpha(Theme.accent(), 0x2E) : rowHover && selectable ? 0x1EFFFFFF : 0x08FFFFFF);
		SkinHeads.draw(g, e, x1 + 4, y + 4, 16);
		int tx = x1 + 26;
		String tag = L.up(e.microsoft() ? "account.microsoft" : "account.local");
		int tagW = (int) Math.ceil(font().width(tag) * 0.7f);
		int buttons = x2 - 4 * 20 - 4;
		String name = Theme.ellipsize(e.name(), buttons - tx - tagW - 60);
		g.text(name, tx, y + 8, e.hidden() ? Theme.MUTED : Theme.TEXT, false);
		int after = tx + font().width(name) + 6;
		Theme.scaledText(g, tag, after, y + 9, 0.7f, e.microsoft() ? 0xFF57B6FF : Theme.FAINT, false);
		if (on) Theme.scaledText(g, L.up("accounts.inUse"), after + tagW + 6, y + 9, 0.7f, Theme.accent(), false);

		int bx = x2 - 4 * 20;
		arrow(g, bx, y + 4, true, !busy && !first, () -> moveUp(e));
		arrow(g, bx + 20, y + 4, false, !busy && !last, () -> moveDown(e));
		if (iconButton(g, bx + 40, y + 4, 16, "eye", busy ? null : () -> store.setHidden(e.id(), !e.hidden())))
			tipNow(L.t(e.hidden() ? "accounts.show" : "accounts.hide"));
		boolean removable = canRemove(e);
		if (removable) {
			if (iconButton(g, bx + 60, y + 4, 16, "trash", busy ? null : () -> askRemove(e))) tipNow(L.t("accounts.remove"));
		} else {
			Theme.notched(g, bx + 60, y + 4, bx + 76, y + 20, 3, 0x08FFFFFF);
			PixelIcons.drawCentered(g, "trash", bx + 68, y + 12, 1, Theme.FAINT);
			if (!busy && hover(bx + 60, y + 4, bx + 76, y + 20)) tipNow(L.t("accounts.inUseTip"));
		}
	}

	/** Yukarı/aşağı ok düğmesi (16×16); kapalıyken soluk ve tıklanmaz. */
	private void arrow(Gfx g, int x, int y, boolean up, boolean enabled, Runnable action) {
		boolean hov = enabled ? hit(x, y, x + 16, y + 16, action) : false;
		Theme.notched(g, x, y, x + 16, y + 16, 3, hov ? 0x2EFFFFFF : 0x12FFFFFF);
		int color = !enabled ? Theme.FAINT : hov ? Theme.TEXT : Theme.MUTED, cx = x + 8;
		for (int i = 0; i < 4; i++) {
			int ly = up ? y + 6 + i : y + 9 - i;
			g.fill(cx - i - 1, ly, cx + i + 1, ly + 1, color);
		}
		if (hov) tipNow(L.t(up ? "accounts.up" : "accounts.down"));
	}
}
