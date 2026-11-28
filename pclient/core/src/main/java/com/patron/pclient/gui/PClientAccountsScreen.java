package com.patron.pclient.gui;

import com.patron.pclient.L;
import com.patron.pclient.bridge.Accounts;
import com.patron.pclient.platform.Gfx;
import com.patron.pclient.platform.Keys;
import com.patron.pclient.platform.Platform;
import com.patron.pclient.platform.ScreenRef;
import com.patron.pclient.util.Strings;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Hesap yönetimi: launcher'daki bütün Minecraft hesapları tek listede (gizlenenler soluk). Satıra tıklamak o hesaba
 * geçer, sürüklemek sırasını değiştirir; göz menüde gizler, çöp kutusu siler. Üstte arama ve Microsoft girişi,
 * altta yerel hesap ekleme. Liste launcher'dadır; her değişiklik köprüyle orada yapılır.
 */
public final class PClientAccountsScreen extends PcScreen {
	/** Hesap verisinin kaynağı (testlerde sahtesi verilir). */
	interface Store {
		List<Accounts.Entry> list();
		boolean busy();
		String error();
		int localCount();
		boolean reachable();
		boolean loginActive();
		void refresh();
		void move(String id, int to);
		void setHidden(String id, boolean hidden);
		void remove(String id);
		void sort();
		void select(String id);
		void addLocal(String name);
		void startMicrosoft();
		void cancelMicrosoft();
	}

	static Store store = new Store() {
		@Override public List<Accounts.Entry> list() { return Accounts.list(); }
		@Override public boolean busy() { return Accounts.busy(); }
		@Override public String error() { return Accounts.error(); }
		@Override public int localCount() { return Accounts.localCount(); }
		@Override public boolean reachable() { return Accounts.reachable(); }
		@Override public boolean loginActive() { return Accounts.loginActive(); }
		@Override public void refresh() { Accounts.refresh(); }
		@Override public void move(String id, int to) { Accounts.move(id, to); }
		@Override public void setHidden(String id, boolean hidden) { Accounts.setHidden(id, hidden); }
		@Override public void remove(String id) { Accounts.remove(id); }
		@Override public void sort() { Accounts.sort(); }
		@Override public void select(String id) { Accounts.select(id); }
		@Override public void addLocal(String name) { Accounts.addLocal(name); }
		@Override public void startMicrosoft() { Accounts.startMicrosoft(); }
		@Override public void cancelMicrosoft() { Accounts.cancelMicrosoft(); }
	};

	private static final int ROW = 24, DRAG_START = 3;
	final PcTextField search = new PcTextField(16, L.t("accounts.search"));
	final PcTextField name = new PcTextField(16, L.t("account.namePlaceholder")).onSubmit(this::addLocal);
	int listX1, listX2, listTop, listBottom;
	private int scroll, maxScroll;

	/** Basılı tutulan satır (sürükleme ya da seçme); bırakılınca sonuçlanır. */
	private Accounts.Entry pressed;
	private double pressX, pressY, dragY;
	private boolean dragging;

	public PClientAccountsScreen(ScreenRef parent) {
		super("title.accounts", parent);
		name.allow(c -> Character.isLetterOrDigit(c) && c < 128 || c == '_');
	}

	@Override protected void init() {
		super.init();
		store.refresh();
	}

	/** Aramaya uyan hesaplar (kayıtlı sırayla, gizliler dahil). */
	static List<Accounts.Entry> visible(List<Accounts.Entry> all, String query) {
		String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
		List<Accounts.Entry> out = new ArrayList<>();
		for (Accounts.Entry e : all) if (q.isEmpty() || e.name().toLowerCase(Locale.ROOT).contains(q)) out.add(e);
		return out;
	}

	private List<Accounts.Entry> view() { return visible(store.list(), search.value()); }

	/** Sıralama yalnızca tam listede (arama boşken) yapılır; aksi halde araya giren gizli sonuçlar karışır. */
	private boolean canDrag() { return search.value().trim().isEmpty() && !store.busy(); }

