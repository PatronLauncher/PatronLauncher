package com.patron.pclient.gui;

import com.patron.pclient.L;
import com.patron.pclient.bridge.Patron;
import com.patron.pclient.cosmetics.Dress;
import com.patron.pclient.cosmetics.Emotes;
import com.patron.pclient.cosmetics.Mannequin;
import com.patron.pclient.cosmetics.Pixels;
import com.patron.pclient.cosmetics.Wardrobe;
import com.patron.pclient.cosmetics.Wardrobe.Entry;
import com.patron.pclient.module.ModuleManager;
import com.patron.pclient.modules.CosmeticsModule;
import com.patron.pclient.platform.Gfx;
import com.patron.pclient.platform.Keys;
import com.patron.pclient.platform.Platform;
import com.patron.pclient.platform.ScreenRef;
import com.patron.pclient.platform.Texture;
import com.patron.pclient.util.Lists;
import com.patron.pclient.util.Strings;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

/**
 * Kozmetik marketi ve gardırop. Solda oyuncunun 3B modeli ve takılı yuvalar, sağda ürünler. Karta basınca vitrin büyür
 * ve yalnızca o kozmetik incelenir, istenirse oyuncunun üstünde denenir; ikinci basış kapatır. Takmak ve çıkarmak
 * düğmeyledir. Değişiklikler oyuna anında, siteye arka planda işler.
 */
public final class WardrobeScreen extends PcScreen {
	private enum Sort { FEATURED, NEW, POPULAR, RARITY }

	static final List<String> SLOTS = Lists.of("cape", "wings", "back", "hat", "face", "shoulder", "aura", "pet");
	/** Marketteki türler: emote giyilmez, bu yüzden yuvası yoktur. */
	static final List<String> KINDS = Lists.of("cape", "wings", "back", "hat", "face", "shoulder", "aura", "pet", "emote");
	private static final List<String> RARITIES = Lists.of("common", "rare", "epic", "legendary");
	private static final int GREEN = 0xFF3DDC84, INK = 0xFF06140C, AMBER = 0xFFFFB454, CARD_MIN = 96, GAP = 6, HERO = 72;
	/** Vitrindeki duruş düğmelerinin simgeleri, Mannequin.Pose sırasıyla. */
	private static final String[] POSE_ICONS = { "user", "walk", "run", "sneak", "wings" };

	private static boolean mine;
	private static String slot = "";
	private static Sort sort = Sort.FEATURED;

	private static final class Spark {
		float x, y, vx, vy, life;
		int color, size;
	}

	private final PcTextField search = new PcTextField(40, L.t("wardrobe.search")).clearOnEscape();
	private final FigureStage stage = new FigureStage("wardrobe-stage");
	private final LivePortrait hovered = new LivePortrait("wardrobe-hover");
	private final Map<String, Float> lift = new HashMap<>();
	private final List<Spark> sparks = new ArrayList<>();
	private final Random random = new Random();
	/** Önizlemede oyuncunun üstünde denenenler, yuva başına bir tane (sahip olunmayanlar da). */
	private final Map<String, Entry> trying = new LinkedHashMap<>();
	private String selected, note;
	/** Seçili kozmetik büyük vitrinde inceleniyor; tryOn: tek başına değil, oyuncunun üstünde. */
	private boolean inspecting, tryOn;
	/** Vitrin büyüyüp kartlar yeniden dizilince seçili kart görünür yere kaydırılır. */
	private boolean reveal;
	/** Fare altındaki kart ve onun canlı resmi. */
	private Entry hover, hoverNext;
	private Texture live;
	private long noteAt, gridAt = System.nanoTime();
	private final long openedAt = System.nanoTime();
	private double scroll, scrollTarget, maxScroll;
	private int gridX1, gridX2, gridY1, gridY2, stageX1, stageX2, stageY1, stageY2;

	public WardrobeScreen(ScreenRef parent) {
		super("title.cosmetics", parent);
		search.onChange(v -> restart());
		Wardrobe.refresh();
	}

	/** Marketin yalnızca emote'ları gösteren hali; kapanınca oyuna dönülür. */
	public static WardrobeScreen emotes() {
		mine = false;
		slot = "emote";
		return new WardrobeScreen(null);
	}

	@Override protected String dock() { return "cosmetics"; }

	/** Liste değişti: kartlar baştan dizilir. */
	private void restart() {
		gridAt = System.nanoTime();
		scroll = scrollTarget = 0;
	}

	static int color(String rarity) {
		switch (rarity) {
			case "rare": return 0xFF38BDF8;
			case "epic": return 0xFFA78BFA;
			case "legendary": return 0xFFFBBF24;
			default: return 0xFF9AA3B2;
		}
	}

	private List<Entry> visible() {
		String q = Strings.strip(search.value()).toLowerCase(Locale.ROOT);
		List<Entry> out = new ArrayList<>();
		for (Entry e : Wardrobe.entries()) {
			if (mine && !Wardrobe.owns(e.id) || !slot.isEmpty() && !slot.equals(e.slot)) continue;
			if (!q.isEmpty() && !(e.name + " " + e.description).toLowerCase(Locale.ROOT).contains(q)) continue;
			out.add(e);
		}
		if (sort == Sort.NEW) out.sort(Comparator.comparing((Entry e) -> !e.isNew));
		else if (sort == Sort.POPULAR) out.sort(Comparator.comparingInt((Entry e) -> e.popular));
		else if (sort == Sort.RARITY) out.sort(Comparator.comparingInt((Entry e) -> -RARITIES.indexOf(e.rarity)));
		return out;
	}

