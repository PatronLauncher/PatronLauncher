package com.patron.pclient.gui;

import com.patron.pclient.util.Strings;
import com.patron.pclient.platform.Gfx;
import com.patron.pclient.platform.Platform;
import com.patron.pclient.platform.ScreenRef;
import com.patron.pclient.L;
import com.patron.pclient.bridge.Patron;
import com.patron.pclient.bridge.Social;
import java.util.ArrayList;
import java.util.List;

/**
 * Oyun içi arkadaşlar ve mesajlar (Essential tarzı): solda arkadaş ekleme, arkadaşlar (çevrimiçi / ne oynuyor),
 * istekler ve gizlilik; sağda canlı sohbet. Veriler site hesabından gelir; site ve launcher'la aynı kutudur.
 * Discord gibi: satıra sağ tık (ya da "⋯") mesaj, profil, sessize alma, sohbeti kapatma, kopyalama, çıkarma ve engelleme.
 */
public final class PClientFriendsScreen extends PcScreen {
	private enum Tab { FRIENDS, REQUESTS, PRIVACY }

	private Tab tab = Tab.FRIENDS;
	/** Sol listenin kaydırması (gizlilik kartları ve uzun arkadaş listesi panele sığmayabilir). */
	private int listScroll, listMax, listX1, listX2, listTop, listBottomY;
	private final PcTextField addField = new PcTextField(16, L.t("friends.addPlaceholder")).onSubmit(this::addFriend);
	private final PcTextField msgField = new PcTextField(500, L.t("friends.placeholder")).emoji().onSubmit(this::sendMessage);
	/** Gizlilik kartında "Kaydedildi" işaretinin gösterildiği ayar ve an. */
	private String savedKey;
	private long savedAt;
	/** Bildirilen mesaj (açıkken bildir penceresi çizilir), seçilen sebep ve not. */
	private Social.Message reporting;
	private String reportReason;
	private final PcTextField reportNote = new PcTextField(300, L.t("friends.reportNote"));
	private static final String[] REASONS = { "spam", "harassment", "hate", "sexual", "scam", "threat", "personal", "other" };
	/** GIF seçici açık mı, arama kutusu ve sonuçlar. */
	private boolean gifOpen;
	/** Emoji seçici açık mı ve kaydırması. */
	private boolean emojiOpen;
	/** Emoji butonunun simgesi (🙂). */
	private static final String SMILE = new String(Character.toChars(0x1F642));
	private int emojiScroll;
	/** Mesaj alanının kaydırması (alttan, piksel), sınırı ve tekerlek alanı; sohbet değişince sıfırlanır. */
	private int msgScroll, msgMax, msgX1, msgX2, msgY1, msgY2;
	private String msgFor;
	private final PcTextField gifField = new PcTextField(60, L.t("friends.gifSearch")).onSubmit(this::searchGifs);
	private int gifScroll;

	public PClientFriendsScreen(ScreenRef parent) {
		super("title.friends", parent);
		addField.allow(c -> Character.isLetterOrDigit(c) && c < 128 || c == '_');
	}

	/** Ana menüdeki profil panelinden doğrudan bir sohbete açılır. */
	public PClientFriendsScreen(ScreenRef parent, String chatWith) {
		this(parent);
		if (chatWith != null) Social.open(chatWith);
	}

	@Override protected String dock() { return "friends"; }

	@Override protected boolean opensFriends() { return false; }

	@Override protected void init() {
		super.init();
		Social.screenOpen = true;
		Social.start();
		Social.refreshAll();
		Patron.refresh();
		if (Social.active() != null) Social.open(Social.active());
	}

	@Override public void removed() {
		Social.screenOpen = false;
		reporting = null;
		gifOpen = false;
		emojiOpen = false;
		ChatGifs.clear();
		super.removed();
	}

	@Override public boolean keyPressed(int key, int scancode, int mods) {
		if (key == com.patron.pclient.platform.Keys.ESCAPE && (reporting != null || gifOpen || emojiOpen) && !overlayOpen()) {
			reporting = null;
			gifOpen = false;
			emojiOpen = false;
			focus(null);
			return true;
		}
		if (key == com.patron.pclient.platform.Keys.ESCAPE && Social.replyTo() != null && !overlayOpen() && isFocused(msgField)) {
			Social.reply(null);
			return true;
		}
		return super.keyPressed(key, scancode, mods);
	}

	@Override public boolean mouseScrolled(double x, double y, double h, double v) {
		if (gifOpen && reporting == null && !overlayOpen()) {
			gifScroll = Math.max(0, gifScroll - (int) Math.round(v * 24));
			return true;
		}
		if (emojiOpen && reporting == null && !overlayOpen()) {
			emojiScroll = Math.max(0, emojiScroll - (int) Math.round(v * 20));
			return true;
		}
		if (!overlayOpen() && reporting == null && x >= msgX1 && x < msgX2 && y >= msgY1 && y < msgY2) {
			msgScroll = Math.max(0, Math.min(msgMax, msgScroll + (int) Math.round(v * 24)));
			return true;
		}
		if (!overlayOpen() && reporting == null && x >= listX1 && x < listX2 + 6 && y >= listTop && y < listBottomY) {
			listScroll = Math.max(0, Math.min(listMax, listScroll - (int) Math.round(v * 22)));
			return true;
		}
		return super.mouseScrolled(x, y, h, v);
	}

	private void addFriend() {
		String name = Strings.strip(addField.value());
		if (name.length() < 3) return;
		Social.friendAction("request", name);
		addField.set("");
	}

	private void sendMessage() {
		String text = Strings.strip(msgField.value());
		if (text.isEmpty()) return;
		Social.send(text);
		msgField.set("");
	}

	@Override protected void draw(Gfx g, int mx, int my) {
		frame(g, 620, 360, L.up("friends.title"));
		int top = fy + FRAME_HEADER + 8, bottom = fy + fh - 10;
		// Canlı bağlantı göstergesi (başlıkta).
		g.fill(fx + fw - 44, fy + 12, fx + fw - 38, fy + 18, Social.live() ? 0xFF3DDC84 : 0xFFFFB454);
		if (hover(fx + fw - 48, fy + 8, fx + fw - 34, fy + 22)) tipNow(L.t(Social.live() ? "friends.live" : "friends.connecting"));

		if (!Social.signedIn() || Patron.state() != Patron.State.SIGNED_IN) {
			signInPrompt(g, top, bottom);
			return;
		}
		int lx1 = fx + 10, lx2 = fx + 10 + Math.min(220, fw / 2 - 20);
		left(g, lx1, top, lx2, bottom);
		right(g, lx2 + 10, top, fx + fw - 10, bottom);
		if (gifOpen && Social.active() != null && reporting == null) gifPicker(g, lx2 + 10, top, fx + fw - 10, bottom);
		if (emojiOpen && Social.active() != null && reporting == null) emojiPicker(g, lx2 + 10, top, fx + fw - 10, bottom);
		if (reporting != null) reportDialog(g);
	}

