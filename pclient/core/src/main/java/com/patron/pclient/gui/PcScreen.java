package com.patron.pclient.gui;

import com.patron.pclient.L;
import com.patron.pclient.bridge.Accounts;
import com.patron.pclient.bridge.Patron;
import com.patron.pclient.bridge.Social;
import com.patron.pclient.config.PClientConfig;
import com.patron.pclient.platform.Fonts;
import com.patron.pclient.platform.Gfx;
import com.patron.pclient.platform.Keys;
import com.patron.pclient.platform.Platform;
import com.patron.pclient.platform.ScreenRef;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.IntConsumer;

/**
 * Tüm PClient ekranlarının temeli (sürümden bağımsız). Anlık (immediate-mode) çizim: her karede tıklanabilir alanlar
 * yeniden kaydedilir, tıklama son karedeki alanlara göre işlenir. Alt kısımda ortak menü çubuğu (dock) bulunur.
 * Sürüm katmanı bu ekranı kendi ekran sınıfının içinde barındırır (26.3: HostScreen).
 */
public abstract class PcScreen implements ScreenRef {
	protected final ScreenRef parent;
	/** Sürüm katmanının bu ekranı barındıran nesnesi (ör. 26.3 HostScreen); ekranla birlikte yaşar ve ölür. */
	public Object host;
	protected final String title;
	protected int width, height;
	private final List<Hit> hits = new ArrayList<>();
	private final long openedAt = System.nanoTime();
	private long lastFrame = System.nanoTime();
	/** Son karenin süresi (saniye). */
	protected float dt;
	protected int mouseX, mouseY;
	private List<String> tooltip;
	private String hoverKey;
	private long hoverSince;

	private static final class Hit {
		final int x1, y1, x2, y2;
		final Runnable left, right;

		Hit(int x1, int y1, int x2, int y2, Runnable left, Runnable right) {
			this.x1 = x1;
			this.y1 = y1;
			this.x2 = x2;
			this.y2 = y2;
			this.left = left;
			this.right = right;
		}
	}

	/** Odaktaki metin kutusu; karakterler yalnızca odak varken alınır. */
	private PcTextField focused;
	private final PcTextField.Repeat backspaceRepeat = new PcTextField.Repeat();
	/** Son karede çizilen metin kutuları (Tab ile geçiş için). */
	private final List<PcTextField> fields = new ArrayList<>();

	protected PcScreen(String titleKey, ScreenRef parent) {
		this.title = L.t(titleKey);
		this.parent = parent;
	}

	protected Fonts font() { return Platform.fonts(); }

	public String title() { return title; }

	public boolean isPauseScreen() { return false; }

	/**
	 * Sürüm katmanının çizdiği arka plan: DEFAULT (ana menüde tema, oyunda dünya + bulanıklık), THEME (her zaman tema,
	 * bulanıklık yok), PLAIN (ana menüde tema, oyunda yalnızca dünya; karartma yok), TITLE (ana menü: tema, hafif
	 * karartma) ya da NONE (hiçbir şey).
	 */
	public enum Background { DEFAULT, THEME, PLAIN, TITLE, NONE }

	public Background background() { return Background.DEFAULT; }

	/**
	 * true: ekran oyunun arayüz ölçeğinden bağımsız, hep ölçek 2'deki gibi çizilir (pencere küçükse sığan en büyük ölçek).
	 * Sürüm katmanı çizimi ve fare koordinatlarını buna göre ölçekler.
	 */
	public boolean fixedScale() { return true; }

	/** Alt menü çubuğunda vurgulanacak öğe; null ise çubuk gizlenir. */
	protected String dock() { return ""; }

	/** Ekran (yeniden) kurulurken; boyut değişince de çağrılır. */
	protected void init() {}

	/** Oyun tikinde (saniyede 20) çağrılır. */
	public void tick() {}

	public final void resize(int w, int h) {
		width = w;
		height = h;
		init();
	}

	public final void render(Gfx g, int mx, int my) {
		long now = System.nanoTime();
		dt = Math.min(0.1f, (now - lastFrame) / 1e9f);
		lastFrame = now;
		backspaceRepeat.tick(focused, focused != null && Platform.game().isKeyDown(Keys.BACKSPACE), System.currentTimeMillis());
		hits.clear();
		fields.clear();
		tooltip = null;
		// Ekran görüntüsü modunda imleç ekran dışında sayılır: çekimler fareye göre değişmesin.
		if (Platform.devShots()) {
			mx = -1000;
			my = -1000;
		}
		mouseX = mx;
		mouseY = my;
		drawBackground(g);
		// Açılışta hafif yukarı kayarak belirme.
		float t = Math.min(1, (now - openedAt) / 1e9f / 0.22f), ease = 1 - (1 - t) * (1 - t) * (1 - t);
		g.push();
		g.translate(0, (1 - ease) * 8);
		draw(g, mx, my);
		g.pop();
		if (dock() != null) drawDock(g);
		// Açılır menü ve onay penceresi her şeyin üstünde; açıkken alttaki öğeler vurgulanmaz.
		overlayDrawing = true;
		if (menuItems != null) drawMenu(g);
		if (confirm != null) drawConfirm(g);
		overlayDrawing = false;
		if (tooltip != null) drawTooltip(g);
	}

	/** Sürüm katmanının arka planının üstüne, açılış kaymasından etkilenmeden çizilir. */
	protected void drawBackground(Gfx g) {}

	protected abstract void draw(Gfx g, int mx, int my);

	// --- Tıklama alanları ---

	protected boolean hover(int x1, int y1, int x2, int y2) {
		if ((menuItems != null || confirm != null) && !overlayDrawing) return false;
		return mouseX >= x1 && mouseX < x2 && mouseY >= y1 && mouseY < y2;
	}

	/** Tıklanabilir alan kaydeder; fare üstündeyse true. */
	protected boolean hit(int x1, int y1, int x2, int y2, Runnable left) { return hit(x1, y1, x2, y2, left, null); }

	protected boolean hit(int x1, int y1, int x2, int y2, Runnable left, Runnable right) {
		hits.add(new Hit(x1, y1, x2, y2, left, right));
		return hover(x1, y1, x2, y2);
	}