	private Entry selected() {
		for (Entry e : Wardrobe.entries()) if (e.id.equals(selected)) return e;
		return null;
	}

	private static String kind(Entry e) { return L.t("wardrobe.slot." + e.slot) + " · " + L.t("wardrobe.rarity." + e.rarity); }

	// --- İşlemler ---

	private boolean inspects(Entry e) { return inspecting && e.id.equals(selected); }

	/** Önizlemeyi açar; açık olan kozmetikte kapatır. Hiçbir şey takılmaz. */
	private void preview(Entry e) {
		if (inspects(e)) {
			closePreview();
			return;
		}
		reveal = !inspecting;
		inspecting = true;
		selected = e.id;
		if (tryOn) tryOn(e);
		stage.reset(!tryOn && !e.emote());
		if (e.emote()) stage.face(false);
		else stage.celebrate(e.id, Dress.behind(e.slot));
		Platform.game().playChime(1.5f, 0.35f);
	}

	private void closePreview() {
		inspecting = tryOn = false;
		reveal = selected != null;
		trying.clear();
		selected = null;
		stage.reset(false);
		stage.face(false);
	}

	/** Takılı olan zaten oyuncunun üstündedir. */
	private void tryOn(Entry e) {
		if (e.emote()) return;
		if (Wardrobe.wears(e.id)) trying.remove(e.slot);
		else trying.put(e.slot, e);
	}

	/** Yuvadan çıkarılan önizlemenin kendisiyse kozmetik yine tek başına görünür. */
	private void untry(Entry e) {
		if (inspects(e)) show(e, false);
		else trying.remove(e.slot);
	}

	private void show(Entry e, boolean onPlayer) {
		tryOn = onPlayer;
		if (onPlayer) tryOn(e);
		else trying.clear();
		stage.reset(!onPlayer);
		stage.celebrate(e.id, Dress.behind(e.slot));
	}

	private void toggle(Entry e) {
		selected = e.id;
		trying.remove(e.slot);
		if (Wardrobe.wears(e.id)) {
			Wardrobe.takeOff(e.id);
			stage.face(Dress.behind(e.slot));
			burst(0xFF9AA3B2, 12);
			Platform.game().playChime(0.8f, 0.3f);
		} else {
			Wardrobe.wear(e.id);
			// Önizlemedeyken takılan, oyuncunun üstünde görünür.
			tryOn = inspecting;
			stage.celebrate(e.id, Dress.behind(e.slot));
			burst(color(e.rarity), 46);
			Platform.game().playChime(1.2f, 0.6f);
		}
	}

	private void claim(final Entry e) {
		if (Wardrobe.signedOut()) {
			Patron.login();
			return;
		}
		if (!inspecting) selected = e.id;
		Wardrobe.claim(e.id, ok -> {
			if (!ok) return;
			burst(color(e.rarity), 30);
			say(e.emote() ? L.t("wardrobe.gotEmote", e.name, wheelKey()) : L.t("wardrobe.got", e.name));
		});
	}

	private static String wheelKey() { return ModuleManager.get(CosmeticsModule.class).emoteKey.display(); }

	/** Ekran kapanır ve oyuncu emote'u dünyada oynatır. */
	private void play(Entry e) {
		Platform.screens().open(null);
		Platform.game().grabMouse();
		Emotes.play(e);
	}

	private void say(String text) {
		note = text;
		noteAt = System.nanoTime();
	}

	private void burst(int color, int count) {
		float cx = (stageX1 + stageX2) / 2f, cy = stageY1 + (stageY2 - stageY1) * 0.45f;
		for (int i = 0; i < count; i++) {
			Spark s = new Spark();
			double a = random.nextDouble() * Math.PI * 2;
			float v = 40 + random.nextFloat() * 120;
			s.x = cx;
			s.y = cy;
			s.vx = (float) Math.cos(a) * v;
			s.vy = (float) Math.sin(a) * v - 40;
			s.life = 0.6f + random.nextFloat() * 0.6f;
			s.size = 1 + random.nextInt(3);
			s.color = i % 4 == 0 ? 0xFFFFFFFF : color;
			sparks.add(s);
		}
	}

	// --- Sahne ---

	@Override protected void draw(Gfx g, int mx, int my) {
		Wardrobe.checkLanguage();
		String error = Wardrobe.takeError();
		if (error != null) say(L.t(error));
		// Denenen kozmetik bu arada takıldıysa (ör. siteden) deneme biter.
		for (Iterator<Entry> i = trying.values().iterator(); i.hasNext(); ) if (Wardrobe.wears(i.next().id)) i.remove();
		if (inspecting && selected() == null) closePreview();
		boolean narrow = width < 560;
		int bottom = height - 44, left = narrow ? 8 : 14, top = narrow ? 8 : 12;
		int stageW = inspecting ? (width - 2 * left) * 58 / 100 : Math.max(150, Math.min(300, (width - 2 * left) * 34 / 100));
		drawStage(g, left, top, left + stageW, bottom);
		drawMarket(g, left + stageW + 10, top, width - left, bottom);
	}