	private void signInPrompt(Gfx g, int top, int bottom) {
		int cx = fx + fw / 2, y = top + (bottom - top) / 2 - 40;
		PixelIcons.drawCentered(g, "chat", cx, y, 3, Theme.accent());
		y += 26;
		for (String l : font().split(L.t("friends.signin"), fw - 80)) {
			g.text(l, cx - font().width(l) / 2, y, Theme.TEXT, false);
			y += 11;
		}
		y += 8;
		int bw = Math.min(fw - 80, font().width(L.t("patron.login")) + 40);
		Patron.State st = Patron.state();
		if (st == Patron.State.PENDING) {
			String code = L.t("patron.code") + ": " + (Patron.code() == null ? "…" : Patron.code());
			g.text(code, cx - font().width(code) / 2, y + 5, 0xFFFFB454, false);
			y += 20;
			button(g, cx - bw / 2, y, cx + bw / 2, y + 20, L.up("patron.reopen"), Style.SECONDARY, Patron::reopen);
		} else if (st == Patron.State.SIGNED_IN || !Patron.known()) {
			String w = L.t("friends.connecting");
			g.text(w, cx - font().width(w) / 2, y + 5, Theme.MUTED, false);
		} else {
			button(g, cx - bw / 2, y, cx + bw / 2, y + 22, L.t(Patron.busy() ? "patron.opening" : "patron.login"), Style.PRIMARY, Patron::login);
		}
	}

	// --- Menü ve onay (Discord tarzı) ---

	private void confirmBlock(String username, String display) {
		askConfirm("lock", L.t("friends.blockTitle", display), L.t("friends.blockText"), L.t("friends.block"),
			() -> Social.friendAction("block", username));
	}

	private void confirmRemove(String username, String display) {
		askConfirm("trash", L.t("friends.removeTitle", display), L.t("friends.removeText"), L.t("friends.remove"),
			() -> Social.friendAction("remove", username));
	}

	// --- Arkadaşın sunucusuna katılma ---

	/** Arkadaş bir sunucudaysa adresi; değilse (ya da engelliyse) null. */
	private static String friendServer(Social.Person f) {
		if (f == null || f.blocked() || f.presence() == null) return null;
		String a = f.presence().server();
		return a != null && Platform.game().isValidAddress(a) ? a : null;
	}

	private static boolean alreadyOn(String address) {
		String cur = Platform.game().currentServer();
		return cur != null && cur.equalsIgnoreCase(address);
	}

	/** Bir dünyadaysa önce sorar (dünya kaydedilip çıkılır), sonra arkadaşın sunucusuna bağlanır. */
	void joinFriend(Social.Person f) {
		final String address = friendServer(f);
		if (address == null || alreadyOn(address)) return;
		Runnable go = () -> {
			if (Platform.game().inWorld()) Platform.game().disconnect();
			Platform.game().connect(address, this);
		};
		if (!Platform.game().inWorld()) go.run();
		else askConfirm("server", L.t("friends.joinTitle", address), L.t(Platform.game().isLocalServer() ? "friends.joinTextWorld" : "friends.joinTextServer"), L.t("friends.join"), go);
	}

	/** Bir oyuncu için seçenekler (arkadaş satırı, sohbet satırı ve sohbet başlığı ortak). */
	private List<MenuItem> personMenu(String username, String display) {
		Social.Person f = Social.friend(username);
		boolean blocked = Social.isBlocked(username), muted = Social.isMuted(username);
		List<MenuItem> items = new ArrayList<>();
		if (!blocked) items.add(new MenuItem("chat", L.t("friends.message"), () -> Social.open(username), false));
		String server = friendServer(f);
		if (server != null && !alreadyOn(server)) items.add(new MenuItem("server", L.t("friends.joinServer"), () -> joinFriend(f), false));
		items.add(new MenuItem("user", L.t("friends.profile"), () -> Social.openProfile(username), false));
		items.add(new MenuItem("volume", L.t(muted ? "friends.unmute" : "friends.mute"), () -> Social.setPref(username, !muted, null), false));
		if (Social.chat(username) != null) items.add(new MenuItem("close", L.t("friends.closeChat"), () -> Social.setPref(username, null, true), false));
		items.add(new MenuItem("list", L.t("friends.copyName"), () -> Social.copyName(username), false));
		items.add(MenuItem.sep());
		if (f != null) items.add(new MenuItem("trash", L.t("friends.remove"), () -> confirmRemove(username, display), true));
		items.add(blocked
			? new MenuItem("lock", L.t("friends.unblock"), () -> Social.friendAction("unblock", username), false)
			: new MenuItem("lock", L.t("friends.block"), () -> confirmBlock(username, display), true));
		return items;
	}

	private Runnable menuAtMouse(String username, String display) {
		return () -> openMenu(mouseX, mouseY, personMenu(username, display));
	}

	/** Satırın sağındaki "⋯" düğmesi; menüyü düğmenin altında açar. */
	private void moreButton(Gfx g, int x, int y, String username, String display) {
		boolean hov = hit(x, y, x + 14, y + 14, () -> openMenu(x, y + 16, personMenu(username, display)));
		Theme.notched(g, x, y, x + 14, y + 14, 2, hov ? 0x2EFFFFFF : 0x00000000);
		int c = hov ? Theme.TEXT : Theme.MUTED;
		for (int i = 0; i < 3; i++) g.fill(x + 3 + i * 3, y + 6, x + 5 + i * 3, y + 8, c);
		if (hov) tipNow(L.t("friends.more"));
	}

	/** Küçük etiket (ör. ENGELLENDİ); döner: etiketin sol kenarı. */
	private int tag(Gfx g, int right, int y, String text, int color) {
		String t = L.upper(text);
		int w = (int) Math.ceil(font().width(t) * 0.7f) + 8, left = right - w;
		Theme.notched(g, left, y, right, y + 10, 2, Theme.withAlpha(color, 0x26));
		Theme.notchedOutline(g, left, y, right, y + 10, 2, Theme.withAlpha(color, 0x80));
		Theme.scaledText(g, t, left + 4, y + 2, 0.7f, color, false);
		return left;
	}

	// --- Mesaj menüsü (yanıtla, kopyala, bildir, sil) ---

	private List<MenuItem> messageMenu(Social.Message m) {
		List<MenuItem> items = new ArrayList<>();
		if (m.deleted()) return items;
		if (Social.canSend() && !Social.muted()) items.add(new MenuItem("reply", L.t("friends.reply"), () -> {
			Social.reply(m);
			focus(msgField);
		}, false));
		if (!m.body().isEmpty()) items.add(new MenuItem("copy", L.t("friends.copyMsg"), () -> Social.copyText(m.body()), false));
		if (!items.isEmpty()) items.add(MenuItem.sep());
		if (m.mine()) items.add(new MenuItem("trash", L.t("friends.deleteMsg"), () -> askConfirm("trash", L.t("friends.deleteTitle"),
			L.t("friends.deleteText"), L.t("friends.deleteMsg"), () -> Social.unsend(m.id())), true));
		else items.add(new MenuItem("flag", L.t("friends.report"), () -> openReport(m), true));
		return items;
	}

	private void openReport(Social.Message m) {
		closeOverlays();
		gifOpen = false;
		reporting = m;
		reportReason = null;
		reportNote.set("");
	}