	/** İşlendiyse true; false ise sürüm katmanı olayı Minecraft'a bırakır. */
	public boolean mouseClicked(double x, double y, int button) {
		// Başka bir yere tıklanınca metin kutusu odağı bırakılır; kutunun kendi alanı odağı geri verir.
		focus(null);
		List<Hit> snapshot = new ArrayList<>(hits);
		for (int i = snapshot.size() - 1; i >= 0; i--) {
			Hit h = snapshot.get(i);
			if (x < h.x1 || x >= h.x2 || y < h.y1 || y >= h.y2) continue;
			Runnable r = button == Keys.MOUSE_LEFT ? h.left : button == Keys.MOUSE_RIGHT ? h.right : null;
			if (r == null) continue;
			click();
			r.run();
			return true;
		}
		return false;
	}

	public boolean mouseReleased(double x, double y, int button) { return false; }

	public boolean mouseDragged(double x, double y, int button, double dx, double dy) { return false; }

	public boolean mouseScrolled(double x, double y, double h, double v) { return scrollAccountMenu(x, y, v); }

	protected void click() { Platform.screens().playClick(); }

	protected void open(ScreenRef s) { Platform.screens().open(s); }

	/** Üst ekrana döner (üst ekran yoksa oyuna). */
	public void onClose() { Platform.screens().open(parent); }

	public void removed() {
		focused = null;
		closeOverlays();
		accountOpen = false;
		accountClosing = false;
		PClientConfig.save();
	}

	// --- Metin kutuları ---

	protected void focus(PcTextField f) {
		if (focused == f) return;
		if (focused != null) focused.deselect();
		backspaceRepeat.stop();
		focused = f;
		Platform.game().textInput(f != null);
	}

	protected boolean isFocused(PcTextField f) { return focused == f; }

	protected void textField(Gfx g, int x1, int y1, int x2, int y2, PcTextField f) { textField(g, x1, y1, x2, y2, f, 0, null); }

	/** Metin kutusu çizer; padLeft solda simge için boşluk, icon isteğe bağlı simge adı. */
	protected void textField(Gfx g, int x1, int y1, int x2, int y2, PcTextField f, int padLeft, String icon) {
		fields.add(f);
		final PcTextField field = f;
		boolean foc = focused == f, hov = hit(x1, y1, x2, y2, () -> focus(field));
		Theme.notched(g, x1, y1, x2, y2, 3, foc ? 0x26FFFFFF : hov ? 0x1CFFFFFF : 0x12FFFFFF);
		Theme.notchedOutline(g, x1, y1, x2, y2, 3, foc ? Theme.withAlpha(fieldAccent(), 0xA0) : hov ? Theme.LINE_STRONG : Theme.LINE);
		int ty = (y1 + y2) / 2 - 4;
		if (icon != null) PixelIcons.draw(g, icon, x1 + 6, ty + 1, 1, foc ? Theme.TEXT : Theme.MUTED);
		int tx = x1 + 6 + padLeft, room = x2 - tx - 6;
		String v = f.value();
		if (v.isEmpty()) {
			g.text(Theme.ellipsize(f.placeholder, room), tx, ty, Theme.FAINT, false);
			if (foc && System.currentTimeMillis() / 500 % 2 == 0) g.fill(tx, ty - 1, tx + 1, ty + 9, Theme.TEXT);
			return;
		}
		// Uzun metinde sonu görünür kalır.
		String shown = v;
		if (f.emoji) shown = ChatEmoji.tail(v, room - 2);
		else while (!shown.isEmpty() && font().width(shown) > room - 2) shown = shown.substring(shown.offsetByCodePoints(0, 1));
		int shownW = f.emoji ? ChatEmoji.width(shown) : font().width(shown);
		// Ctrl+A: seçili metin vurgu rengiyle işaretlenir.
		if (foc && f.allSelected()) g.fill(tx - 1, ty - 2, tx + shownW + 1, ty + 10, Theme.withAlpha(fieldAccent(), 0x90));
		if (f.emoji) ChatEmoji.draw(g, shown, tx, ty, Theme.TEXT);
		else g.text(shown, tx, ty, Theme.TEXT, false);
		if (foc && System.currentTimeMillis() / 500 % 2 == 0) {
			int caret = tx + shownW;
			g.fill(caret, ty - 1, caret + 1, ty + 9, Theme.TEXT);
		}
	}

	/** İşlendiyse true. ESC işlenmemişse ekranı kapatır (üst ekrana döner). */
	public boolean keyPressed(int key, int scancode, int mods) {
		if ((menuItems != null || confirm != null) && key == Keys.ESCAPE) {
			closeOverlays();
			return true;
		}
		if (accountOpen && !accountClosing && key == Keys.ESCAPE) {
			focus(null);
			closeAccount();
			return true;
		}
		if (focused != null && fieldKey(key, mods)) return true;
		// Arkadaş tuşu menülerde de mesajları açar (son mesaj atanın sohbetiyle); yazarken harf olarak kalır.
		if (focused == null && key == PClientConfig.get().friendsKey && opensFriends()) {
			open(new PClientFriendsScreen(this, Social.takeLastIncoming()));
			return true;
		}
		// ESC her zaman burada biter: kapanmayan ekranda (ana menü) yutulur, sürüm katmanı vanilla'ya iletmez.
		if (key == Keys.ESCAPE) {
			if (shouldCloseOnEsc()) onClose();
			return true;
		}
		return false;
	}

	/** ESC ekranı kapatsın mı (ör. ana menü kapatılamaz). */
	protected boolean shouldCloseOnEsc() { return true; }

	/** Arkadaş tuşu bu ekrandan arkadaşlar ekranını açsın mı (arkadaşlar ekranının kendisinde hayır). */
	protected boolean opensFriends() { return true; }