	private void drawStage(Gfx g, int x1, int y1, int x2, int y2) {
		Entry focus = selected();
		int tint = focus != null ? color(focus.rarity) : Theme.accent(), cx = (x1 + x2) / 2;
		boolean small = y2 - y1 < 300;
		int cardH = small ? 46 : 82, floor = y2 - cardH - (small ? 10 : 22);
		stageX1 = x1;
		stageX2 = x2;
		stageY1 = y1;
		stageY2 = floor;
		Theme.notched(g, x1, y1, x2, y2, 7, 0xF20B0C12);
		g.scissor(x1 + 1, y1 + 1, x2 - 1, y2 - 1);
		g.gradient(x1, y1, x2, y2, Theme.withAlpha(tint, 0x06), Theme.withAlpha(tint, 0x2C));
		double t = Platform.devShots() ? 2 : (System.nanoTime() - openedAt) / 1e9;
		// Arkada renkli ışık, ayak altında yayılan halkalar.
		int glow = (int) ((floor - y1) * (1.25 + Math.sin(t * 1.4) * 0.05));
		image(g, Glows.light(tint), cx - glow / 2, (y1 + floor) / 2 - glow / 2, glow, glow);
		boolean aura = focus != null && inspecting && focus.slot.equals("aura") || trying.containsKey("aura");
		for (Entry e : Wardrobe.worn()) aura |= e.slot.equals("aura");
		// Auranın kendi halkası varken vitrininki onu örtmesin.
		for (int i = 0; i < (aura ? 0 : 3); i++) {
			double f = i == 0 ? 0.45 + Math.sin(t * 2) * 0.03 : (t * 0.35 + i / 3.0) % 1;
			int w = (int) ((x2 - x1) * (0.42 + 0.42 * f)), h = w * 30 / 100;
			image(g, Glows.ring(tint), cx - w / 2, floor - h / 2 - 4, w, h);
		}
		motes(g, tint, t, x1, y1, x2, floor);
		List<Dress> worn = new ArrayList<>();
		for (Entry e : Wardrobe.worn()) if (!trying.containsKey(e.slot)) add(worn, e);
		for (Entry e : trying.values()) add(worn, e);
		// Emote'u oyuncunun kendisi oynar: tek başına gösterilecek bir şeyi yoktur.
		boolean emote = inspecting && focus.emote(), alone = inspecting && !tryOn && !emote;
		Dress dance = emote ? Wardrobe.dress(focus) : null;
		stage.dance(dance);
		Dress item = alone ? Wardrobe.dress(focus) : null;
		if (alone && item == null || emote && dance == null) spinner(g, cx, (y1 + floor) / 2, tint);
		else {
			// Üstteki görünüm düğmelerine yer kalır.
			int above = inspecting ? 24 : 4;
			stage.draw(g, x1 + 4, y1 + above, x2 - x1 - 8, floor + (small ? 6 : 12) - y1 - above, mouseX, mouseY, dt, worn, item, inspecting ? focus.slot : null);
		}
		drawSparks(g);
		g.endScissor();
		Theme.notchedOutline(g, x1, y1, x2, y2, 7, Theme.LINE);
		g.fill(x1 + 7, y1, x1 + 60, y1 + 1, Theme.accent());
		if (!alone) slots(g, x1 + 8, y1 + 10, floor);
		// Tek başına duran kozmetikte duruş yalnızca animasyonu varsa bir şey değiştirir; emote'un duruşu kendisidir.
		poses(g, x2 - 8, y1 + 10, floor, !emote && (!alone || focus.animated));
		if (inspecting && !emote) views(g, focus, x1 + 38, x2 - 38, y1 + 10);
		detail(g, focus, x1 + 6, y2 - cardH - 6, x2 - 6, y2 - 6, small);
		if (note == null) return;
		if (System.nanoTime() - noteAt > 4_000_000_000L) {
			note = null;
			return;
		}
		int w = Math.min(x2 - x1 - 16, font().width(note) + 16), ny = floor - 14;
		Theme.notched(g, cx - w / 2, ny, cx + w / 2, ny + 16, 3, 0xF0101219);
		Theme.notchedOutline(g, cx - w / 2, ny, cx + w / 2, ny + 16, 3, Theme.withAlpha(tint, 0x90));
		Draw.centeredText(g, Theme.ellipsize(note, w - 8), cx, ny + 4, Theme.TEXT, false);
	}

	private static void add(List<Dress> out, Entry e) {
		Dress d = Wardrobe.dress(e);
		if (d != null) out.add(d);
	}

	private static void image(Gfx g, Texture t, int x, int y, int w, int h) {
		if (t != null) g.blit(t, x, y, 0, 0, w, h, t.width(), t.height(), t.width(), t.height());
	}

	/** Yükselen ışık tozları. */
	private static void motes(Gfx g, int tint, double t, int x1, int y1, int x2, int y2) {
		for (int i = 0; i < 22; i++) {
			double seed = i * 0.6180339887 % 1, f = (t * (0.05 + seed * 0.06) + seed * 7) % 1;
			int x = x1 + 8 + (int) ((x2 - x1 - 16) * (i * 0.381966 % 1) + Math.sin(t * 0.8 + i) * 6), y = y2 - (int) (f * (y2 - y1)), s = i % 5 == 0 ? 2 : 1;
			g.fill(x, y, x + s, y + s, Theme.withAlpha(i % 3 == 0 ? 0xFFFFFFFF : tint, (int) (Math.sin(f * Math.PI) * 150)));
		}
	}