	private boolean reportReady() {
		if (reportReason == null) return false;
		return !"other".equals(reportReason) || Strings.strip(reportNote.value()).length() >= 5;
	}

	private void sendReport() {
		Social.Message m = reporting;
		if (m == null || !reportReady()) return;
		Social.report(m.id(), reportReason, reportNote.value());
		reporting = null;
		focus(null);
	}

	/**
	 * Bildir penceresi: sebep seçimi ve isteğe bağlı not. Yalnızca bu mesaj ve çevresindeki en fazla 10+10 mesaj
	 * ekibe gider (pencerede yazar); mesaj kutusunun geri kalanı paylaşılmaz.
	 */
	private void reportDialog(Gfx g) {
		g.nextLayer();
		g.fill(0, 0, width, height, 0xB404050A);
		hit(0, 0, width, height, () -> reporting = null, () -> reporting = null);
		int w = Math.min(320, width - 40);
		List<String> help = font().split(L.t("friends.reportText"), w - 28);
		int rows = (REASONS.length + 1) / 2;
		int h = 14 + 12 + 6 + help.size() * 10 + 8 + rows * 18 + 6 + 20 + 12 + 20 + 14;
		int x = (width - w) / 2, y = (height - h) / 2;
		Theme.notched(g, x, y, x + w, y + h, 7, 0xFA101219);
		Theme.notchedOutline(g, x, y, x + w, y + h, 7, Theme.LINE_STRONG);
		g.fill(x + 7, y, x + 40, y + 1, 0xFFE5484D);
		hit(x, y, x + w, y + h, () -> {}, () -> {});
		PixelIcons.drawCentered(g, "flag", x + 20, y + 19, 1, 0xFFFF7A8A);
		g.text(L.t("friends.reportTitle"), x + 30, y + 15, Theme.TEXT, false);
		int ty = y + 32;
		for (String l : help) {
			g.text(l, x + 14, ty, Theme.MUTED, false);
			ty += 10;
		}
		ty += 8;
		int colW = (w - 28 - 6) / 2;
		for (int i = 0; i < REASONS.length; i++) {
			final String r = REASONS[i];
			int cx = x + 14 + (i % 2) * (colW + 6), cy = ty + (i / 2) * 18;
			boolean on = r.equals(reportReason);
			boolean hov = hit(cx, cy, cx + colW, cy + 16, () -> reportReason = r);
			Theme.notched(g, cx, cy, cx + colW, cy + 16, 2, on ? 0x40E5484D : hov ? 0x1EFFFFFF : 0x0CFFFFFF);
			if (on) Theme.notchedOutline(g, cx, cy, cx + colW, cy + 16, 2, 0xC0E5484D);
			g.fill(cx + 5, cy + 5, cx + 11, cy + 11, on ? 0xFFFF7A8A : 0x50FFFFFF);
			g.text(Theme.ellipsize(L.t("friends.reason." + r), colW - 20), cx + 15, cy + 4, on ? Theme.TEXT : 0xFFD7DBE4, false);
		}
		ty += rows * 18 + 6;
		textField(g, x + 14, ty, x + w - 14, ty + 20, reportNote);
		ty += 32;
		String cancel = L.t("friends.cancelBtn"), send = L.t("friends.reportSend");
		int okW = Math.max(80, font().width(send) + 24), cancelW = Math.max(64, font().width(cancel) + 20);
		boolean ready = reportReady();
		button(g, x + w - 14 - okW, ty, x + w - 14, ty + 20, L.upper(send), ready ? Style.DANGER : Style.SECONDARY, ready ? this::sendReport : null);
		button(g, x + w - 14 - okW - 6 - cancelW, ty, x + w - 14 - okW - 6, ty + 20, L.upper(cancel), Style.GHOST, () -> reporting = null);
		if (!ready && "other".equals(reportReason)) Theme.scaledText(g, L.t("friends.err.NOTE"), x + 14, ty + 7, 0.7f, 0xFFFFB454, false);
	}

	/** Ekipten gelen ilk görülmemiş bildirim (uyarı, mesaj yasağı ya da "şikâyetin incelendi"); döner: altındaki y. */
	private int noticeCard(Gfx g, int x1, int y, int x2) {
		List<Social.Notice> list = Social.notices();
		if (list.isEmpty()) return y;
		final Social.Notice n = list.get(0);
		int color = "warn".equals(n.kind()) ? 0xFFFF7A8A : "mute".equals(n.kind()) ? 0xFFFFB454 : 0xFF3DDC84;
		String title = "warn".equals(n.kind()) ? L.t("friends.notice.warn")
			: "mute".equals(n.kind()) ? L.t("friends.notice.mute", when(n.until())) : L.t("friends.notice.report_done");
		String body = "report_done".equals(n.kind()) || n.body() == null ? null : n.body();
		int h = body == null ? 22 : 32;
		Theme.notched(g, x1, y, x2, y + h, 3, Theme.withAlpha(color, 0x1E));
		Theme.notchedOutline(g, x1, y, x2, y + h, 3, Theme.withAlpha(color, 0x80));
		PixelIcons.drawCentered(g, "report_done".equals(n.kind()) ? "star" : "mute".equals(n.kind()) ? "clock" : "shield", x1 + 10, y + 11, 1, color);
		String ok = L.t("friends.notice.ok");
		int okW = font().width(ok) + 14;
		button(g, x2 - 4 - okW, y + 3, x2 - 4, y + 19, ok, Style.GHOST, () -> Social.dismissNotice(n.id()));
		int room = x2 - x1 - 26 - okW - 8;
		g.text(Theme.ellipsize(title, room), x1 + 20, y + 7, Theme.TEXT, false);
		if (body != null) Theme.scaledText(g, Theme.ellipsize(body, (int) (room / 0.75f)), x1 + 20, y + 19, 0.75f, Theme.MUTED, false);
		return y + h + 4;
	}

	private static String when(long epochSeconds) {
		return java.time.format.DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")
			.format(java.time.Instant.ofEpochSecond(epochSeconds).atZone(java.time.ZoneId.systemDefault()));
	}

	// --- Emoji seçici (Twemoji atlası; seçilen emoji yazma kutusuna eklenir) ---

	private void toggleEmoji() {
		emojiOpen = !emojiOpen;
		gifOpen = false;
		emojiScroll = 0;
		focus(msgField);
	}