	private boolean canSelect(Accounts.Entry e) {
		return !store.busy() && !Platform.game().inWorld() && !e.uuid().equals(Platform.game().playerUuid());
	}

	/** Oyunun kullandığı hesap silinemez. */
	boolean canRemove(Accounts.Entry e) { return !e.uuid().equals(Platform.game().playerUuid()); }

	void addLocal() {
		String n = Strings.strip(name.value());
		if (n.isEmpty() || store.busy() || Platform.game().inWorld()) return;
		store.addLocal(n);
		name.set("");
	}

	private void askRemove(final Accounts.Entry e) {
		String text = L.t(e.microsoft() ? "accounts.removeMicrosoft" : "accounts.removeText");
		askConfirm("trash", L.t("accounts.removeTitle", e.name()), text, L.t("accounts.remove"), () -> store.remove(e.id()));
	}

	// --- Fare: basılı tut + sürükle = sırala, kısa tıklama = seç ---

	/** Liste alanında, tam görünen satırlardan fare altındaki (yoksa null). */
	private Accounts.Entry rowAt(double x, double y) {
		if (x < listX1 || x >= listX2 || y < listTop || y >= listBottom) return null;
		int i = (int) Math.floor((y - listTop + scroll) / ROW);
		List<Accounts.Entry> view = view();
		if (i < 0 || i >= view.size()) return null;
		int ry = listTop - scroll + i * ROW;
		return ry >= listTop && ry + ROW <= listBottom ? view.get(i) : null;
	}

	/** Bırakılan yerdeki aralık (0..n): satırın üst yarısı öncesi, alt yarısı sonrası. */
	private int slotAt(double y, int count) {
		int slot = (int) Math.floor((y - listTop + scroll + ROW / 2.0) / ROW);
		return Math.max(0, Math.min(count, slot));
	}

	@Override public boolean mouseClicked(double x, double y, int button) {
		if (super.mouseClicked(x, y, button)) return true;
		if (button != Keys.MOUSE_LEFT || overlayOpen()) return false;
		pressed = rowAt(x, y);
		pressX = x;
		pressY = dragY = y;
		dragging = false;
		return pressed != null;
	}