	/** Önizlemenin iki görünümü: yalnızca kozmetik ya da oyuncunun üstünde. */
	private void views(Gfx g, final Entry e, int x1, int x2, int y) {
		int w = Math.min(x2 - x1, 210), x = (x1 + x2 - w) / 2;
		segmented(g, x, y, x + w, y + 20, "views", new String[] { L.t("wardrobe.itemOnly"), L.t(e.slot.equals("pet") ? "wardrobe.beside" : "wardrobe.tryOn") }, tryOn ? 1 : 0, i -> show(e, i == 1));
	}

	private void drawSparks(Gfx g) {
		for (Iterator<Spark> i = sparks.iterator(); i.hasNext(); ) {
			Spark s = i.next();
			s.life -= dt;
			if (s.life <= 0) {
				i.remove();
				continue;
			}
			s.vy += 220 * dt;
			s.vx *= 1 - dt * 1.5f;
			s.x += s.vx * dt;
			s.y += s.vy * dt;
			int x = Math.round(s.x), y = Math.round(s.y);
			g.fill(x, y, x + s.size, y + s.size, Theme.withAlpha(s.color, (int) (255 * Math.min(1, s.life * 2))));
		}
	}

	/** Solda yuvalar: takılı (ya da denenen) kozmetiğin resmi. Dolu yuvaya basınca çıkar, boş yuva o türü listeler. */
	private void slots(Gfx g, int x, int y, int floor) {
		int size = Math.min(26, (floor - y - 8) / SLOTS.size() - 3);
		if (size < 12) return;
		for (final String s : SLOTS) {
			Entry found = trying.get(s);
			final boolean trial = found != null;
			if (!trial) for (Entry e : Wardrobe.worn()) if (e.slot.equals(s)) found = e;
			final Entry on = found;
			boolean hov = hit(x, y, x + size, y + size, () -> {
				if (trial) untry(on);
				else if (on != null) toggle(on);
				else {
					slot = s;
					restart();
				}
			});
			Theme.notched(g, x, y, x + size, y + size, 3, hov ? 0xE0222530 : 0xC0101219);
			if (on == null) PixelIcons.drawCentered(g, icon(s), x + size / 2, y + size / 2, 1, hov ? Theme.MUTED : Theme.FAINT);
			else {
				int w = size - 2, h = w * Portraits.H / Portraits.W;
				image(g, Portraits.of(on), x + 1, y + (size - h) / 2, w, h);
				if (hov) {
					g.fill(x + 1, y + 1, x + size - 1, y + size - 1, 0xA0000000);
					PixelIcons.drawCentered(g, "close", x + size / 2, y + size / 2, 1, Theme.TEXT);
				}
			}
			Theme.notchedOutline(g, x, y, x + size, y + size, 3, on != null ? color(on.rarity) : hov ? Theme.LINE_STRONG : Theme.LINE);
			if (hov) tipNow(on == null ? L.t("wardrobe.slotEmpty", L.t("wardrobe.slot." + s)) : L.t(trial ? "wardrobe.slotTrying" : "wardrobe.slotWorn", on.name));
			y += size + 3;
		}
	}

	static String icon(String slot) { return slot.equals("back") ? "bag" : slot; }

	/** Sağda duruşlar ve önü/arkası düğmesi: kanat ve pelerin her duruşta farklı hareket eder. */
	private void poses(Gfx g, int right, int y, int floor, boolean moves) {
		int size = Math.min(20, (floor - y - 8) / 6 - 3), x = right - size;
		if (size < 12) return;
		if (moves) for (final Mannequin.Pose p : Mannequin.Pose.values()) {
			boolean on = stage.pose() == p, hov = hit(x, y, right, y + size, () -> stage.pose(p));
			Theme.notched(g, x, y, right, y + size, 3, on ? Theme.withAlpha(Theme.accent(), 0x60) : hov ? 0xE0222530 : 0xA0101219);
			Theme.notchedOutline(g, x, y, right, y + size, 3, on ? Theme.accent() : Theme.LINE);
			PixelIcons.drawCentered(g, POSE_ICONS[p.ordinal()], x + size / 2, y + size / 2, 1, on || hov ? Theme.TEXT : Theme.MUTED);
			if (hov) tipNow(L.t("wardrobe.pose." + p.name().toLowerCase(Locale.ROOT)));
			y += size + 3;
		}
		if (iconButton(g, x, y, size, "refresh", () -> stage.face(!stage.showsBack()))) tipNow(L.t("wardrobe.turn"));
	}