	private void emojiPicker(Gfx g, int x1, int y1, int x2, int y2) {
		int w = Math.min(212, x2 - x1 - 12), px2 = x2 - 6, px1 = px2 - w, py2 = y2 - 30, py1 = Math.max(y1 + 30, py2 - 150);
		g.nextLayer();
		hit(px1, py1, px2, py2, () -> {}, () -> {});
		Theme.notched(g, px1, py1, px2, py2, 4, 0xF80B0C12);
		Theme.notchedOutline(g, px1, py1, px2, py2, 4, Theme.LINE_STRONG);
		List<String> picks = ChatEmoji.picks();
		int gx1 = px1 + 6, gx2 = px2 - 6, gy1 = py1 + 6, gy2 = py2 - 6;
		if (picks.isEmpty()) {
			String t = L.t("friends.connecting");
			g.text(t, (gx1 + gx2) / 2 - font().width(t) / 2, (gy1 + gy2) / 2 - 4, Theme.MUTED, false);
			return;
		}
		int cell = 20, cols = Math.max(1, (gx2 - gx1) / cell), rows = (picks.size() + cols - 1) / cols;
		int max = Math.max(0, rows * cell - (gy2 - gy1));
		emojiScroll = Math.max(0, Math.min(emojiScroll, max));
		g.scissor(gx1, gy1, gx2, gy2);
		for (int i = 0; i < picks.size(); i++) {
			final String e = picks.get(i);
			int cx = gx1 + (i % cols) * cell, cy = gy1 + (i / cols) * cell - emojiScroll;
			if (cy + cell < gy1 || cy > gy2) continue;
			boolean hov = hit(cx, Math.max(cy, gy1), cx + cell, Math.min(cy + cell, gy2), () -> {
				msgField.type(e);
				focus(msgField);
			});
			if (hov) Theme.notched(g, cx, cy, cx + cell, cy + cell, 2, 0x26FFFFFF);
			ChatEmoji.drawEmoji(g, e, cx + 2, cy + 2, 16);
		}
		g.endScissor();
	}

	// --- GIF seçici (sitenin GIF vekili; oyuncunun adresi sağlayıcıya gitmez) ---

	private void searchGifs() {
		gifScroll = 0;
		Social.searchGifs(Strings.strip(gifField.value()));
	}

	private void toggleGifs() {
		gifOpen = !gifOpen;
		emojiOpen = false;
		if (gifOpen) {
			gifScroll = 0;
			if (Social.gifs().isEmpty()) Social.searchGifs("");
			focus(gifField);
		}
	}

	private void gifPicker(Gfx g, int x1, int y1, int x2, int y2) {
		int w = Math.min(230, x2 - x1 - 12), px2 = x2 - 6, px1 = px2 - w, py2 = y2 - 30, py1 = Math.max(y1 + 30, py2 - 200);
		g.nextLayer();
		hit(px1, py1, px2, py2, () -> {}, () -> {});
		Theme.notched(g, px1, py1, px2, py2, 4, 0xF80B0C12);
		Theme.notchedOutline(g, px1, py1, px2, py2, 4, Theme.LINE_STRONG);
		textField(g, px1 + 5, py1 + 5, px2 - 5, py1 + 21, gifField, 12, "search");
		int gx1 = px1 + 5, gx2 = px2 - 5, gy1 = py1 + 25, gy2 = py2 - 12;
		Theme.scaledText(g, L.t("friends.gifPowered"), px2 - 5 - (int) Math.ceil(font().width(L.t("friends.gifPowered")) * 0.6f), py2 - 9, 0.6f, Theme.FAINT, false);
		List<Social.Gif> list = Social.gifs();
		if (list.isEmpty()) {
			String t = L.t(Social.gifsLoading() ? "friends.connecting" : "friends.gifNone");
			g.text(t, (gx1 + gx2) / 2 - font().width(t) / 2, (gy1 + gy2) / 2 - 4, Theme.MUTED, false);
			return;
		}
		// İki sütun, oran korunur; yalnızca görünür olanlar yüklenir.
		int colW = (gx2 - gx1 - 4) / 2;
		int[] colY = { gy1 - gifScroll, gy1 - gifScroll };
		g.scissor(gx1, gy1, gx2, gy2);
		for (final Social.Gif it : list) {
			int c = colY[0] <= colY[1] ? 0 : 1;
			int cx = gx1 + c * (colW + 4), h = Math.max(20, Math.min(110, colW * it.h() / Math.max(1, it.w())));
			int cy = colY[c];
			colY[c] += h + 4;
			if (cy + h < gy1 || cy > gy2) continue;
			boolean hov = hit(cx, Math.max(cy, gy1), cx + colW, Math.min(cy + h, gy2), () -> {
				gifOpen = false;
				focus(msgField);
				Social.sendGif(it);
			});
			ChatGifs.Anim a = ChatGifs.get(it.preview());
			if (a != null) a.draw(g, cx, cy, colW, h);
			else Theme.notched(g, cx, cy, cx + colW, cy + h, 2, 0x14FFFFFF);
			if (hov) Theme.notchedOutline(g, cx, cy, cx + colW, cy + h, 2, Theme.accent());
		}
		g.endScissor();
		int content = Math.max(colY[0], colY[1]) + gifScroll - gy1;
		gifScroll = Math.max(0, Math.min(gifScroll, Math.max(0, content - (gy2 - gy1))));
	}

	// --- Sol: ekleme, sekmeler, liste ---

	private void left(Gfx g, int x1, int y, int x2, int bottom) {
		textField(g, x1, y, x2 - 24, y + 18, addField);
		if (button(g, x2 - 20, y, x2, y + 18, "+", Style.PRIMARY, this::addFriend)) tipNow(L.t("friends.add"));
		y += 24;
		int tw = (x2 - x1) / 3;
		Tab[] tabs = Tab.values();
		for (int i = 0; i < tabs.length; i++) {
			Tab t = tabs[i];
			int tx1 = x1 + i * tw, tx2 = i == tabs.length - 1 ? x2 : tx1 + tw - 2;
			String label = L.t("friends.tab." + t.name().toLowerCase(java.util.Locale.ROOT));
			if (t == Tab.REQUESTS && !Social.incoming().isEmpty()) label += " " + Social.incoming().size();
			boolean on = tab == t;
			boolean hov = hit(tx1, y, tx2, y + 16, () -> {
				tab = t;
				listScroll = 0;
			});
			Theme.notched(g, tx1, y, tx2, y + 16, 2, on ? Theme.withAlpha(Theme.accent(), 0x40) : hov ? 0x1EFFFFFF : 0x0CFFFFFF);
			String fit = Theme.ellipsize(label, tx2 - tx1 - 6);
			g.text(fit, (tx1 + tx2) / 2 - font().width(fit) / 2, y + 4, on ? Theme.TEXT : Theme.MUTED, false);
		}
		y += 22;
		int listBottom = bottom - (Social.note() != null ? 14 : 0);
		listX1 = x1;
		listX2 = x2;
		listTop = y;
		listBottomY = listBottom;
		g.scissor(x1, y, x2, listBottom);
		int start = y - listScroll;
		int end = tab == Tab.FRIENDS ? friendList(g, x1, start, x2, listBottom)
			: tab == Tab.REQUESTS ? requestList(g, x1, start, x2) : privacy(g, x1, start, x2);
		g.endScissor();
		// Kaydırma sınırı içeriğe göre; uzun listede sağda ince çubuk.
		int content = end - start, view = listBottom - y;
		listMax = Math.max(0, content - view);
		listScroll = Math.max(0, Math.min(listScroll, listMax));
		if (listMax > 0) {
			int barH = Math.max(14, view * view / Math.max(1, content)), barY = y + (view - barH) * listScroll / listMax;
			g.fill(x2 + 3, barY, x2 + 5, barY + barH, 0x50FFFFFF);
		}
		if (Social.note() != null) g.text(Theme.ellipsize(Social.note(), x2 - x1), x1, bottom - 10, 0xFFFFB454, false);
	}