	/** Odaktaki metin kutusuna tuş işler; işlendiyse true. */
	private boolean fieldKey(int k, int mods) {
		PcTextField f = focused;
		// AltGr, Windows'ta Ctrl+Alt olarak gelir (Türkçe klavyede @ € gibi karakterler): Ctrl kısayolu sayılmaz.
		boolean ctrl = (mods & Keys.MOD_CONTROL) != 0 && (mods & Keys.MOD_ALT) == 0, shift = (mods & Keys.MOD_SHIFT) != 0;
		switch (k) {
			case Keys.ESCAPE:
				if (f.clearOnEscape && !f.value().isEmpty()) {
					f.set("");
					return true;
				}
				focus(null);
				return false;
			case Keys.BACKSPACE:
				backspaceRepeat.press(f, ctrl, System.currentTimeMillis());
				break;
			case Keys.ENTER:
			case Keys.KP_ENTER:
				if (f.onSubmit != null) f.onSubmit.run();
				break;
			case Keys.TAB:
				if (fields.size() > 1) {
					int i = fields.indexOf(f);
					focus(fields.get(Math.floorMod(i + (shift ? -1 : 1), fields.size())));
				}
				break;
			default:
				if (ctrl && k == Keys.V) f.type(Platform.game().clipboard());
				else if (ctrl && k == Keys.C) Platform.game().setClipboard(f.value());
				else if (ctrl && k == Keys.A) f.selectAll();
				else if (ctrl && k == Keys.X) {
					Platform.game().setClipboard(f.value());
					f.set("");
				}
				// Yazı yazılırken harf tuşları kısayol olarak işlenmez; F tuşları ve benzerleri geçer.
				else return k >= Keys.SPACE && k <= 0xFF;
		}
		return true;
	}

	/**
	 * Tuş ile karakteri tek olayda veren oyunlar (1.8.9 ve 1.12.2) için: önce tuş işlenir, sonra karakter odaktaki kutuya
	 * yazılır. Kutu odaktayken tuşun "işlendi" sayılması yazmayı engellemez; yoksa . _ - gibi karakterler yazılamazdı.
	 */
	public final void keyTyped(char c, int key, int scancode, int mods) {
		PcTextField before = focused;
		if (key != Keys.UNKNOWN) keyPressed(key, scancode, mods);
		boolean shortcut = (mods & Keys.MOD_CONTROL) != 0 && (mods & Keys.MOD_ALT) == 0;
		// Tuş odağı değiştirdiyse (kısayolla yeni ekran, sekme) aynı basış yeni kutuya harf olarak düşmez.
		if (before != null && before == focused && !shortcut) charTyped(c, 0);
	}

	/** Karakter girişi (Minecraft'ın sohbet karakteri kuralı: § ve denetim karakterleri alınmaz). */
	public boolean charTyped(int codepoint, int mods) {
		if (focused != null && codepoint >= ' ' && codepoint != 127 && codepoint != '§') {
			focused.type(new String(Character.toChars(codepoint)));
			return true;
		}
		return false;
	}

	// --- Araç ipucu ---

	/** Fare bir süre aynı öğenin üstünde kalınca ipucu gösterir. */
	protected void tip(String key, String text) {
		if (!key.equals(hoverKey)) {
			hoverKey = key;
			hoverSince = System.nanoTime();
		}
		if ((System.nanoTime() - hoverSince) / 1e6 > 350) tooltip = font().split(text, 180);
	}

	protected void tipNow(String text) { tooltip = font().split(text, 180); }

	private void drawTooltip(Gfx g) {
		int w = 0;
		for (String l : tooltip) w = Math.max(w, font().width(l));
		int h = tooltip.size() * 10 + 8, x = Math.min(mouseX + 10, width - w - 14), y = Math.max(4, mouseY - h - 4);
		g.nextLayer();
		Theme.notched(g, x, y, x + w + 10, y + h, 3, 0xF20A0B10);
		g.fill(x + 3, y, x + w + 10, y + 1, Theme.accent());
		for (int i = 0; i < tooltip.size(); i++) g.text(tooltip.get(i), x + 5, y + 5 + i * 10, Theme.TEXT, false);
	}

	// --- Alt menü çubuğu ---

	private static final class DockItem {
		final String id, icon, label;
		final Runnable action;

		DockItem(String id, String icon, String label, Runnable action) {
			this.id = id;
			this.icon = icon;
			this.label = label;
			this.action = action;
		}
	}

	private DockItem nav(String id, String icon, String label, final String target) {
		return new DockItem(id, icon, label, () -> Nav.open(target, this));
	}

	private List<DockItem> dockItems() {
		// Ana menüde (dünyada değilken) çubuk sade: Sunucular ve Modüller ortadaki düğmelerde, Arkadaşlar ve
		// Kozmetikler soldaki profil panelinde. Oyun içinde (duraklatma menüsü) tüm öğeler çubukta kalır.
		boolean menu = !Platform.game().inWorld();
		List<DockItem> items = new ArrayList<>();
		items.add(nav("home", "home", L.t("dock.home"), menu ? "title" : "home"));
		if (!menu) items.add(nav("modules", "grid", L.t("dock.modules"), "modules"));
		items.add(nav("hud", "hud", L.t("dock.hud"), "hud"));
		if (!menu) items.add(nav("friends", "chat", L.t("dock.friends"), "friends"));
		items.addAll(Arrays.asList(
			nav("music", "music", L.t("module.music.name"), "music"),
			nav("themes", "image", L.t("dock.themes"), "themes"),
			nav("mods", "puzzle", L.t("dock.mods"), "mods"),
			nav("modrinth", "download", L.t("dock.modrinth"), "modrinth"),
			nav("schematics", "house", L.t("module.schematics.name"), "schematics")));
		if (!menu) items.add(nav("cosmetics", "shirt", L.t("module.cosmetics.name"), "cosmetics"));
		items.addAll(Arrays.asList(
			nav("minecraft", "grass", L.t("dock.minecraft"), "minecraft"),
			nav("settings", "gear", L.t("dock.settings"), "settings")));
		return items;
	}

	/** Bu ekran ana menü mü (ana menünün altında kapatılacak bir şey yoktur). */
	protected boolean isTitle() { return false; }

	protected void closeFromDock() {
		if (!isTitle()) onClose();
	}