	/** Seçili kozmetiğin adı, özellikleri ve düğmesi; seçim yoksa ne yapılacağı. */
	private void detail(Gfx g, final Entry e, int x1, int y1, int x2, int y2, boolean small) {
		Theme.notched(g, x1, y1, x2, y2, 5, 0xE40E1017);
		Theme.notchedOutline(g, x1, y1, x2, y2, 5, e == null ? Theme.LINE : Theme.withAlpha(color(e.rarity), 0x70));
		int x = x1 + 8, room = x2 - x1 - 16, y = y1 + 7;
		if (e == null) {
			boolean signin = Wardrobe.signedOut();
			g.text(Theme.ellipsize(signin ? L.t("wardrobe.signinTitle") : L.t("wardrobe.hello", Platform.game().playerName()), room), x, y, Theme.TEXT, false);
			String text = L.t(signin ? "wardrobe.signinText" : Wardrobe.unreachable() ? "wardrobe.offline" : "wardrobe.hint");
			lines(g, text, x, y + 12, room, signin ? small ? 0 : 3 : small ? 2 : 6, Theme.MUTED);
			if (signin) signIn(g, x1 + 6, y2 - 24, x2 - 6, y2 - 6);
			return;
		}
		g.text(Theme.ellipsize(e.name, room), x, y, Theme.TEXT, false);
		if (inspecting) {
			String help = L.t("wardrobe.inspectHint");
			float w = font().width(help) * 0.75f;
			if (w + font().width(e.name) + 12 < room) Theme.scaledText(g, help, x + room - w, y + 1, 0.75f, Theme.FAINT, false);
		}
		y += 11;
		String info = kind(e) + (e.animated && !e.emote() ? " · " + L.t("wardrobe.animated") : "") + (e.glows ? " · " + L.t("wardrobe.glows") : "");
		Theme.scaledText(g, Theme.ellipsize(info, (int) (room / 0.85f)), x, y, 0.85f, color(e.rarity), false);
		if (!small) lines(g, e.description, x, y + 11, room, 2, Theme.MUTED);
		int by = y2 - (small ? 20 : 25), end = y2 - (small ? 4 : 6), mid = x1 + (x2 - x1) * 55 / 100;
		action(g, e, x1 + 6, by, mid - 2, end);
		previewButton(g, e, mid + 2, by, x2 - 6, end);
	}

	/** Önizlemeyi açan ve kapatan düğme. */
	private void previewButton(Gfx g, final Entry e, int x1, int y1, int x2, int y2) {
		boolean on = inspects(e), hov = hit(x1, y1, x2, y2, () -> preview(e));
		Theme.notched(g, x1, y1, x2, y2, 3, on ? Theme.withAlpha(Theme.accent(), hov ? 0x70 : 0x48) : hov ? 0x3CFFFFFF : 0x22FFFFFF);
		Theme.notchedOutline(g, x1, y1, x2, y2, 3, on ? Theme.accent() : hov ? Theme.LINE_STRONG : Theme.LINE);
		String label = L.up(on ? "wardrobe.closePreview" : "wardrobe.preview");
		float scale = Math.min(1, (x2 - x1 - 24) / (float) font().width(label));
		int w = Math.round(font().width(label) * scale), x = (x1 + x2 - w - 13) / 2, cy = (y1 + y2) / 2;
		PixelIcons.drawCentered(g, on ? "close" : "eye", x + 4, cy, 1, Theme.TEXT);
		Theme.scaledText(g, label, x + 13, cy - 4 * scale, scale, Theme.TEXT, false);
	}

	private void lines(Gfx g, String text, int x, int y, int room, int max, int color) {
		List<String> all = font().split(text, room);
		for (int i = 0; i < Math.min(max, all.size()); i++) g.text(i == max - 1 && all.size() > max ? Theme.ellipsize(all.get(i) + " …", room) : all.get(i), x, y + i * 10, color, false);
	}

	/** Kozmetiğin o anki tek işlemi: çıkar, tak, al ya da neden alınamadığı. */
	private void action(Gfx g, final Entry e, int x1, int y1, int x2, int y2) {
		if (Wardrobe.wears(e.id)) button(g, x1, y1, x2, y2, L.up("wardrobe.takeOff"), Style.GHOST, () -> toggle(e));
		else if (Wardrobe.owns(e.id) && e.emote()) {
			// Menüden bakarken oynayacak bir karakter yoktur.
			if (Platform.game().inWorld()) button(g, x1, y1, x2, y2, L.up("wardrobe.play"), Style.PRIMARY, () -> play(e));
			else {
				boolean hov = hover(x1, y1, x2, y2);
				Theme.notched(g, x1, y1, x2, y2, 3, 0x14FFFFFF);
				fittedLabel(g, L.up("wardrobe.inWheel"), x1, y1, x2, y2, GREEN);
				if (hov) tipNow(L.t("wardrobe.wheelHint", wheelKey()));
			}
		}
		else if (Wardrobe.owns(e.id)) button(g, x1, y1, x2, y2, L.up("wardrobe.wear"), Style.PRIMARY, () -> toggle(e));
		else if (e.acquire.equals("free")) {
			boolean busy = Wardrobe.claiming(e.id), hov = !busy && hit(x1, y1, x2, y2, () -> claim(e));
			Theme.notched(g, x1, y1, x2, y2, 3, busy ? Theme.OFF : hov ? 0xFF5CE79B : GREEN);
			fittedLabel(g, L.up(busy ? "wardrobe.claiming" : "wardrobe.free"), x1, y1, x2, y2, busy ? Theme.MUTED : INK);
		} else {
			boolean sale = e.acquire.equals("sale");
			Theme.notched(g, x1, y1, x2, y2, 3, 0x14FFFFFF);
			fittedLabel(g, L.up(sale ? "wardrobe.soon" : "wardrobe.team"), x1, y1, x2, y2, sale ? AMBER : Theme.MUTED);
		}
	}

