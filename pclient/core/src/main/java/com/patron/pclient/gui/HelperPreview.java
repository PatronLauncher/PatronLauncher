package com.patron.pclient.gui;

import com.patron.pclient.L;
import com.patron.pclient.platform.Gfx;
import java.util.List;

/**
 * Yapı atölyesinin yardımcılarını anlatan küçük canlı resimler: oyuncu bir özelliğin ne yaptığını okumadan görür. Düz
 * dikdörtgenlerle çizilir; her sürümde aynıdır.
 */
final class HelperPreview {
	static final String CARRY = "carry", EASY = "easy", LINES = "lines", HOLD = "hold", GUARD = "guard", EDIT = "edit", PICK = "pick";
	private static final int SKY = 0xFF22344F, GROUND = 0xFF3F7A3A, DIRT = 0xFF6B4A2F, PLANK = 0xFFA4824F, PLANK_DARK = 0xFF7C5F36, GHOST = 0x7096D2FF, LINE = 0xE0D7F0FF;

	private HelperPreview() {}

	/** Kart: başlık, canlı resim ve açıklama; x1, y1 sol üst köşe. Yüksekliği döner. */
	static int card(Gfx g, String kind, int x1, int y1, int w) {
		List<String> text = Theme.font().split(L.t("builds.preview." + kind), w - 16);
		int picH = 74, h = 10 + 12 + picH + 8 + text.size() * 10 + 8;
		Theme.notched(g, x1, y1, x1 + w, y1 + h, 5, 0xF00B0C12);
		Theme.notchedOutline(g, x1, y1, x1 + w, y1 + h, 5, Theme.LINE_STRONG);
		g.fill(x1 + 6, y1, x1 + 40, y1 + 1, Theme.accent());
		g.text(L.t("builds.preview." + kind + ".title"), x1 + 8, y1 + 8, Theme.TEXT, false);
		int px = x1 + 8, py = y1 + 22, pw = w - 16;
		g.scissor(px, py, px + pw, py + picH);
		long ms = System.currentTimeMillis();
		if (kind.equals(CARRY)) carry(g, px, py, pw, picH, ms);
		else if (kind.equals(EASY)) easy(g, px, py, pw, picH, ms);
		else if (kind.equals(HOLD)) hold(g, px, py, pw, picH, ms);
		else if (kind.equals(GUARD)) guard(g, px, py, pw, picH, ms);
		else if (kind.equals(EDIT)) edit(g, px, py, pw, picH, ms);
		else if (kind.equals(PICK)) pick(g, px, py, pw, picH, ms);
		else lines(g, px, py, pw, picH);
		g.endScissor();
		g.outline(px, py, pw, picH, Theme.LINE);
		int y = py + picH + 8;
		for (String l : text) {
			g.text(l, x1 + 8, y, Theme.MUTED, false);
			y += 10;
		}
		return h;
	}

	private static void scene(Gfx g, int x, int y, int w, int h) {
		g.gradient(x, y, x + w, y + h, SKY, 0xFF3A5677);
		g.fill(x, y + h - 14, x + w, y + h - 10, GROUND);
		g.fill(x, y + h - 10, x + w, y + h, DIRT);
	}

	/** Blok (yandan): dolu ya da hayalet; lines: hayaletin kenar çizgisi. */
	private static void block(Gfx g, int x, int y, int s, boolean ghost, boolean lines) {
		if (!ghost) {
			g.fill(x, y, x + s, y + s, PLANK);
			g.fill(x, y + s / 2, x + s, y + s / 2 + 1, PLANK_DARK);
			g.fill(x, y + s - 1, x + s, y + s, PLANK_DARK);
			return;
		}
		g.fill(x, y, x + s, y + s, GHOST);
		if (lines) g.outline(x, y, s, s, LINE);
	}