	private void drawDock(Gfx g) {
		List<DockItem> items = dockItems();
		int size = 22, gap = 4, w = items.size() * (size + gap) - gap + 10, x = (width - w) / 2, y = height - size - 12;
		Theme.notched(g, x, y - 5, x + w, y + size + 5, 4, 0xD80A0B10);
		Theme.notchedOutline(g, x, y - 5, x + w, y + size + 5, 4, Theme.LINE);
		for (int i = 0; i < items.size(); i++) {
			DockItem d = items.get(i);
			int bx = x + 5 + i * (size + gap);
			// Açık sekmenin düğmesine yeniden basınca sekme kapanır.
			boolean active = d.id.equals(dock()), hov = hit(bx, y, bx + size, y + size, active ? this::closeFromDock : d.action);
			int bg = active ? Theme.withAlpha(Theme.accent(), 0x40) : hov ? 0x26FFFFFF : 0x0FFFFFFF;
			Theme.notched(g, bx, y, bx + size, y + size, 3, bg);
			if (active) Theme.notchedOutline(g, bx, y, bx + size, y + size, 3, Theme.accent());
			if (d.id.equals("modrinth")) Theme.modrinthLogo(g, bx + size / 2 - 7, y + size / 2 - 7, 14);
			else PixelIcons.drawCentered(g, d.icon, bx + size / 2, y + size / 2, 1, active || hov ? Theme.TEXT : Theme.MUTED);
			// Yeniden başlatınca uygulanacak mod değişikliği varsa Modrinth düğmesinde rozet kalır.
			int pending = d.id.equals("modrinth") ? com.patron.pclient.bridge.ModStore.pending() : 0;
			if (pending > 0) {
				String count = pending > 9 ? "9+" : Integer.toString(pending);
				int bw = Math.max(9, font().width(count) + 4);
				Theme.rounded(g, bx + size - bw + 3, y - 3, bx + size + 3, y + 6, 4, Theme.MODRINTH_GREEN);
				Theme.scaledText(g, count, bx + size - bw + 5, y - 1, 0.75f, 0xFF08110C, false);
			}
			if (hov) dockLabel(g, d.label, bx + size / 2, y - 9);
		}
	}

	private void dockLabel(Gfx g, String label, int cx, int bottom) {
		int w = Math.max(font().width(label), font().width("PClient")) + 12, h = 24, x = cx - w / 2, y = bottom - h;
		g.nextLayer();
		Theme.notched(g, x, y, x + w, y + h, 3, 0xF20A0B10);
		g.text(label, x + 6, y + 4, Theme.TEXT, false);
		Theme.scaledText(g, "PClient", x + 6, y + 15, 0.75f, Theme.FAINT, false);
	}

	// --- Hesap menüsü (sol üst) ---

	private static boolean accountOpen, accountClosing;
	/** Menünün açılma/kapanma animasyonunun başladığı an (ns). */
	private static long accountAnimAt;
	private static final float ACCOUNT_ANIM_MS = 160f;

	private void openAccount() {
		accountOpen = true;
		accountClosing = false;
		accountAnimAt = System.nanoTime();
		Accounts.clearError();
		Accounts.refresh();
		Patron.clearError();
		Patron.refresh();
	}

	private void closeAccount() {
		if (!accountOpen || accountClosing) return;
		accountClosing = true;
		accountAnimAt = System.nanoTime();
	}

	/** 0→1 açılış (kapanırken 1→0), yumuşak yavaşlayan eğri. */
	private static float accountProgress() {
		float t = Math.min(1f, (System.nanoTime() - accountAnimAt) / 1e6f / ACCOUNT_ANIM_MS);
		float eased = 1f - (1f - t) * (1f - t) * (1f - t);
		return accountClosing ? 1f - eased : eased;
	}

	/** Etkin hesabı gösterir; tıklayınca hesap değiştirme ve ekleme menüsü açılır. Ekranın sonunda çağrılır. */
	protected void accountWidget(Gfx g) {
		String name = Platform.game().playerName();
		int x = 8, y = 8, w = font().width(name) + 38, h = 20;
		boolean hov = hit(x, y, x + w, y + h, () -> {
			if (accountOpen && !accountClosing) closeAccount();
			else openAccount();
		});
		Theme.notched(g, x, y, x + w, y + h, 3, hov || accountOpen ? 0xE81A1C26 : 0xC00A0B10);
		Theme.notchedOutline(g, x, y, x + w, y + h, 3, accountOpen ? Theme.accent() : Theme.LINE);
		PixelIcons.drawCentered(g, "user", x + 11, y + h / 2, 1, Theme.accent());
		g.text(name, x + 20, y + 6, Theme.TEXT, false);
		PixelIcons.drawCentered(g, "chevron", x + w - 9, y + h / 2, 1, Theme.MUTED);
		// + düğmesi hesap yönetimini açar (ekleme, Microsoft girişi, seçme, sıralama orada).
		int px = x + w + 3;
		boolean add = hit(px, y, px + h, y + h, () -> {
			accountOpen = false;
			accountClosing = false;
			open(new PClientAccountsScreen(this));
		});
		float pulse = (float) (Math.sin(System.nanoTime() / 1e9 * 3) * 0.5 + 0.5);
		Theme.notched(g, px, y, px + h, y + h, 3, add ? Theme.accent() : Theme.withAlpha(Theme.accent(), 0x30 + (int) (pulse * 0x30)));
		Theme.notchedOutline(g, px, y, px + h, y + h, 3, Theme.accent());
		g.fill(px + 6, y + 9, px + 14, y + 11, Theme.TEXT);
		g.fill(px + 9, y + 6, px + 11, y + 14, Theme.TEXT);
		if (add) tipNow(L.t("accounts.manageTip"));
		if (accountOpen) {
			float progress = accountProgress();
			if (accountClosing && progress <= 0f) {
				accountOpen = false;
				accountClosing = false;
			} else accountMenu(g, x, y + h + 3, progress);
		}
	}

	/** Menüde gösterilen hesaplar: gizlenenler yalnızca hesap yönetiminde görünür. */
	static List<Accounts.Entry> menuAccounts(List<Accounts.Entry> all) {
		List<Accounts.Entry> out = new ArrayList<>();
		for (Accounts.Entry e : all) if (!e.hidden()) out.add(e);
		return out;
	}

	/** Menüde aynı anda görünen en çok hesap; fazlası tekerlekle kaydırılır. */
	private static final int MENU_ROWS = 6;
	private static int accountScroll;
	private int accountListX1 = -1, accountListX2, accountListY1, accountListY2;