	private void signIn(Gfx g, int x1, int y1, int x2, int y2) {
		if (Patron.state() == Patron.State.PENDING) {
			int mid = x1 + (x2 - x1) * 55 / 100;
			Theme.notched(g, x1, y1, mid - 2, y2, 3, 0x18FFB454);
			g.text(Theme.ellipsize(Patron.code() == null ? "…" : Patron.code(), mid - x1 - 8), x1 + 6, (y1 + y2) / 2 - 4, AMBER, false);
			button(g, mid + 2, y1, x2, y2, L.up("patron.reopen"), Style.SECONDARY, Patron::reopen);
		} else button(g, x1, y1, x2, y2, L.t(Patron.busy() ? "patron.opening" : "patron.login"), Style.PRIMARY, Patron::login);
	}

	// --- Market ---

	private void drawMarket(Gfx g, int x1, int y1, int x2, int y2) {
		int searchW = x2 - x1 < 230 ? 0 : x2 - x1 < 420 ? 90 : 150, tabs = Math.min(x2 - x1 - searchW - 32, 220);
		String count = Wardrobe.ready() ? " (" + Wardrobe.ownedCount() + ")" : "";
		segmented(g, x1, y1, x1 + tabs, y1 + 20, "tabs", new String[] { L.t("wardrobe.market"), L.t("wardrobe.mine") + count }, mine ? 1 : 0, i -> {
			mine = i == 1;
			restart();
		});
		if (searchW > 0) textField(g, x2 - searchW - 24, y1, x2 - 24, y1 + 20, search, 12, "search");
		if (iconButton(g, x2 - 20, y1, 20, "sort", () -> {
			sort = Sort.values()[(sort.ordinal() + 1) % Sort.values().length];
			restart();
		})) tipNow(L.t("wardrobe.sort", L.t("wardrobe.sort." + sort.name().toLowerCase(Locale.ROOT))));
		int y = chips(g, x1, y1 + 26, x2) + 6;
		gridX1 = x1;
		gridX2 = x2;
		gridY1 = y;
		gridY2 = y2;
		List<Entry> list = visible();
		if (list.isEmpty()) {
			maxScroll = 0;
			empty(g, x1, y, x2, y2);
			return;
		}
		boolean hero = !inspecting && !mine && slot.isEmpty() && search.value().isEmpty() && sort == Sort.FEATURED && y2 - y > 190;
		int cols = Math.max(x2 - x1 < 190 ? 1 : 2, (x2 - x1 - 6 + GAP) / (CARD_MIN + GAP)), cardW = (x2 - x1 - 6 - (cols - 1) * GAP) / cols;
		int imageH = cardW * Portraits.H * 88 / Portraits.W / 100, cardH = imageH + 63, rows = (list.size() + cols - 1) / cols;
		int content = (hero ? HERO + GAP : 0) + rows * (cardH + GAP);
		maxScroll = Math.max(0, content - (y2 - y));
		if (reveal) {
			reveal = false;
			gridAt = System.nanoTime();
			for (int i = 0; i < list.size(); i++) if (inspects(list.get(i))) scrollTarget = i / cols * (cardH + GAP) - Math.max(0, y2 - y - cardH) / 2.0;
			scroll = scrollTarget = Math.max(0, Math.min(maxScroll, scrollTarget));
		}
		scrollTarget = Math.max(0, Math.min(maxScroll, scrollTarget));
		scroll += (scrollTarget - scroll) * Math.min(1, dt * 16);
		g.scissor(x1 - 1, y, x2 + 1, y2);
		int top = y - (int) Math.round(scroll);
		if (hero) {
			if (top + HERO > y) hero(g, list, x1, top, x2 - 6, top + HERO);
			top += HERO + GAP;
		}
		hoverNext = null;
		for (int i = 0; i < list.size(); i++) {
			int cy = top + i / cols * (cardH + GAP) + enter(i), cx = x1 + i % cols * (cardW + GAP);
			if (cy + cardH >= y && cy <= y2) card(g, list.get(i), cx, cy, cx + cardW, cy + cardH, imageH);
		}
		live = hovered.of(hoverNext, dt);
		hover = hoverNext;
		g.endScissor();
		if (maxScroll > 0) {
			int track = y2 - y, thumb = Math.max(16, track * track / content), ty = y + (int) ((track - thumb) * scroll / maxScroll);
			g.fill(x2 - 2, ty, x2, ty + thumb, Theme.LINE_STRONG);
		}
	}

	/** Kartlar sırayla aşağıdan kayarak gelir. */
	private int enter(int index) {
		if (Platform.devShots()) return 0;
		float rest = 1 - Math.max(0, Math.min(1, ((System.nanoTime() - gridAt) / 1e6f - index % 16 * 24) / 260f));
		return Math.round(rest * rest * rest * 26);
	}

	/** Tür düğmeleri; sığmazsa yalnızca simgeler kalır. Dönen değer satırın altı. */
	private int chips(Gfx g, int x1, int y, int x2) {
		List<String> all = new ArrayList<>();
		all.add("");
		all.addAll(KINDS);
		int total = -4;
		for (String s : all) total += 28 + font().width(chip(s));
		boolean labels = total <= x2 - x1;
		int x = x1;
		for (final String s : all) {
			String label = chip(s);
			int w = labels ? 24 + font().width(label) : 20;
			boolean on = slot.equals(s), hov = hit(x, y, x + w, y + 18, () -> {
				slot = s;
				restart();
			});
			Theme.notched(g, x, y, x + w, y + 18, 3, on ? Theme.withAlpha(Theme.accent(), 0x48) : hov ? 0x22FFFFFF : 0x10FFFFFF);
			Theme.notchedOutline(g, x, y, x + w, y + 18, 3, on ? Theme.accent() : Theme.LINE);
			int tint = on || hov ? Theme.TEXT : Theme.MUTED;
			PixelIcons.drawCentered(g, s.isEmpty() ? "grid" : icon(s), x + 10, y + 9, 1, tint);
			if (labels) g.text(label, x + 18, y + 5, tint, false);
			else if (hov) tipNow(label);
			x += w + 4;
		}
		return y + 18;
	}