	/** Küçük ev: 3×3 blok ve çatı. */
	private static void house(Gfx g, int x, int ground, int s, boolean ghost) {
		for (int bx = 0; bx < 3; bx++) for (int by = 1; by <= 2; by++) block(g, x + bx * s, ground - by * s, s, ghost, true);
		for (int i = 0; i < 4; i++) g.fill(x - s / 2 + i * s / 2, ground - 3 * s - i * 2 + 6, x + 3 * s + s / 2 - i * s / 2, ground - 3 * s - i * 2 + 8, ghost ? GHOST : 0xFF8A3B2C);
	}

	private static void crosshair(Gfx g, int x, int y) {
		g.fill(x - 3, y, x + 4, y + 1, 0xFFFFFFFF);
		g.fill(x, y - 3, x + 1, y + 4, 0xFFFFFFFF);
	}

	/** Yapı nişangahı izler; sol tıkla yere bırakılır. */
	private static void carry(Gfx g, int x, int y, int w, int h, long ms) {
		scene(g, x, y, w, h);
		double t = ms % 4000 / 4000.0;
		int ground = y + h - 14, s = 9;
		// İlk üç saniye nişangah sağa sola gezer, yapı onu izler; sonra bırakılır.
		double move = t < 0.7 ? 0.5 - 0.5 * Math.cos(t / 0.7 * Math.PI * 2) : 0;
		int cx = x + 30 + (int) (move * (w - 80)), hx = cx - s * 3 / 2;
		house(g, hx, ground, s, t < 0.75);
		crosshair(g, cx, y + h / 2 - 8);
		BuildControls.mouse(g, x + w - 14, y + 5, t >= 0.7 && t < 0.8 ? "left" : "none");
	}

	/** Bakılan hayalet hücresine sağ tıkla doğru blok konur. */
	private static void easy(Gfx g, int x, int y, int w, int h, long ms) {
		scene(g, x, y, w, h);
		double t = ms % 3600 / 3600.0;
		int ground = y + h - 14, s = 12, left = x + (w - 5 * s) / 2;
		int placed = t < 0.3 ? 2 : t < 0.55 ? 3 : t < 0.8 ? 4 : 5;
		for (int i = 0; i < 5; i++) block(g, left + i * s, ground - s, s, i >= placed, true);
		for (int i = 0; i < 5; i++) block(g, left + i * s, ground - 2 * s, s, true, true);
		int target = Math.min(4, placed);
		crosshair(g, left + target * s + s / 2, ground - s - s / 2);
		double phase = t < 0.3 ? t / 0.3 : t < 0.55 ? (t - 0.3) / 0.25 : t < 0.8 ? (t - 0.55) / 0.25 : 0;
		BuildControls.mouse(g, x + w - 14, y + 5, phase > 0.75 ? "right" : "none");
	}

	/** Sağ tık basılı tutulurken nişangah gezdikçe bloklar arka arkaya konur. */
	private static void hold(Gfx g, int x, int y, int w, int h, long ms) {
		scene(g, x, y, w, h);
		double t = ms % 3000 / 3000.0;
		int ground = y + h - 14, s = 11, n = 7, left = x + (w - n * s) / 2;
		int placed = t < 0.8 ? (int) (t / 0.8 * (n + 1)) : n;
		for (int i = 0; i < n; i++) block(g, left + i * s, ground - s, s, i >= placed, true);
		crosshair(g, left + Math.min(n - 1, placed) * s + s / 2, ground - s - s / 2);
		BuildControls.mouse(g, x + w - 14, y + 5, t < 0.8 ? "right" : "none");
	}