	/** Hesap menüsü açıkken ve fare listedeyse tekerlek listeyi kaydırır. */
	protected boolean scrollAccountMenu(double x, double y, double v) {
		if (!accountOpen || accountClosing || x < accountListX1 || x >= accountListX2 || y < accountListY1 || y >= accountListY2) return false;
		int max = Math.max(0, menuAccounts(Accounts.list()).size() - MENU_ROWS);
		accountScroll = Math.max(0, Math.min(max, accountScroll - (int) Math.signum(v)));
		return true;
	}

	private void accountMenu(Gfx g, int x, int y, float progress) {
		// Kapanırken tıklamalar menüye gitmez.
		if (!accountClosing) hit(0, 0, width, height, this::closeAccount);
		boolean inWorld = Platform.game().inWorld(), reachable = Accounts.reachable();
		List<Accounts.Entry> list = menuAccounts(Accounts.list());
		int w = 196, rowH = 20, rows = Math.min(MENU_ROWS, Math.max(1, list.size()));
		accountScroll = Math.max(0, Math.min(accountScroll, list.size() - rows));
		int h = 8 + rows * rowH + 4;
		if (reachable) h += 24;
		if (!reachable || inWorld) h += 14;
		String error = Accounts.error();
		List<String> errorLines = error == null ? Collections.<String>emptyList() : font().split(error, w - 16);
		h += errorLines.size() * 10;
		// Üstte PatronLauncher hesabı bölümü.
		int patronH = patronHeight();
		h += patronH;
		g.nextLayer();
		// Açılış: menü yukarıdan aşağı açılır ve hafifçe kayar; kapanış tersi.
		int shown = Math.max(1, Math.round(h * progress));
		y -= Math.round((1f - progress) * 6);
		g.scissor(x - 1, y - 1, x + w + 1, y + shown + 1);
		Theme.notched(g, x, y, x + w, y + h, 5, 0xF60A0B10);
		Theme.notchedOutline(g, x, y, x + w, y + h, 5, Theme.LINE_STRONG);
		if (!accountClosing) hit(x, y, x + w, y + h, () -> {});
		int x1 = x + 6, x2 = x + w - 6;
		patronSection(g, x1, y + 6, x2);
		int top = y + patronH;
		int ry = top + 6;
		if (list.isEmpty()) g.text(L.t(reachable ? "account.empty" : "account.launcher"), x1 + 2, ry + 6, Theme.MUTED, false);
		UUID current = Platform.game().playerUuid();
		accountListX1 = x1;
		accountListX2 = x2;
		accountListY1 = ry;
		accountListY2 = ry + rows * rowH;
		for (int i = 0; i < rows && i + accountScroll < list.size(); i++) {
			final Accounts.Entry a = list.get(i + accountScroll);
			boolean on = a.uuid().equals(current), enabled = !on && !inWorld && !Accounts.busy();
			boolean hov = enabled ? hit(x1, ry, x2, ry + rowH - 2, () -> Accounts.select(a.id())) : hover(x1, ry, x2, ry + rowH - 2);
			Theme.notched(g, x1, ry, x2, ry + rowH - 2, 3, on ? Theme.withAlpha(Theme.accent(), 0x2E) : hov && enabled ? 0x1EFFFFFF : 0x08FFFFFF);
			SkinHeads.draw(g, a, x1 + 3, ry + 2, 14);
			String tag = L.up(a.microsoft() ? "account.microsoft" : "account.local");
			int tagW = (int) Math.ceil(font().width(tag) * 0.7f);
			g.text(Theme.ellipsize(a.name(), x2 - x1 - 26 - tagW), x1 + 20, ry + 5, on ? Theme.TEXT : Theme.MUTED, false);
			Theme.scaledText(g, tag, x2 - 5 - tagW, ry + 6, 0.7f, a.microsoft() ? 0xFF57B6FF : Theme.FAINT, false);
			ry += rowH;
		}
		// Kaydırılabilir liste: sağda ince kaydırma çubuğu.
		if (list.size() > rows) {
			int trackH = rows * rowH - 2, thumbH = Math.max(8, trackH * rows / list.size());
			int thumbY = top + 6 + (trackH - thumbH) * accountScroll / Math.max(1, list.size() - rows);
			g.fill(x2 + 2, thumbY, x2 + 4, thumbY + thumbH, Theme.LINE_STRONG);
		}
		ry = top + 8 + rows * rowH;
		for (String line : errorLines) {
			g.text(line, x1 + 2, ry, 0xFFE5A04D, false);
			ry += 10;
		}
		if (!reachable) {
			if (!list.isEmpty()) g.text(Theme.ellipsize(L.t("account.launcher"), x2 - x1), x1 + 2, ry + 2, 0xFFE5A04D, false);
			g.endScissor();
			return;
		}
		if (inWorld) {
			g.text(Theme.ellipsize(L.t("account.inWorld"), x2 - x1), x1 + 2, ry + 2, Theme.MUTED, false);
			ry += 14;
		}
		if (button(g, x1, ry, x2, ry + 20, L.up("accounts.manage"), Style.GHOST, () -> {
			accountOpen = false;
			accountClosing = false;
			open(new PClientAccountsScreen(this));
		})) tipNow(L.t("accounts.manageTip"));
		g.endScissor();
	}

	/** PatronLauncher hesabı bölümünün yüksekliği (başlık + satır + ayırıcı). */
	private int patronHeight() {
		int h = 12 + 22 + 8;
		if (Patron.state() == Patron.State.PENDING) h += 24;
		if (Patron.error() != null) h += 10;
		return h;
	}

