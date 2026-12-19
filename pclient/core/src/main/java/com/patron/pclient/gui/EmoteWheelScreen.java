package com.patron.pclient.gui;

import com.patron.pclient.L;
import com.patron.pclient.bridge.Patron;
import com.patron.pclient.cosmetics.Emotes;
import com.patron.pclient.cosmetics.Wardrobe;
import com.patron.pclient.cosmetics.Wardrobe.Entry;
import com.patron.pclient.module.ModuleManager;
import com.patron.pclient.module.setting.KeySetting;
import com.patron.pclient.modules.CosmeticsModule;
import com.patron.pclient.platform.Gfx;
import com.patron.pclient.platform.Keys;
import com.patron.pclient.platform.Platform;
import com.patron.pclient.platform.Texture;
import java.util.List;

/**
 * Oyun sürerken açılan emote çarkı: sahip olunan emote'lar imlecin yönüyle seçilir. Tıklayınca ya da basılı tutulan tuş
 * bırakılınca emote oynar; tuşa kısaca basılırsa çark açık kalır.
 */
public final class EmoteWheelScreen extends PcScreen {
	private static final int PAGE = 8, TILE_W = 74, TILE_H = 76, DEAD = 22;
	/** Tuş bundan uzun basılı kaldıysa bırakınca seçim yapılır. */
	private static final long HOLD_NS = 260_000_000L;

	private final LivePortrait live = new LivePortrait("pclient-emote-live");
	private final float[] grown = new float[PAGE];
	private final long openedAt = System.nanoTime();
	private boolean holding = true;
	private int page;
	private Entry pointed;

	public EmoteWheelScreen() {
		super("title.emotes", null);
		Wardrobe.refreshOwned();
	}

	@Override protected String dock() { return null; }

	/** Oyun arkada görünür. */
	@Override public Background background() { return Background.NONE; }

	private static KeySetting key() { return ModuleManager.get(CosmeticsModule.class).emoteKey; }

	@Override public void onClose() {
		Platform.screens().open(null);
		Platform.game().grabMouse();
	}

	private void play(Entry e) {
		onClose();
		if (e != null) Emotes.play(e);
	}

	@Override protected void drawBackground(Gfx g) { g.fill(0, 0, width, height, 0x70050609); }

	@Override protected void draw(Gfx g, int mx, int my) {
		List<Entry> all = Wardrobe.emotes();
		int cx = width / 2, cy = height / 2, pages = Math.max(1, (all.size() + PAGE - 1) / PAGE);
		page = Math.min(page, pages - 1);
		List<Entry> list = all.subList(page * PAGE, Math.min(all.size(), (page + 1) * PAGE));
		int before = -1;
		for (int i = 0; i < list.size(); i++) if (list.get(i) == pointed) before = i;
		int at = list.isEmpty() ? -1 : pick(mx - cx, my - cy, list.size(), before);
		pointed = at < 0 ? null : list.get(at);
		if (holding && !key().isDown()) {
			holding = false;
			if (System.nanoTime() - openedAt > HOLD_NS && pointed != null) {
				play(pointed);
				return;
			}
		}
		if (list.isEmpty()) {
			empty(g, cx, cy);
			return;
		}
		Texture moving = live.of(pointed, dt);
		// Az emote'ta küçük, çok emote'ta kutular birbirine değmeyecek kadar geniş bir çember.
		int radius = Math.min(list.size() <= 4 ? 88 : 108, Math.min(width, height) / 2 - TILE_H / 2 - 6);
		int glow = radius * 3;
		Texture light = Glows.light(pointed == null ? Theme.accent() : WardrobeScreen.color(pointed.rarity));
		if (light != null) g.blit(light, cx - glow / 2, cy - glow / 2, 0, 0, glow, glow, light.width(), light.height(), light.width(), light.height());
		for (int i = 0; i < list.size(); i++) {
			grown[i] += ((i == at ? 1 : 0) - grown[i]) * (Platform.devShots() ? 1 : Math.min(1, dt * 16));
			double a = angle(i, list.size());
			float out = radius + grown[i] * 7;
			tile(g, list.get(i), cx + (int) Math.round(Math.cos(a) * out), cy + (int) Math.round(Math.sin(a) * out), i == at, i == at ? moving : null);
		}
		center(g, cx, cy, mx - cx, my - cy);
		if (pages > 1) Draw.centeredText(g, L.t("emote.page", page + 1, pages), cx, cy + 26, Theme.FAINT, true);
		Draw.centeredText(g, L.t("emote.hint", key().display()), cx, Math.min(height - 12, cy + radius + TILE_H / 2 + 14), Theme.TEXT, true);
	}

	/** İlk emote üstte; saat yönünde. */
	static double angle(int i, int count) { return -Math.PI / 2 + i * 2 * Math.PI / count; }

	/** İmlecin gösterdiği emote: yönü en yakın olan; imleç ortadaysa önceki seçim kalır. */
	static int pick(double dx, double dy, int count, int before) {
		if (dx * dx + dy * dy < DEAD * DEAD || Math.abs(dx) > 5000) return before;
		int i = (int) Math.round((Math.atan2(dy, dx) + Math.PI / 2) / (2 * Math.PI / count));
		return Math.floorMod(i, count);
	}