	private static int presenceColor(Social.Presence p) {
		if (p == null) return 0xFF4B5160;
		return p.playing() ? 0xFF3DDC84 : p.online() ? 0xFF2FB86E : 0xFF4B5160;
	}

	private static String presenceText(Social.Presence p) {
		if (p == null || !p.online()) return L.t("friends.offline");
		if (p.server() != null) return L.t("friends.playingOn", p.server());
		if (p.version() != null) return L.t("friends.playing", p.version());
		return L.t("friends.online");
	}

	private void avatar(Gfx g, int x, int y, String name, Integer dotColor, boolean dim) {
		Theme.notched(g, x, y, x + 16, y + 16, 2, dim ? 0x18FFFFFF : Theme.withAlpha(Theme.accent(), 0x40));
		String c = name == null || name.isEmpty() ? "?" : name.substring(0, 1).toUpperCase();
		g.text(c, x + 8 - font().width(c) / 2, y + 4, dim ? Theme.FAINT : Theme.TEXT, false);
		if (dotColor != null) g.fill(x + 12, y + 12, x + 17, y + 17, dotColor);
	}

	private static int rank(Social.Person p) {
		if (p.blocked()) return -1;
		return p.presence() == null ? 0 : p.presence().playing() ? 2 : p.presence().online() ? 1 : 0;
	}

	/** Döner: içeriğin alt kenarı (kaydırma için). Görünür alanın dışındaki satırlar tıklanmaz. */
	private int friendList(Gfx g, int x1, int y, int x2, int bottom) {
		List<Social.Person> list = new ArrayList<>(Social.friends());
		list.sort((a, b) -> rank(b) != rank(a) ? rank(b) - rank(a) : a.username().compareToIgnoreCase(b.username()));
		if (list.isEmpty()) {
			for (String l : font().split(L.t("friends.empty"), x2 - x1 - 4)) {
				g.text(l, x1 + 2, y + 4, Theme.MUTED, false);
				y += 10;
			}
			return y + 6;
		}
		for (Social.Person f : list) {
			// Sürüm uyumunu sunucu kendisi bildirir; burada engellenmez.
			String server = friendServer(f);
			int rh = 24;
			if (y + rh < listTop || y > bottom) {
				y += rh + 2;
				continue;
			}
			boolean on = f.username().equals(Social.active());
			// Sol tık sohbeti açar (engelliyse menü), sağ tık seçenekleri açar.
			boolean hov = hit(x1, y, x2, y + rh, f.blocked() ? menuAtMouse(f.username(), f.display()) : () -> Social.open(f.username()),
				menuAtMouse(f.username(), f.display()));
			Theme.notched(g, x1, y, x2, y + rh, 3, on ? Theme.withAlpha(Theme.accent(), 0x2E) : hov ? 0x14FFFFFF : 0x06FFFFFF);
			avatar(g, x1 + 4, y + 4, f.display(), f.blocked() ? null : presenceColor(f.presence()), f.blocked());
			int right = x2 - 4;
			if (hov || on) {
				moreButton(g, right - 14, y + 5, f.username(), f.display());
				right -= 18;
			}
			if (server != null) {
				if (alreadyOn(server)) right = tag(g, right, y + 7, L.t("friends.sameServer"), 0xFF3DDC84) - 4;
				else {
					String label = L.upper(L.t("friends.join"));
					int bw = (int) Math.ceil(font().width(label) * 0.75f) + 10;
					boolean jh = hit(right - bw, y + 5, right, y + 19, () -> joinFriend(f));
					Theme.notched(g, right - bw, y + 5, right, y + 19, 2, jh ? 0xFF3DDC84 : 0x403DDC84);
					Theme.notchedOutline(g, right - bw, y + 5, right, y + 19, 2, 0xC03DDC84);
					Theme.scaledText(g, label, right - bw + 5, y + 9, 0.75f, jh ? 0xFF06140C : 0xFF7EF0AE, false);
					if (jh) tipNow(L.t("friends.joinTip", server));
					right -= bw + 4;
				}
			}
			if (f.blocked()) right = tag(g, right, y + 7, L.t("friends.blockedTag"), 0xFFFF7A8A) - 4;
			else if (f.muted()) {
				PixelIcons.drawCentered(g, "volume", right - 5, y + 12, 1, Theme.FAINT);
				right -= 13;
			}
			int room = right - (x1 + 25);
			g.text(Theme.ellipsize(f.display(), room), x1 + 25, y + 3, f.blocked() ? Theme.MUTED : Theme.TEXT, false);
			String sub = f.blocked() ? L.t("friends.blockedTag") : presenceText(f.presence());
			Theme.scaledText(g, Theme.ellipsize(sub, (int) (room / 0.75f)), x1 + 25, y + 14, 0.75f,
				!f.blocked() && f.presence() != null && f.presence().playing() ? 0xFF3DDC84 : Theme.MUTED, false);
			y += rh + 2;
		}
		return y;
	}

	private int requestList(Gfx g, int x1, int y, int x2) {
		if (Social.incoming().isEmpty() && Social.outgoing().isEmpty()) {
			g.text(L.t("friends.noRequests"), x1 + 2, y + 4, Theme.MUTED, false);
			return y + 16;
		}
		for (Social.Person p : Social.incoming()) {
			Theme.notched(g, x1, y, x2, y + 24, 3, 0x0CFFFFFF);
			avatar(g, x1 + 4, y + 4, p.display(), null, false);
			g.text(Theme.ellipsize(p.display(), x2 - x1 - 90), x1 + 25, y + 3, Theme.TEXT, false);
			Theme.scaledText(g, L.t("friends.wantsYou"), x1 + 25, y + 14, 0.75f, Theme.MUTED, false);
			if (button(g, x2 - 63, y + 4, x2 - 45, y + 20, "✓", Style.PRIMARY, () -> Social.friendAction("accept", p.username()))) tipNow(L.t("friends.accept"));
			if (button(g, x2 - 42, y + 4, x2 - 24, y + 20, "✕", Style.GHOST, () -> Social.friendAction("decline", p.username()))) tipNow(L.t("friends.decline"));
			if (iconButton(g, x2 - 21, y + 4, 16, "lock", () -> confirmBlock(p.username(), p.display()))) tipNow(L.t("friends.block"));
			y += 26;
		}
		for (Social.Person p : Social.outgoing()) {
			Theme.notched(g, x1, y, x2, y + 24, 3, 0x06FFFFFF);
			avatar(g, x1 + 4, y + 4, p.display(), null, false);
			g.text(Theme.ellipsize(p.display(), x2 - x1 - 50), x1 + 25, y + 3, Theme.TEXT, false);
			Theme.scaledText(g, L.t("friends.sent"), x1 + 25, y + 14, 0.75f, Theme.MUTED, false);
			if (button(g, x2 - 21, y + 4, x2 - 3, y + 20, "✕", Style.GHOST, () -> Social.friendAction("cancel", p.username()))) tipNow(L.t("friends.cancel"));
			y += 26;
		}
		return y;
	}

	private static final String[] POLICIES = { "everyone", "friends", "nobody" };
	private static final String[] REQUEST_POLICIES = { "everyone", "nobody" };