	/**
	 * Menünün en üstünde PatronLauncher hesabı (site hesabı): girişli ise ad + profil, bekliyorsa kod,
	 * değilse "PatronLauncher hesabıyla giriş yap" (launcher tarayıcıda onay sayfasını açar).
	 */
	private void patronSection(Gfx g, int x1, int y, int x2) {
		Theme.scaledText(g, L.up("patron.title"), x1 + 2, y, 0.7f, Theme.FAINT, false);
		int ry = y + 10;
		Patron.State st = Patron.state();
		int accent = Theme.accent();
		if (st == Patron.State.SIGNED_IN) {
			Theme.notched(g, x1, ry, x2, ry + 20, 3, 0x183DDC84);
			Theme.notchedOutline(g, x1, ry, x2, ry + 20, 3, 0x553DDC84);
			String n = Patron.name() == null ? "?" : Patron.name();
			// Baş harf yerine PatronLauncher'ın piksel logosu (Microsoft düğmesindeki logo gibi).
			Theme.logo(g, x1 + 4, ry + 3, 14);
			String label = L.up("patron.profile");
			int bw = font().width(label) + 10;
			g.text(Theme.ellipsize(n, x2 - x1 - bw - 30), x1 + 21, ry + 6, Theme.TEXT, false);
			button(g, x2 - bw - 2, ry + 2, x2 - 2, ry + 18, label, Style.GHOST, Patron::openProfile);
		} else if (st == Patron.State.PENDING) {
			Theme.notched(g, x1, ry, x2, ry + 20, 3, 0x18FFB454);
			Theme.notchedOutline(g, x1, ry, x2, ry + 20, 3, 0x55FFB454);
			String c = Patron.code() == null ? "…" : Patron.code();
			g.text(L.t("patron.code"), x1 + 5, ry + 6, Theme.MUTED, false);
			g.text(c, x2 - 5 - font().width(c), ry + 6, 0xFFFFB454, false);
			ry += 24;
			int mid = (x1 + x2) / 2;
			button(g, x1, ry, mid - 2, ry + 18, L.up("patron.reopen"), Style.SECONDARY, Patron::reopen);
			button(g, mid + 2, ry, x2, ry + 18, L.up("account.cancel"), Style.GHOST, Patron::cancel);
		} else {
			boolean hov = hit(x1, ry, x2, ry + 20, Patron::login);
			Theme.notched(g, x1, ry, x2, ry + 20, 3, hov ? accent : Theme.withAlpha(accent, 0xC8));
			Theme.notchedOutline(g, x1, ry, x2, ry + 20, 3, accent);
			PixelIcons.drawCentered(g, "user", x1 + 11, ry + 10, 1, Theme.TEXT);
			g.text(Theme.ellipsize(L.t(Patron.busy() ? "patron.opening" : "patron.login"), x2 - x1 - 26), x1 + 21, ry + 6, Theme.TEXT, false);
		}
		ry += 22;
		if (Patron.error() != null) {
			g.text(Theme.ellipsize(L.t("patron.error"), x2 - x1), x1 + 2, ry, 0xFFE5A04D, false);
			ry += 10;
		}
		g.fill(x1, ry + 2, x2, ry + 3, Theme.LINE);
	}

	/** Microsoft'un dört kareli logosuyla giriş düğmesi; tarayıcıda doğrudan giriş sayfası açılır. */
	protected void microsoftButton(Gfx g, int x1, int y1, int x2, int y2, Runnable action) {
		boolean hov = action != null && hit(x1, y1, x2, y2, action);
		Theme.notched(g, x1, y1, x2, y2, 3, hov ? 0xFF2B2F3A : 0xFF20232C);
		Theme.notchedOutline(g, x1, y1, x2, y2, 3, hov ? 0xFF57B6FF : Theme.LINE_STRONG);
		int lx = x1 + 7, ly = y1 + 5;
		g.fill(lx, ly, lx + 4, ly + 4, 0xFFF25022);
		g.fill(lx + 5, ly, lx + 9, ly + 4, 0xFF7FBA00);
		g.fill(lx, ly + 5, lx + 4, ly + 9, 0xFF00A4EF);
		g.fill(lx + 5, ly + 5, lx + 9, ly + 9, 0xFFFFB900);
		g.text(Theme.ellipsize(L.t("account.msLogin"), x2 - lx - 16), lx + 15, y1 + 6, Theme.TEXT, false);
	}

	// --- Açılır menü (sağ tık / "⋯") ve onay penceresi: Discord tarzı, tüm ekranlarda ortak ---

	/** Menü öğesi; label null ise ayırıcı çizgi. */
	public static final class MenuItem {
		private final String icon, label;
		private final Runnable run;
		private final boolean danger;

		public MenuItem(String icon, String label, Runnable run, boolean danger) {
			this.icon = icon;
			this.label = label;
			this.run = run;
			this.danger = danger;
		}

		public static MenuItem sep() { return new MenuItem(null, null, null, false); }

		public String icon() { return icon; }

		public String label() { return label; }

		public Runnable run() { return run; }

		public boolean danger() { return danger; }
	}

	private static final class Confirm {
		final String icon, title, text, ok;
		final Runnable run;

		Confirm(String icon, String title, String text, String ok, Runnable run) {
			this.icon = icon;
			this.title = title;
			this.text = text;
			this.ok = ok;
			this.run = run;
		}
	}

	private List<MenuItem> menuItems;
	private int menuX, menuY;
	private long menuAt;
	private Confirm confirm;
	private long confirmAt;
	private boolean overlayDrawing;

	/** Fare konumunda (ya da bir düğmenin altında) menü açar; ekrana sığmazsa içeri kayar. */
	protected void openMenu(int x, int y, List<MenuItem> items) {
		menuItems = new ArrayList<>(items);
		menuX = x;
		menuY = y;
		menuAt = System.nanoTime();
		focus(null);
	}

	/** Tehlikeli işlemler (engelle, çıkar) için ortadaki onay penceresi. */
	protected void askConfirm(String icon, String title, String text, String ok, Runnable run) {
		menuItems = null;
		confirm = new Confirm(icon, title, text, ok, run);
		confirmAt = System.nanoTime();
		focus(null);
	}

	protected boolean overlayOpen() { return menuItems != null || confirm != null; }

	protected void closeOverlays() {
		menuItems = null;
		confirm = null;
	}

	private static float easeOut(long since, float ms) {
		float t = Math.min(1f, (System.nanoTime() - since) / 1e6f / ms);
		return 1f - (1f - t) * (1f - t) * (1f - t);
	}