	@Override public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
		if (pressed == null) return super.mouseDragged(x, y, button, dx, dy);
		dragY = y;
		if (!dragging && canDrag() && (Math.abs(y - pressY) >= DRAG_START || Math.abs(x - pressX) >= DRAG_START)) dragging = true;
		return true;
	}

	@Override public boolean mouseReleased(double x, double y, int button) {
		Accounts.Entry e = pressed;
		pressed = null;
		if (e == null) return super.mouseReleased(x, y, button);
		if (dragging) {
			dragging = false;
			List<Accounts.Entry> all = store.list();
			int from = indexOf(all, e);
			if (from < 0) return true;
			int slot = slotAt(y, all.size());
			int to = slot > from ? slot - 1 : slot;
			if (to != from) store.move(e.id(), to);
		} else if (Math.abs(y - pressY) < DRAG_START && Math.abs(x - pressX) < DRAG_START && canSelect(e)) {
			click();
			store.select(e.id());
		}
		return true;
	}

	private static int indexOf(List<Accounts.Entry> list, Accounts.Entry e) {
		for (int i = 0; i < list.size(); i++) if (list.get(i).id().equals(e.id())) return i;
		return -1;
	}

	@Override public boolean mouseScrolled(double x, double y, double h, double v) {
		if (!overlayOpen() && x >= listX1 && x < listX2 && y >= listTop && y < listBottom) {
			scroll = Math.max(0, Math.min(maxScroll, scroll - (int) Math.round(v * ROW)));
			return true;
		}
		return super.mouseScrolled(x, y, h, v);
	}

	// --- Çizim ---

	@Override protected void draw(Gfx g, int mx, int my) {
		frame(g, 460, 330, L.up("accounts.title"));
		int x1 = fx + 12, x2 = fx + fw - 12, y = fy + FRAME_HEADER + 10;
		boolean busy = store.busy(), inWorld = Platform.game().inWorld(), reachable = store.reachable();

		// Üst satır: arama ve Microsoft girişi.
		int searchW = Math.min(170, (x2 - x1) / 2 - 4);
		textField(g, x1, y, x1 + searchW, y + 18, search, 14, "search");
		int msX = Math.max(x1 + searchW + 8, x2 - 170);
		if (reachable && !inWorld) {
			if (store.loginActive()) {
				if (button(g, msX, y, x2, y + 18, L.up("account.cancel"), Style.GHOST, store::cancelMicrosoft)) tipNow(L.t("account.msBrowser"));
			} else microsoftButton(g, msX, y, x2, y + 18, busy ? null : store::startMicrosoft);
		}
		y += 26;

		// Liste.
		List<Accounts.Entry> view = view();
		String error = store.error();
		int footer = 28, errorH = error != null ? 12 : 0;
		listX1 = x1;
		listX2 = x2;
		listTop = y;
		listBottom = fy + fh - footer - 6 - errorH;
		maxScroll = Math.max(0, view.size() * ROW - (listBottom - listTop));
		if (dragging) {
			// Sürüklerken kenara yaklaşınca liste kendiliğinden kayar.
			if (dragY < listTop + 12) scroll -= 3;
			else if (dragY > listBottom - 12) scroll += 3;
		}
		scroll = Math.max(0, Math.min(scroll, maxScroll));
		if (view.isEmpty()) {
			String empty = !reachable ? L.t("account.launcher") : L.t(search.value().trim().isEmpty() ? "accounts.empty" : "accounts.noMatch");
			g.text(empty, (x1 + x2) / 2 - font().width(empty) / 2, y + 20, Theme.MUTED, false);
		}
		g.scissor(x1, listTop, x2, listBottom);
		UUID current = Platform.game().playerUuid();
		int ry = listTop - scroll;
		for (int i = 0; i < view.size(); i++, ry += ROW) {
			if (ry + ROW < listTop || ry > listBottom) continue;
			// Yarısı listenin dışında kalan satır tıklama almaz (kırpılan düğmeler üstteki düğmelerin üstüne düşmesin).
			boolean inside = ry >= listTop && ry + ROW <= listBottom;
			Accounts.Entry e = view.get(i);
			boolean lifted = dragging && pressed != null && pressed.id().equals(e.id());
			row(g, e, x1, ry, x2, current, busy || !inside || dragging, lifted);
		}
		if (dragging && pressed != null) {
			// Bırakılacak yer çizgisi ve fareyle gelen satır.
			int line = listTop - scroll + slotAt(dragY, view.size()) * ROW;
			g.fill(x1, line - 1, x2, line + 1, Theme.accent());
			int gy = (int) Math.round(dragY) - ROW / 2;
			g.nextLayer();
			Theme.notched(g, x1, gy + 1, x2, gy + ROW - 1, 3, 0xF01A1C26);
			Theme.notchedOutline(g, x1, gy + 1, x2, gy + ROW - 1, 3, Theme.accent());
			rowContent(g, pressed, x1, gy, x2, current);
		}
		g.endScissor();

		// Alt satır: yerel hesap ekleme, sayaç ve A→Z.
		int fyB = fy + fh - footer;
		if (error != null) g.text(Theme.ellipsize(error, x2 - x1), x1, fyB - 15, 0xFFE5A04D, false);
		g.fill(x1, fyB - 4, x2, fyB - 3, Theme.LINE);
		String sortLabel = L.up("accounts.sort");
		int bw = font().width(sortLabel) + 26;
		if (button(g, x2 - bw, fyB + 1, x2, fyB + 19, sortLabel, Style.SECONDARY, busy ? null : store::sort)) tipNow(L.t("accounts.sortTip"));
		String count = L.t("accounts.count", store.localCount() + " / " + Accounts.LOCAL_LIMIT);
		int countX = x2 - bw - 8 - font().width(count);
		g.text(count, countX, fyB + 6, store.localCount() >= Accounts.LOCAL_LIMIT ? 0xFFE5A04D : Theme.MUTED, false);
		if (!reachable) return;
		if (inWorld) {
			g.text(Theme.ellipsize(L.t("account.inWorld"), countX - x1 - 8), x1, fyB + 6, Theme.MUTED, false);
			return;
		}
		String add = L.up("accounts.add");
		int addW = font().width(add) + 22, fieldW = Math.min(150, countX - x1 - addW - 14);
		textField(g, x1, fyB + 1, x1 + fieldW, fyB + 19, name);
		if (button(g, x1 + fieldW + 4, fyB + 1, x1 + fieldW + 4 + addW, fyB + 19, add, Style.PRIMARY, busy ? null : this::addLocal))
			tipNow(L.t("account.add"));
	}

	private void row(Gfx g, final Accounts.Entry e, int x1, int y, int x2, UUID current, boolean frozen, boolean lifted) {
		boolean on = e.uuid().equals(current);
		boolean rowHover = !frozen && hover(x1, y + 1, x2, y + ROW - 1);
		int bg = on ? Theme.withAlpha(Theme.accent(), 0x2E) : rowHover ? 0x1EFFFFFF : 0x08FFFFFF;
		Theme.notched(g, x1, y + 1, x2, y + ROW - 1, 3, lifted ? 0x04FFFFFF : bg);
		if (lifted) return;
		rowContent(g, e, x1, y, x2, current);

		int bx = x2 - 2 * 20;
		if (iconButton(g, bx, y + 4, 16, "eye", frozen ? null : () -> store.setHidden(e.id(), !e.hidden())))
			tipNow(L.t(e.hidden() ? "accounts.show" : "accounts.hide"));
		if (e.hidden()) g.fill(bx + 3, y + 11, bx + 13, y + 13, Theme.MUTED);
		if (canRemove(e)) {
			if (iconButton(g, bx + 20, y + 4, 16, "trash", frozen ? null : () -> askRemove(e))) tipNow(L.t("accounts.remove"));
		} else {
			Theme.notched(g, bx + 20, y + 4, bx + 36, y + 20, 3, 0x08FFFFFF);
			PixelIcons.drawCentered(g, "trash", bx + 28, y + 12, 1, Theme.FAINT);
			if (!frozen && hover(bx + 20, y + 4, bx + 36, y + 20)) tipNow(L.t("accounts.inUseTip"));
		}
		if (rowHover && !hover(bx, y + 4, x2, y + 20)) tipNow(L.t(canSelect(e) ? "accounts.rowTip" : "accounts.dragTip"));
	}

	/** Satırın içi: tutamak, kafa, ad ve etiketler (sürüklenen satırda da aynısı çizilir). */
	private void rowContent(Gfx g, Accounts.Entry e, int x1, int y, int x2, UUID current) {
		boolean on = e.uuid().equals(current);
		// Sürükleme tutamağı: iki sıra nokta.
		for (int r = 0; r < 3; r++) for (int c = 0; c < 2; c++) g.fill(x1 + 5 + c * 3, y + 8 + r * 3, x1 + 7 + c * 3, y + 10 + r * 3, Theme.FAINT);
		SkinHeads.draw(g, e, x1 + 15, y + 4, 16);
		int tx = x1 + 37;
		String kind = L.up(e.microsoft() ? "account.microsoft" : "account.local");
		int kindW = (int) Math.ceil(font().width(kind) * 0.7f);
		String n = Theme.ellipsize(e.name(), x2 - 2 * 20 - tx - kindW - 90);
		g.text(n, tx, y + 8, e.hidden() ? Theme.MUTED : Theme.TEXT, false);
		int after = tx + font().width(n) + 6;
		Theme.scaledText(g, kind, after, y + 9, 0.7f, e.microsoft() ? 0xFF57B6FF : Theme.FAINT, false);
		after += kindW + 6;
		if (on) {
			String sel = L.up("accounts.selected");
			Theme.scaledText(g, sel, after, y + 9, 0.7f, Theme.accent(), false);
			after += (int) Math.ceil(font().width(sel) * 0.7f) + 6;
		}
		if (e.hidden()) Theme.scaledText(g, L.up("accounts.hiddenTag"), after, y + 9, 0.7f, Theme.MUTED, false);
	}
}