	private static int indexOf(String value, String[] options) {
		for (int i = 0; i < options.length; i++) if (options[i].equals(value)) return i;
		return 0;
	}

	private int privacy(Gfx g, int x1, int y, int x2) {
		for (String l : font().split(L.t("friends.privacyHelp"), x2 - x1 - 4)) {
			g.text(l, x1 + 2, y, Theme.MUTED, false);
			y += 10;
		}
		y += 6;
		y = policyCard(g, x1, y, x2, "chat", "friends.privacy.dm", "friends.privacy.dmHelp", "dmPolicy", Social.dmPolicy(), POLICIES);
		y = policyCard(g, x1, y, x2, "eye", "friends.privacy.presence", "friends.privacy.presenceHelp", "presencePolicy", Social.presencePolicy(), POLICIES);
		y = policyCard(g, x1, y, x2, "user", "friends.privacy.requests", "friends.privacy.requestsHelp", "friendPolicy", Social.friendPolicy(), REQUEST_POLICIES);
		// Bu cihazdaki bildirim tercihleri (sitede değil, PClient ayarlarında saklanır).
		y += 2;
		g.fill(x1, y, x2, y + 1, Theme.LINE);
		y += 8;
		final com.patron.pclient.config.PClientConfig cfg = com.patron.pclient.config.PClientConfig.get();
		g.text(Theme.ellipsize(L.t("friends.notify.toasts"), x2 - x1 - 34), x1 + 2, y + 2, Theme.TEXT, false);
		toggleSwitch(g, x2 - 26, y + 1, cfg.messageToasts, () -> {
			cfg.messageToasts = !cfg.messageToasts;
			com.patron.pclient.config.PClientConfig.save();
		});
		y += 18;
		g.text(Theme.ellipsize(L.t("friends.notify.sound"), x2 - x1 - 34), x1 + 2, y + 2, cfg.messageToasts ? Theme.TEXT : Theme.FAINT, false);
		toggleSwitch(g, x2 - 26, y + 1, cfg.messageSound, () -> {
			cfg.messageSound = !cfg.messageSound;
			com.patron.pclient.config.PClientConfig.save();
			if (cfg.messageSound) MessageToasts.show(L.t("friends.notify.testFrom"), L.t("friends.notify.testBody"));
		});
		y += 22;
		g.fill(x1, y, x2, y + 1, Theme.LINE);
		y += 8;
		g.text(L.t("friends.blocked"), x1 + 2, y, Theme.TEXT, false);
		y += 12;
		if (Social.blocked().isEmpty()) g.text(L.t("friends.noBlocked"), x1 + 2, y, Theme.MUTED, false);
		for (Social.Person p : Social.blocked()) {
			boolean hov = hit(x1, y - 1, x2, y + 17, () -> {}, menuAtMouse(p.username(), p.display()));
			if (hov) g.fill(x1, y - 1, x2, y + 17, 0x0CFFFFFF);
			String label = p.display() + (Social.friend(p.username()) != null ? "  · " + L.t("friends.isFriend") : "");
			g.text(Theme.ellipsize(label, x2 - x1 - 76), x1 + 2, y + 4, Theme.MUTED, false);
			button(g, x2 - 70, y, x2, y + 16, L.t("friends.unblock"), Style.GHOST, () -> Social.friendAction("unblock", p.username()));
			y += 20;
		}
		return y + (Social.blocked().isEmpty() ? 14 : 4);
	}

	/**
	 * Gizlilik kartı: kesik köşeli çerçeve, simge, başlık, kısa açıklama ve kayan vurgulu seçim.
	 * Kaydedilince kart kısa süre yeşil parlar ve "Kaydedildi" görünür.
	 */
	private int policyCard(Gfx g, int x1, int y, int x2, String icon, String titleKey, String helpKey, String key, String value, String[] options) {
		int h = 50;
		float glow = key.equals(savedKey) ? Math.max(0f, 1f - (System.nanoTime() - savedAt) / 1e9f / 1.6f) : 0f;
		boolean hov = hover(x1, y, x2, y + h);
		Theme.notched(g, x1, y, x2, y + h, 4, hov ? 0x14FFFFFF : 0x0AFFFFFF);
		int outline = glow > 0 ? Theme.mix(Theme.LINE, 0xFF3DDC84, glow) : hov ? Theme.withAlpha(Theme.accent(), 0x70) : Theme.LINE;
		Theme.notchedOutline(g, x1, y, x2, y + h, 4, outline);
		g.fill(x1 + 4, y, x1 + 22, y + 1, Theme.accent());
		Theme.notched(g, x1 + 6, y + 6, x1 + 20, y + 20, 2, Theme.withAlpha(Theme.accent(), 0x30));
		PixelIcons.drawCentered(g, icon, x1 + 13, y + 13, 1, Theme.accent());
		int tx = x1 + 25, room = x2 - tx - 6;
		if (glow > 0) {
			String ok = L.t("friends.saved");
			int ow = (int) Math.ceil(font().width(ok) * 0.75f);
			Theme.scaledText(g, ok, x2 - 6 - ow, y + 6, 0.75f, Theme.withAlpha(0xFF3DDC84, (int) (255 * Math.min(1f, glow * 2))), false);
			room -= ow + 6;
		}
		g.text(Theme.ellipsize(L.t(titleKey), room), tx, y + 5, Theme.TEXT, false);
		Theme.scaledText(g, Theme.ellipsize(L.t(helpKey), (int) ((x2 - tx - 6) / 0.7f)), tx, y + 15, 0.7f, Theme.MUTED, false);
		String[] labels = new String[options.length];
		for (int i = 0; i < options.length; i++) labels[i] = L.t("friends.policy." + (options[i].equals("friends") ? "friendsShort" : options[i]));
		segmented(g, x1 + 6, y + 27, x2 - 6, y + h - 6, key, labels, indexOf(value, options), i -> {
			Social.setPrivacy(key, options[i]);
			savedKey = key;
			savedAt = System.nanoTime();
		});
		return y + h + 6;
	}

	// --- Sağ: sohbet ---