	/** Yapının içinde boş kalması gereken yere blok konamaz. */
	private static void guard(Gfx g, int x, int y, int w, int h, long ms) {
		scene(g, x, y, w, h);
		double t = ms % 2400 / 2400.0;
		int ground = y + h - 14, s = 12, left = x + (w - 5 * s) / 2;
		for (int i = 0; i < 5; i++) block(g, left + i * s, ground - s, s, false, false);
		// Kapı boşluğu: ortadaki hücre boş kalmalı.
		for (int i = 0; i < 5; i++) if (i != 2) block(g, left + i * s, ground - 2 * s, s, true, true);
		int cx = left + 2 * s + s / 2, cy = ground - 2 * s + s / 2;
		crosshair(g, cx, cy);
		if (t > 0.4 && t < 0.75) {
			for (int i = -4; i <= 4; i++) {
				g.fill(cx + i, cy + i, cx + i + 1, cy + i + 1, 0xFFFF4A4A);
				g.fill(cx + i, cy - i, cx + i + 1, cy - i + 1, 0xFFFF4A4A);
			}
		}
		BuildControls.mouse(g, x + w - 14, y + 5, t > 0.35 && t < 0.5 ? "right" : "none");
	}

	/** Gereken blok envanterden kendiliğinden ele alınır. */
	private static void pick(Gfx g, int x, int y, int w, int h, long ms) {
		g.fill(x, y, x + w, y + h, 0xFF1A1C24);
		double t = ms % 2800 / 2800.0;
		int slots = 9, s = 14, left = x + (w - slots * s) / 2, bar = y + h - 20;
		int selected = t < 0.4 ? 1 : 6;
		for (int i = 0; i < slots; i++) {
			g.fill(left + i * s, bar, left + i * s + s - 1, bar + s - 1, 0xFF2E313C);
			if (i == 6 || i == 3) g.fill(left + i * s + 3, bar + 3, left + i * s + s - 4, bar + s - 4, i == 6 ? PLANK : 0xFF8E8E8E);
		}
		g.outline(left + selected * s - 1, bar - 1, s + 1, s + 1, 0xFFFFFFFF);
		int bx = x + w / 2 - 6, by = y + 12;
		block(g, bx, by, 12, t < 0.6, true);
		crosshair(g, bx + 6, by + 6);
	}

	/** Dünyada düzenleme: sol tık bloğu yapıdan çıkarır, sağ tık ekler. */
	private static void edit(Gfx g, int x, int y, int w, int h, long ms) {
		scene(g, x, y, w, h);
		double t = ms % 4000 / 4000.0;
		int ground = y + h - 14, s = 11, left = x + (w - 4 * s) / 2;
		boolean removed = t > 0.25, added = t > 0.6;
		for (int bx = 0; bx < 4; bx++) for (int by = 1; by <= 3; by++) {
			if (removed && bx == 1 && by == 2) continue;
			block(g, left + bx * s, ground - by * s, s, true, true);
		}
		if (added) block(g, left + 4 * s, ground - s, s, true, true);
		g.outline(left - 2, ground - 3 * s - 2, (added ? 5 : 4) * s + 4, 3 * s + 2, 0xE0FFB454);
		crosshair(g, added || t > 0.45 ? left + 4 * s + s / 2 : left + s + s / 2, ground - (added || t > 0.45 ? 1 : 2) * s + s / 2);
		BuildControls.mouse(g, x + w - 14, y + 5, t > 0.15 && t < 0.25 ? "left" : t > 0.5 && t < 0.6 ? "right" : "none");
	}

	/** Kenar çizgileri kapalı ve açık. */
	private static void lines(Gfx g, int x, int y, int w, int h) {
		scene(g, x, y, w, h);
		int ground = y + h - 14, s = 10, half = w / 2;
		for (int side = 0; side < 2; side++) {
			int left = x + side * half + (half - 3 * s) / 2;
			for (int bx = 0; bx < 3; bx++) for (int by = 1; by <= 3; by++) block(g, left + bx * s, ground - by * s, s, true, side == 1);
			String label = L.t(side == 0 ? "builds.preview.off" : "builds.preview.on");
			g.text(label, x + side * half + (half - Theme.font().width(label)) / 2, y + 5, 0xFFFFFFFF, true);
		}
	}
}