	private void drawMenu(Gfx g) {
		List<MenuItem> items = menuItems;
		int rowH = 17, sepH = 7, w = 0, h = 6;
		for (MenuItem it : items) {
			if (it.label() == null) h += sepH;
			else {
				w = Math.max(w, font().width(it.label()));
				h += rowH;
			}
		}
		w += 34;
		int x = Math.max(4, Math.min(menuX, width - w - 4)), y = menuY + h > height - 4 ? Math.max(4, menuY - h) : menuY;
		g.nextLayer();
		// Menünün dışına tıklama (sol ya da sağ) menüyü kapatır; öğeler bundan sonra kaydedildiği için önce onlar denenir.
		hit(0, 0, width, height, this::closeOverlays, this::closeOverlays);
		float p = easeOut(menuAt, 140);
		int shown = Math.max(1, Math.round(h * p));
		g.scissor(x - 1, y - 1, x + w + 1, y + shown + 1);
		Theme.notched(g, x, y, x + w, y + h, 4, 0xF80B0C12);
		Theme.notchedOutline(g, x, y, x + w, y + h, 4, Theme.LINE_STRONG);
		g.fill(x + 4, y, x + 22, y + 1, Theme.accent());
		hit(x, y, x + w, y + h, () -> {}, () -> {});
		int ry = y + 3;
		for (MenuItem it : items) {
			if (it.label() == null) {
				g.fill(x + 6, ry + 3, x + w - 6, ry + 4, Theme.LINE);
				ry += sepH;
				continue;
			}
			final MenuItem item = it;
			boolean hov = hit(x + 3, ry, x + w - 3, ry + rowH, () -> {
				closeOverlays();
				item.run().run();
			});
			int danger = 0xFFFF7A8A;
			if (hov) Theme.notched(g, x + 3, ry, x + w - 3, ry + rowH, 2, it.danger() ? 0x38E5484D : 0x1EFFFFFF);
			int color = it.danger() ? danger : hov ? Theme.TEXT : 0xFFD7DBE4;
			if (it.icon() != null) PixelIcons.drawCentered(g, it.icon(), x + 12, ry + rowH / 2, 1, it.danger() ? danger : hov ? Theme.TEXT : Theme.MUTED);
			g.text(it.label(), x + 23, ry + 5, color, false);
			ry += rowH;
		}
		g.endScissor();
	}

	private void drawConfirm(Gfx g) {
		final Confirm c = confirm;
		float p = easeOut(confirmAt, 200);
		g.nextLayer();
		g.fill(0, 0, width, height, Theme.withAlpha(0xFF04050A, (int) (0xB4 * p)));
		// Pencerenin dışına tıklamak vazgeçer.
		hit(0, 0, width, height, this::closeOverlays, this::closeOverlays);
		int w = Math.min(270, width - 40);
		List<String> lines = font().split(c.text, w - 28);
		List<String> titleLines = font().split(c.title, w - 28);
		int h = 14 + 26 + 8 + titleLines.size() * 11 + 6 + lines.size() * 10 + 14 + 20 + 14;
		int x = (width - w) / 2, y = (height - h) / 2 + Math.round((1 - p) * 8);
		Theme.notched(g, x, y, x + w, y + h, 7, 0xFA101219);
		Theme.notchedOutline(g, x, y, x + w, y + h, 7, Theme.LINE_STRONG);
		for (int i = 0; i < 7; i++) g.fill(x + 7 - i, y + i, x + 8 - i, y + i + 1, Theme.accent());
		g.fill(x + 7, y, x + 40, y + 1, Theme.accent());
		hit(x, y, x + w, y + h, () -> {}, () -> {});
		int ix = x + 14, iy = y + 14;
		Theme.notched(g, ix, iy, ix + 26, iy + 26, 3, Theme.withAlpha(Theme.accent(), 0x36));
		Theme.notchedOutline(g, ix, iy, ix + 26, iy + 26, 3, Theme.withAlpha(Theme.accent(), 0x80));
		PixelIcons.drawCentered(g, c.icon, ix + 13, iy + 13, 1, Theme.accent());
		int ty = iy + 26 + 8;
		for (String l : titleLines) {
			g.text(l, x + 14, ty, Theme.TEXT, false);
			ty += 11;
		}
		ty += 6;
		for (String l : lines) {
			g.text(l, x + 14, ty, Theme.MUTED, false);
			ty += 10;
		}
		String cancel = L.t("friends.cancelBtn");
		int by = y + h - 14 - 20, okW = Math.max(70, font().width(c.ok) + 24), cancelW = Math.max(64, font().width(cancel) + 20);
		button(g, x + w - 14 - okW, by, x + w - 14, by + 20, L.upper(c.ok), Style.DANGER, () -> {
			closeOverlays();
			c.run.run();
		});
		button(g, x + w - 14 - okW - 6 - cancelW, by, x + w - 14 - okW - 6, by + 20, L.upper(cancel), Style.GHOST, this::closeOverlays);
	}

	// --- Kayan vurgulu seçim (Herkes / Arkadaşlar / Kimse) ---

	private final Map<String, Float> segmentPos = new HashMap<>();

	/** Eşit parçalı seçim; seçili parçanın arkasındaki vurgu yumuşakça kayar. */
	protected void segmented(Gfx g, int x1, int y1, int x2, int y2, String id, String[] labels, final int selected, final IntConsumer pick) {
		int n = labels.length;
		Float stored = segmentPos.get(id);
		float cur = stored != null ? stored : (float) selected;
		cur += (selected - cur) * Math.min(1f, dt * 14f);
		if (Math.abs(selected - cur) < 0.002f) cur = selected;
		segmentPos.put(id, cur);
		Theme.notched(g, x1, y1, x2, y2, 3, 0x40000000);
		Theme.notchedOutline(g, x1, y1, x2, y2, 3, Theme.LINE);
		float segW = (x2 - x1 - 4) / (float) n;
		int tx = Math.round(x1 + 2 + cur * segW);
		Theme.notched(g, tx, y1 + 2, Math.round(tx + segW), y2 - 2, 2, Theme.accent());
		g.fill(tx + 2, y1 + 2, Math.round(tx + segW) - 2, y1 + 3, 0x40FFFFFF);
		for (int i = 0; i < n; i++) {
			int sx1 = Math.round(x1 + 2 + i * segW), sx2 = Math.round(x1 + 2 + (i + 1) * segW);
			final int idx = i;
			boolean hov = hit(sx1, y1, sx2, y2, () -> {
				if (idx != selected) pick.accept(idx);
			});
			boolean on = i == selected;
			String label = Theme.ellipsize(labels[i], sx2 - sx1 - 6);
			g.text(label, (sx1 + sx2) / 2 - font().width(label) / 2, (y1 + y2) / 2 - 4, on ? Theme.TEXT : hov ? 0xFFE9ECF2 : Theme.MUTED, false);
		}
	}