	private void right(Gfx g, int x1, int y1, int x2, int y2) {
		Theme.notched(g, x1, y1, x2, y2, 4, 0x40000000);
		Theme.notchedOutline(g, x1, y1, x2, y2, 4, Theme.LINE);
		String active = Social.active();
		if (active == null) {
			int ny = noticeCard(g, x1 + 4, y1 + 4, x2 - 4);
			chatList(g, x1, ny == y1 + 4 ? y1 : ny - 6, x2, y2);
			return;
		}
		if (iconButton(g, x1 + 6, y1 + 5, 14, "back", Social::close)) tipNow(L.t("common.back"));
		Social.Person f = Social.friend(active);
		String name = Social.activeDisplay() == null ? active : Social.activeDisplay();
		boolean blocked = f != null && f.blocked();
		// Başlığa sağ tık da menüyü açar.
		hit(x1 + 22, y1 + 2, x2 - 24, y1 + 22, () -> {}, menuAtMouse(active, name));
		avatar(g, x1 + 24, y1 + 4, name, f == null || blocked ? null : presenceColor(f.presence()), blocked);
		g.text(Theme.ellipsize(name, x2 - x1 - 80), x1 + 46, y1 + 5, Theme.TEXT, false);
		if (f != null) Theme.scaledText(g, blocked ? L.t("friends.blockedTag") : presenceText(f.presence()), x1 + 46, y1 + 15, 0.75f, blocked ? 0xFFFF7A8A : Theme.MUTED, false);
		moreButton(g, x2 - 20, y1 + 5, active, name);
		g.fill(x1 + 1, y1 + 24, x2 - 1, y1 + 25, Theme.LINE);
		int msgTop = noticeCard(g, x1 + 4, y1 + 28, x2 - 4);
		int composerTop = y2 - 26;
		boolean muted = Social.muted(), canWrite = Social.canSend() && !muted;
		Social.Message replying = canWrite ? Social.replyTo() : null;
		int msgBottom = composerTop - 4 - (replying != null ? 14 : 0);
		messages(g, x1 + 6, msgTop, x2 - 6, msgBottom);
		if (replying != null) replyBar(g, x1 + 6, composerTop - 15, x2 - 6, replying);
		if (muted) {
			Theme.scaledText(g, Theme.ellipsize(L.t("friends.err.MUTED", when(Social.mutedUntil())), (int) ((x2 - x1 - 12) / 0.8f)), x1 + 6, composerTop + 10, 0.8f, 0xFFFFB454, false);
		} else if (Social.canSend()) {
			boolean gifs = Social.gifsEnabled();
			int fieldRight = x2 - 54 - 22 - (gifs ? 28 : 0);
			textField(g, x1 + 6, composerTop + 4, fieldRight, composerTop + 22, msgField);
			// Sınıra yaklaşınca kalan karakter sayısı (500).
			int left = msgField.maxLength - msgField.value().length();
			if (left <= 100) {
				String n = String.valueOf(left);
				Theme.scaledText(g, n, fieldRight - 3 - (int) Math.ceil(font().width(n) * 0.7f), composerTop - 3, 0.7f, left <= 0 ? 0xFFFF7A8A : Theme.FAINT, false);
			}
			int ex = fieldRight + 3;
			boolean ehov = hit(ex, composerTop + 4, ex + 19, composerTop + 22, this::toggleEmoji);
			Theme.notched(g, ex, composerTop + 4, ex + 19, composerTop + 22, 3, emojiOpen ? Theme.withAlpha(Theme.accent(), 0x50) : ehov ? 0x1EFFFFFF : 0x12FFFFFF);
			Theme.notchedOutline(g, ex, composerTop + 4, ex + 19, composerTop + 22, 3, emojiOpen || ehov ? Theme.LINE_STRONG : Theme.LINE);
			if (!ChatEmoji.drawEmoji(g, SMILE, ex + 5, composerTop + 9, 9)) g.text(":)", ex + 10 - font().width(":)") / 2, composerTop + 9, Theme.MUTED, false);
			if (ehov) tipNow(L.t("friends.emoji"));
			if (gifs) {
				int bx = ex + 22;
				boolean hov = hit(bx, composerTop + 4, bx + 25, composerTop + 22, this::toggleGifs);
				Theme.notched(g, bx, composerTop + 4, bx + 25, composerTop + 22, 3, gifOpen ? Theme.withAlpha(Theme.accent(), 0x50) : hov ? 0x1EFFFFFF : 0x12FFFFFF);
				Theme.notchedOutline(g, bx, composerTop + 4, bx + 25, composerTop + 22, 3, gifOpen || hov ? Theme.LINE_STRONG : Theme.LINE);
				// Yazı butonun tam ortasında (ölçeklenmiş genişliğe göre).
				float gw = font().width("GIF") * 0.75f;
				Theme.scaledText(g, "GIF", bx + (25 - gw) / 2f + 0.5f, composerTop + 10, 0.75f, gifOpen || hov ? Theme.TEXT : Theme.MUTED, false);
				if (hov) tipNow(L.t("friends.gif"));
			}
			button(g, x2 - 50, composerTop + 4, x2 - 6, composerTop + 22, L.up("friends.send"), Style.PRIMARY, this::sendMessage);
		} else if (Social.iBlocked()) {
			String unblock = L.t("friends.unblock");
			int bw = font().width(unblock) + 14;
			Theme.scaledText(g, Theme.ellipsize(L.t("friends.youBlocked"), (int) ((x2 - x1 - 24 - bw) / 0.8f)), x1 + 6, composerTop + 10, 0.8f, Theme.MUTED, false);
			button(g, x2 - 6 - bw, composerTop + 4, x2 - 6, composerTop + 22, unblock, Style.GHOST, () -> Social.friendAction("unblock", active));
		} else {
			Theme.scaledText(g, Theme.ellipsize(L.t("friends.cannotSend"), (int) ((x2 - x1 - 12) / 0.8f)), x1 + 6, composerTop + 10, 0.8f, Theme.MUTED, false);
		}
	}

	/** Yazma kutusunun üstündeki "Yanıtlanıyor" satırı; ✕ vazgeçer. */
	private void replyBar(Gfx g, int x1, int y, int x2, Social.Message m) {
		g.fill(x1, y, x1 + 1, y + 11, Theme.accent());
		String who = m.mine() ? L.t("friends.you") : Social.activeDisplay();
		String text = L.t("friends.replyingTo", who) + " — " + (m.gifUrl() != null ? "GIF" : m.body());
		ChatEmoji.drawScaled(g, ChatEmoji.ellipsize(text, (int) ((x2 - x1 - 22) / 0.75f)), x1 + 5, y + 2, 0.75f, Theme.MUTED);
		boolean hov = hit(x2 - 12, y - 1, x2, y + 11, () -> Social.reply(null));
		Theme.scaledText(g, "✕", x2 - 9, y + 2, 0.75f, hov ? Theme.TEXT : Theme.MUTED, false);
		if (hov) tipNow(L.t("friends.cancelReply"));
	}

	private void chatList(Gfx g, int x1, int y1, int x2, int y2) {
		Theme.scaledText(g, L.up("friends.chats"), x1 + 8, y1 + 8, 0.75f, Theme.FAINT, false);
		int y = y1 + 20;
		if (Social.chats().isEmpty()) {
			for (String l : font().split(L.t("friends.pick"), x2 - x1 - 16)) {
				g.text(l, x1 + 8, y + 4, Theme.MUTED, false);
				y += 10;
			}
			return;
		}
		for (Social.Chat c : Social.chats()) {
			if (y + 26 > y2) break;
			boolean hov = hit(x1 + 4, y, x2 - 4, y + 24, () -> Social.open(c.username()), menuAtMouse(c.username(), c.display()));
			Theme.notched(g, x1 + 4, y, x2 - 4, y + 24, 3, hov ? 0x14FFFFFF : 0x06FFFFFF);
			Social.Person f = Social.friend(c.username());
			boolean blocked = f != null && f.blocked();
			avatar(g, x1 + 8, y + 4, c.display(), f == null || blocked ? null : presenceColor(f.presence()), blocked);
			int badge = c.unread() > 0 ? font().width(String.valueOf(c.unread())) + 8 : 0;
			int right = x2 - 8 - badge;
			if (c.muted()) {
				PixelIcons.drawCentered(g, "volume", right - 6, y + 12, 1, Theme.FAINT);
				right -= 14;
			}
			int room = right - (x1 + 29) - 2;
			g.text(Theme.ellipsize(c.display(), room), x1 + 29, y + 3, Theme.TEXT, false);
			ChatEmoji.drawScaled(g, ChatEmoji.ellipsize(c.preview(), (int) (room / 0.75f)), x1 + 29, y + 14, 0.75f, Theme.MUTED);
			if (badge > 0) {
				Theme.notched(g, x2 - 10 - badge, y + 7, x2 - 8, y + 17, 2, c.muted() ? 0x40FFFFFF : Theme.accent());
				g.text(String.valueOf(c.unread()), x2 - 6 - badge, y + 8, Theme.TEXT, false);
			}
			y += 26;
		}
	}