	private static String chip(String slot) { return L.t(slot.isEmpty() ? "wardrobe.all" : "wardrobe.slot." + slot); }

	/** Öne çıkan ürün: katalogun ilk üçü sırayla. */
	private void hero(Gfx g, List<Entry> list, int x1, int y1, int x2, int y2) {
		int n = Math.min(3, list.size()), index = Platform.devShots() ? 0 : (int) ((System.nanoTime() - openedAt) / 6_000_000_000L % n);
		final Entry e = list.get(index);
		int tint = color(e.rarity), artW = Math.min((x2 - x1) * 45 / 100, 150), clip1 = Math.max(gridY1, y1), clip2 = Math.min(gridY2, y2);
		boolean hov = hit(x1, clip1, x2, clip2, () -> preview(e));
		Theme.notched(g, x1, y1, x2, y2, 6, 0xF2101219);
		g.gradient(x1 + 1, y1 + 6, x2 - 1, y2 - 6, Theme.withAlpha(tint, hov ? 0x40 : 0x2A), Theme.withAlpha(tint, 0x0A));
		g.endScissor();
		g.scissor(x1 + 1, Math.max(gridY1, y1 + 1), x2 - 1, Math.max(gridY1, y2 - 1));
		image(g, Glows.light(tint), x2 - artW - 20, y1 - 40, artW + 30, HERO + 80);
		int h = HERO + 14, w = h * Portraits.W / Portraits.H;
		image(g, Portraits.of(e), x2 - w - 14, y1 - 2, w, h);
		g.endScissor();
		g.scissor(gridX1 - 1, gridY1, gridX2 + 1, gridY2);
		Theme.notchedOutline(g, x1, y1, x2, y2, 6, Theme.withAlpha(tint, hov ? 0xC0 : 0x60));
		int x = x1 + 12, room = x2 - x1 - artW - 20;
		Theme.scaledText(g, L.up("wardrobe.featured"), x, y1 + 10, 0.75f, tint, false);
		Theme.scaledText(g, Theme.ellipsize(e.name, (int) (room / 1.5f)), x, y1 + 20, 1.5f, Theme.TEXT, true);
		lines(g, e.description, x, y1 + 37, room, 1, Theme.MUTED);
		Theme.scaledText(g, Theme.ellipsize(kind(e), (int) (room / 0.85f)), x, y1 + 50, 0.85f, tint, false);
		for (int i = 0; i < n; i++) g.fill(x + i * 14, y2 - 10, x + i * 14 + 11, y2 - 8, i == index ? tint : Theme.LINE_STRONG);
	}

	private void card(Gfx g, final Entry e, int x1, int y1, int x2, int y2, int imageH) {
		boolean owned = Wardrobe.owns(e.id), worn = Wardrobe.wears(e.id), shown = inspects(e);
		int tint = color(e.rarity), clip1 = Math.max(gridY1, y1), clip2 = Math.min(gridY2, y2);
		boolean hov = clip2 > clip1 && hit(x1, clip1, x2, clip2, () -> preview(e));
		Float before = lift.get(e.id);
		float up = before == null ? 0 : before;
		up += ((hov ? 1 : 0) - up) * Math.min(1, dt * 14);
		lift.put(e.id, up);
		int raise = Math.round(up * 2);
		y1 -= raise;
		y2 -= raise;
		Theme.notched(g, x1, y1, x2, y2, 5, hov ? 0xF21A1D27 : 0xE4121419);
		g.gradient(x1 + 1, y1 + 5, x2 - 1, y1 + 4 + imageH, Theme.withAlpha(tint, 0x08), Theme.withAlpha(tint, 0x24 + (int) (up * 0x26)));
		Texture picture = Portraits.of(e);
		if (hov) {
			hoverNext = e;
			// Bir önceki karede çizilen canlı resim.
			if (live != null && hover != null && hover.id.equals(e.id)) picture = live;
		}
		int pictureW = imageH * Portraits.W / Portraits.H;
		if (picture != null) image(g, picture, (x1 + x2 - pictureW) / 2, y1 + 3, pictureW, imageH);
		else spinner(g, (x1 + x2) / 2, y1 + imageH / 2, tint);
		Theme.notchedOutline(g, x1, y1, x2, y2, 5, shown ? Theme.accent() : worn ? GREEN : hov ? tint : Theme.LINE);
		g.fill(x1 + 1, y1 + imageH + 3, x2 - 1, y1 + imageH + 4, Theme.withAlpha(tint, 0xB0));
		// Rozetler: solda yeni, sağda takılı.
		if (e.isNew && !owned) badge(g, L.up("wardrobe.new"), x1 + 5, y1 + 5, false, Theme.accent(), Theme.TEXT);
		if (worn) badge(g, L.up("wardrobe.worn"), x2 - 4, y1 + 5, true, GREEN, INK);
		int y = y1 + imageH + 8;
		g.text(Theme.ellipsize(e.name, x2 - x1 - 10), x1 + 5, y, Theme.TEXT, false);
		Theme.scaledText(g, Theme.ellipsize(kind(e), (int) ((x2 - x1 - 10) / 0.75f)), x1 + 5, y + 11, 0.75f, tint, false);
		// Yarısı görünen düğme, altındaki çubuğun ya da filtrelerin tıklamasını almasın.
		if (y2 - 36 >= gridY1 && y2 - 20 <= gridY2) previewButton(g, e, x1 + 4, y2 - 36, x2 - 4, y2 - 20);
		if (y2 - 18 >= gridY1 && y2 - 4 <= gridY2) action(g, e, x1 + 4, y2 - 18, x2 - 4, y2 - 4);
	}