	// --- Ortak kontroller ---

	public enum Style { PRIMARY, SECONDARY, GHOST, DANGER }

	protected boolean button(Gfx g, int x1, int y1, int x2, int y2, String label, Style style, Runnable action) {
		boolean hov = action != null && hit(x1, y1, x2, y2, action);
		int accent = style == Style.DANGER ? 0xFFE5484D : Theme.accent();
		int bg;
		switch (style) {
			case PRIMARY:
			case DANGER:
				bg = hov ? Theme.mix(accent, 0xFFFFFFFF, 0.15f) : accent;
				break;
			case SECONDARY:
				bg = hov ? Theme.OFF_HOVER : Theme.OFF;
				break;
			default:
				bg = hov ? 0x1EFFFFFF : 0x00000000;
		}
		Theme.notched(g, x1, y1, x2, y2, 3, bg);
		if (style == Style.GHOST) Theme.notchedOutline(g, x1, y1, x2, y2, 3, hov ? Theme.LINE_STRONG : Theme.LINE);
		int color = style == Style.PRIMARY || style == Style.DANGER || hov ? Theme.TEXT : Theme.MUTED;
		fittedLabel(g, label, x1, y1, x2, y2, color);
		return hov;
	}

	/** Etiketi düğmeye sığdırır: önce harf aralığını kaldırır, yine sığmazsa küçültür. */
	protected void fittedLabel(Gfx g, String label, int x1, int y1, int x2, int y2, int color) {
		int room = x2 - x1 - 10, cx = (x1 + x2) / 2, cy = (y1 + y2) / 2 - 4;
		if (Theme.spacedWidth(label, 1) <= room) {
			Theme.spacedCentered(g, label, cx, cy, color, 1);
			return;
		}
		int w = font().width(label);
		float scale = Math.min(1f, room / (float) w);
		Theme.scaledText(g, label, cx - w * scale / 2f, cy + (1 - scale) * 4, scale, color, false);
	}

	protected boolean iconButton(Gfx g, int x, int y, int size, String icon, Runnable action) {
		boolean hov = hit(x, y, x + size, y + size, action);
		Theme.notched(g, x, y, x + size, y + size, 3, hov ? 0x2EFFFFFF : 0x12FFFFFF);
		PixelIcons.drawCentered(g, icon, x + size / 2, y + size / 2, 1, hov ? Theme.TEXT : Theme.MUTED);
		return hov;
	}

	/** Aç/kapat anahtarı (24x12). */
	protected void toggleSwitch(Gfx g, int x, int y, boolean on, Runnable action) {
		boolean hov = hit(x - 2, y - 2, x + 26, y + 14, action);
		int track = on ? Theme.accent() : hov ? Theme.OFF_HOVER : Theme.OFF;
		g.fill(x, y, x + 24, y + 12, track);
		int kx = on ? x + 13 : x + 1;
		g.fill(kx, y + 1, kx + 10, y + 11, on ? 0xFFFFFFFF : 0xFF8A8F9C);
	}

	/** Paletten renk seçici; seçili olan beyaz çerçeveli. */
	protected void swatches(Gfx g, int rightX, int y, int[] colors, int selected, final IntConsumer pick) {
		int s = 11, gap = 3, x = rightX - colors.length * (s + gap) + gap;
		for (int i = 0; i < colors.length; i++) {
			final int c = colors[i];
			int sx = x + i * (s + gap);
			boolean hov = hit(sx - 1, y - 1, sx + s + 1, y + s + 1, () -> pick.accept(c));
			if (c == selected || hov) g.outline(sx - 2, y - 2, s + 4, s + 4, c == selected ? 0xFFFFFFFF : Theme.LINE_STRONG);
			g.fill(sx, y, sx + s, y + s, c);
		}
	}

	/** Çerçeve paneli konumu (frame ile hesaplanır). */
	protected int fx, fy, fw, fh;
	protected static final int FRAME_HEADER = 28;

	/** Ortalanmış ana panel ve başlık satırı (logo, başlık, kapat düğmesi). */
	protected void frame(Gfx g, int maxW, int maxH, String title) {
		placeFrame(maxW, maxH);
		panel(g, fx, fy, fx + fw, fy + fh);
		g.fill(fx + 1, fy + FRAME_HEADER, fx + fw - 1, fy + FRAME_HEADER + 1, Theme.LINE);
		Theme.logo(g, fx + 14, fy + 7, 14);
		Theme.spaced(g, title, fx + 34, fy + 10, Theme.TEXT, 2);
		if (iconButton(g, fx + fw - 26, fy + 6, 16, parent != null ? "back" : "close", this::onClose)) tipNow(L.t(parent != null ? "common.back" : "common.close"));
	}

	/** Paneli alt menünün üstünde ortalar; kendi çerçevesini çizen ekranlar da kullanır. */
	protected void placeFrame(int maxW, int maxH) {
		fw = Math.min(width - 24, maxW);
		int avail = height - 46 - 8;
		fh = Math.min(avail - 8, maxH);
		fx = (width - fw) / 2;
		fy = 8 + Math.max(0, (avail - fh) / 2);
	}

	/** Metin kutusu odak rengi. */
	protected int fieldAccent() { return Theme.accent(); }

	/** Ana panel: kesik köşeli koyu zemin, ince çerçeve ve sol üst kesikte vurgu çizgisi. */
	protected void panel(Gfx g, int x1, int y1, int x2, int y2) {
		Theme.notched(g, x1, y1, x2, y2, 8, Theme.PANEL);
		Theme.notchedOutline(g, x1, y1, x2, y2, 8, Theme.LINE_STRONG);
		for (int i = 0; i < 8; i++) g.fill(x1 + 8 - i, y1 + i, x1 + 9 - i, y1 + i + 1, Theme.accent());
		g.fill(x1 + 8, y1, x1 + 40, y1 + 1, Theme.accent());
	}
}