	/**
	 * Mesajlar alttan yukarı çizilir; en yeniler görünür. Kendi mesajların sağda, vurgu renginde. Yanıtlar üstte kısa
	 * alıntıyla, silinen mesajlar "Mesaj silindi" olarak, GIF'ler hareketli çizilir. Sağ tık ya da "⋯" menüyü açar.
	 */
	private void messages(Gfx g, int x1, int y1, int x2, int y2) {
		// Tekerlekle yukarı kaydırılır; sohbet değişince en alta dönülür.
		if (!java.util.Objects.equals(msgFor, Social.active())) {
			msgFor = Social.active();
			msgScroll = 0;
		}
		msgX1 = x1;
		msgX2 = x2;
		msgY1 = y1;
		msgY2 = y2;
		g.scissor(x1, y1, x2, y2);
		int maxW = (int) ((x2 - x1) * 0.75f);
		int y = y2 + msgScroll;
		List<Social.Message> list = Social.messages();
		String other = Social.activeDisplay() == null ? Social.active() : Social.activeDisplay();
		for (int i = list.size() - 1; i >= 0; i--) {
			final Social.Message m = list.get(i);
			boolean mine = m.mine();
			List<String> lines = null;
			ChatGifs.Anim gif = null;
			int cw, ch;
			if (m.deleted()) {
				lines = java.util.Collections.singletonList(L.t("friends.deleted"));
				cw = font().width(lines.get(0));
				ch = 10;
			} else if (m.gifUrl() != null) {
				// Ekranın üstünde kalan GIF'ler indirilmez; yalnızca boyutu için yüklü olan kullanılır.
				gif = y - 100 > y2 || y < y1 ? ChatGifs.peek(m.gifUrl()) : ChatGifs.get(m.gifUrl());
				int gw = gif == null ? 96 : gif.width(), gh = gif == null ? 64 : gif.height();
				float scale = Math.min(1f, Math.min((maxW - 10) / (float) gw, 90f / gh));
				cw = Math.max(16, Math.round(gw * scale));
				ch = Math.max(16, Math.round(gh * scale));
			} else {
				// Emojiler renkli resim olarak çizilir (ChatEmoji); satır bölme ve genişlik onları da sayar.
				lines = ChatEmoji.wrap(m.body(), maxW - 10);
				cw = 0;
				for (String l : lines) cw = Math.max(cw, ChatEmoji.width(l));
				ch = lines.size() * 10;
			}
			int w = cw + 10, h = ch + 6;
			y -= h;
			int bx1 = mine ? x2 - w : x1, bx2 = mine ? x2 : x1 + w;
			boolean visible = y + h > y1 && y < y2;
			boolean row = visible && !m.deleted() && hover(x1, Math.max(y, y1), x2, Math.min(y + h, y2));
			if (visible && !m.deleted()) hit(bx1, Math.max(y, y1), bx2, Math.min(y + h, y2), null, () -> openMenu(mouseX, mouseY, messageMenu(m)));
			int bg = m.deleted() ? 0x0CFFFFFF : mine ? Theme.withAlpha(Theme.accent(), 0xCC) : 0x26FFFFFF;
			if (gif == null || m.deleted()) Theme.notched(g, bx1, y, bx2, y + h, 3, bg);
			if (m.deleted()) {
				Theme.notchedOutline(g, bx1, y, bx2, y + h, 3, Theme.LINE);
				g.text(lines.get(0), bx1 + 5, y + 3, Theme.FAINT, false);
			} else if (m.gifUrl() != null) {
				if (gif != null) gif.draw(g, bx1 + 5, y + 3, cw, ch);
				else {
					Theme.notched(g, bx1, y, bx2, y + h, 3, 0x14FFFFFF);
					g.text("GIF", (bx1 + bx2) / 2 - font().width("GIF") / 2, y + h / 2 - 4, Theme.MUTED, false);
				}
			} else {
				int ly = y + 3;
				for (String l : lines) {
					ChatEmoji.draw(g, l, bx1 + 5, ly, Theme.TEXT);
					ly += 10;
				}
			}
			// "⋯" balonun yanında, satırın üstüne gelince görünür.
			if (row && y >= y1 && y + h <= y2) {
				final int mx = mine ? bx1 - 16 : bx2 + 2, my = y + (h - 14) / 2;
				boolean hov = hit(mx, my, mx + 14, my + 14, () -> openMenu(mx, my + 16, messageMenu(m)));
				Theme.notched(g, mx, my, mx + 14, my + 14, 2, hov ? 0x2EFFFFFF : 0x14FFFFFF);
				int c = hov ? Theme.TEXT : Theme.MUTED;
				for (int k = 0; k < 3; k++) g.fill(mx + 3 + k * 3, my + 6, mx + 5 + k * 3, my + 8, c);
				if (hov) tipNow(L.t("friends.more"));
			}
			Social.Quote q = m.reply();
			if (q != null) {
				y -= 11;
				String who = q.mine() ? L.t("friends.you") : other;
				String qt = who + ": " + (q.deleted() ? L.t("friends.deleted") : q.body());
				int room = (int) ((maxW - 6) / 0.7f);
				String fit = ChatEmoji.ellipsize(qt, room);
				int qw = (int) Math.ceil(ChatEmoji.width(fit) * 0.7f) + 6;
				int qx = mine ? x2 - qw : x1;
				g.fill(qx, y + 1, qx + 1, y + 9, Theme.withAlpha(Theme.accent(), 0xA0));
				ChatEmoji.drawScaled(g, fit, qx + 4, y + 2, 0.7f, Theme.MUTED);
			}
			y -= 4;
		}
		g.endScissor();
		// Kaydırma sınırı ve kaydırılmışsa sağda ince çubuk.
		int content = y2 + msgScroll - y, view = y2 - y1;
		msgMax = Math.max(0, content - view);
		msgScroll = Math.max(0, Math.min(msgScroll, msgMax));
		if (msgMax > 0) {
			int barH = Math.max(14, view * view / Math.max(1, content));
			int barY = y1 + (view - barH) * (msgMax - msgScroll) / msgMax;
			g.fill(x2 + 2, barY, x2 + 4, barY + barH, msgScroll > 0 ? 0x66FFFFFF : 0x2EFFFFFF);
		}
	}
}