	private void badge(Gfx g, String text, int x, int y, boolean right, int color, int ink) {
		int w = (int) Math.ceil(font().width(text) * 0.7f) + 6;
		if (right) x -= w;
		Theme.notched(g, x, y, x + w, y + 10, 2, color);
		Theme.scaledText(g, text, x + 3, y + 2, 0.7f, ink, false);
	}

	private static void spinner(Gfx g, int cx, int cy, int color) {
		int step = (int) (System.nanoTime() / 120_000_000L % 8);
		for (int i = 0; i < 8; i++) {
			int x = cx + (int) Math.round(Math.cos(i * Math.PI / 4) * 8), y = cy + (int) Math.round(Math.sin(i * Math.PI / 4) * 8);
			g.fill(x - 1, y - 1, x + 1, y + 1, Theme.withAlpha(color, 255 - (step - i + 8) % 8 * 30));
		}
	}

	private void empty(Gfx g, int x1, int y1, int x2, int y2) {
		int cx = (x1 + x2) / 2, cy = (y1 + y2) / 2 - 20;
		if (mine && (Wardrobe.signedOut() || Wardrobe.unreachable())) {
			boolean out = Wardrobe.signedOut();
			message(g, "user", L.t(out ? "wardrobe.signinTitle" : "wardrobe.offlineTitle"), L.t(out ? "wardrobe.signinText" : "wardrobe.offline"), cx, cy, x2 - x1);
			if (out) signIn(g, cx - 95, cy + 46, cx + 95, cy + 66);
			return;
		}
		if (Wardrobe.loading()) {
			spinner(g, cx, cy, Theme.accent());
			return;
		}
		if (Wardrobe.failed()) {
			message(g, "cloud", L.t("wardrobe.failedTitle"), L.t("wardrobe.failed"), cx, cy, x2 - x1);
			button(g, cx - 60, cy + 46, cx + 60, cy + 66, L.up("wardrobe.retry"), Style.PRIMARY, Wardrobe::refresh);
			return;
		}
		final boolean filtered = !search.value().isEmpty() || !slot.isEmpty();
		String text = filtered ? "wardrobe.none" : mine ? "wardrobe.mineEmpty" : "wardrobe.empty";
		message(g, "shirt", L.t(text + "Title"), L.t(text), cx, cy, x2 - x1);
		if (filtered || mine) button(g, cx - 60, cy + 46, cx + 60, cy + 66, L.up(filtered ? "wardrobe.clear" : "wardrobe.toMarket"), Style.SECONDARY, () -> {
			if (!filtered) mine = false;
			slot = "";
			search.set("");
			restart();
		});
	}

	private void message(Gfx g, String icon, String title, String text, int cx, int cy, int room) {
		PixelIcons.drawCentered(g, icon, cx, cy - 18, 2, Theme.FAINT);
		Draw.centeredText(g, title, cx, cy + 2, Theme.TEXT, false);
		int y = cy + 16;
		for (String l : font().split(text, Math.min(room - 20, 260))) {
			Draw.centeredText(g, l, cx, y, Theme.MUTED, false);
			y += 10;
		}
	}

	// --- Girdi ---

	/** ESC önce önizlemeyi kapatır. */
	@Override protected boolean shouldCloseOnEsc() {
		if (!inspecting) return true;
		closePreview();
		return false;
	}

	@Override public boolean mouseClicked(double x, double y, int button) {
		if (super.mouseClicked(x, y, button)) return true;
		if (button != Keys.MOUSE_LEFT || overlayOpen() || x < stageX1 || x >= stageX2 || y < stageY1 || y >= stageY2) return false;
		stage.press();
		return true;
	}

	@Override public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
		return button == Keys.MOUSE_LEFT && stage.dragged(dx, dy) || super.mouseDragged(x, y, button, dx, dy);
	}

	@Override public boolean mouseReleased(double x, double y, int button) {
		return button == Keys.MOUSE_LEFT && stage.released() || super.mouseReleased(x, y, button);
	}

	@Override public boolean mouseScrolled(double x, double y, double h, double v) {
		if (x >= gridX1 && x < gridX2 && y >= gridY1 && y < gridY2) {
			scrollTarget = Math.max(0, Math.min(maxScroll, scrollTarget - v * 44));
			return true;
		}
		if (inspecting && x >= stageX1 && x < stageX2 && y >= stageY1 && y < stageY2) {
			stage.zoom(v);
			return true;
		}
		return super.mouseScrolled(x, y, h, v);
	}
}