	private void tile(Gfx g, Entry e, int cx, int cy, boolean on, Texture moving) {
		int tint = WardrobeScreen.color(e.rarity), grow = on ? 3 : 0;
		int x1 = cx - TILE_W / 2 - grow, y1 = cy - TILE_H / 2 - grow, x2 = cx + TILE_W / 2 + grow, y2 = cy + TILE_H / 2 + grow, name = y2 - 14;
		Theme.notched(g, x1, y1, x2, y2, 5, on ? 0xF61C1F2A : 0xE60E1017);
		g.gradient(x1 + 1, y1 + 5, x2 - 1, name, Theme.withAlpha(tint, 0x08), Theme.withAlpha(tint, on ? 0x58 : 0x28));
		Texture picture = moving != null ? moving : Portraits.of(e);
		int h = name - y1 - 4, w = h * Portraits.W / Portraits.H;
		if (picture != null) g.blit(picture, cx - w / 2, y1 + 3, 0, 0, w, h, picture.width(), picture.height(), picture.width(), picture.height());
		g.fill(x1 + 1, name, x2 - 1, name + 1, Theme.withAlpha(tint, 0xB0));
		float scale = 0.8f;
		String label = Theme.ellipsize(e.name, (int) ((x2 - x1 - 8) / scale));
		Theme.scaledText(g, label, cx - font().width(label) * scale / 2, name + 4, scale, on ? Theme.TEXT : Theme.MUTED, false);
		Theme.notchedOutline(g, x1, y1, x2, y2, 5, on ? tint : Theme.LINE);
	}

	/** Ortada imlecin yönünü gösteren küçük iz. */
	private void center(Gfx g, int cx, int cy, double dx, double dy) {
		PixelIcons.drawCentered(g, "emote", cx, cy, 2, pointed == null ? Theme.MUTED : Theme.TEXT);
		double length = Math.hypot(dx, dy);
		if (pointed == null || length < DEAD || length > 5000) return;
		int color = WardrobeScreen.color(pointed.rarity);
		for (int i = 0; i < 4; i++) {
			int x = cx + (int) Math.round(dx / length * (18 + i * 5)), y = cy + (int) Math.round(dy / length * (18 + i * 5));
			g.fill(x - 1, y - 1, x + 1, y + 1, Theme.withAlpha(color, 0x60 + i * 0x30));
		}
	}

	/** Henüz emote yok: nereden alınacağı. */
	private void empty(Gfx g, int cx, int cy) {
		boolean out = Wardrobe.signedOut(), offline = Wardrobe.unreachable(), known = Wardrobe.ready() || out || offline;
		int w = Math.min(width - 20, 250), x1 = cx - w / 2, y1 = cy - 56, x2 = x1 + w, y2 = cy + 50;
		Theme.notched(g, x1, y1, x2, y2, 6, 0xF40B0C12);
		Theme.notchedOutline(g, x1, y1, x2, y2, 6, Theme.LINE);
		PixelIcons.drawCentered(g, "emote", cx, y1 + 20, 2, Theme.MUTED);
		if (!known) {
			Draw.centeredText(g, L.t("emote.loading"), cx, cy, Theme.MUTED, false);
			return;
		}
		Draw.centeredText(g, L.t(out ? "wardrobe.signinTitle" : offline ? "wardrobe.offlineTitle" : "emote.emptyTitle"), cx, y1 + 38, Theme.TEXT, false);
		int y = y1 + 51;
		for (String l : font().split(L.t(out ? "wardrobe.signinText" : offline ? "wardrobe.offline" : "emote.empty"), w - 20)) {
			if (y > y2 - 32) break;
			Draw.centeredText(g, l, cx, y, Theme.MUTED, false);
			y += 10;
		}
		if (out) button(g, cx - 80, y2 - 24, cx + 80, y2 - 6, L.t(Patron.busy() ? "patron.opening" : "patron.login"), Style.PRIMARY, Patron::login);
		else if (!offline) button(g, cx - 80, y2 - 24, cx + 80, y2 - 6, L.up("wardrobe.toMarket"), Style.PRIMARY, () -> Platform.screens().open(WardrobeScreen.emotes()));
	}

	// --- Girdi ---

	@Override public boolean mouseClicked(double x, double y, int button) {
		if (super.mouseClicked(x, y, button)) return true;
		if (button == Keys.MOUSE_LEFT && pointed != null) play(pointed);
		else onClose();
		return true;
	}

	@Override public boolean mouseScrolled(double x, double y, double h, double v) {
		int pages = (Wardrobe.emotes().size() + PAGE - 1) / PAGE;
		if (pages < 2) return false;
		page = Math.floorMod(page + (v < 0 ? 1 : -1), pages);
		pointed = null;
		return true;
	}

	@Override public boolean keyPressed(int key, int scancode, int mods) {
		if (key == key().get()) {
			// Basılı tutulan tuşun tekrarı çarkı kapatmaz.
			if (!holding) onClose();
			return true;
		}
		return super.keyPressed(key, scancode, mods);
	}
}
