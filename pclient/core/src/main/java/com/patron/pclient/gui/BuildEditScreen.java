package com.patron.pclient.gui;

import com.patron.pclient.L;
import com.patron.pclient.builds.BlockDef;
import com.patron.pclient.builds.Blueprint;
import com.patron.pclient.builds.Families;
import com.patron.pclient.builds.Miniature;
import com.patron.pclient.builds.Workshop;
import com.patron.pclient.platform.Async;
import com.patron.pclient.platform.Gfx;
import com.patron.pclient.platform.ItemInfo;
import com.patron.pclient.platform.Keys;
import com.patron.pclient.platform.Platform;
import com.patron.pclient.platform.ScreenRef;
import com.patron.pclient.platform.Texture;
import com.patron.pclient.platform.WorldPort;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Yapının bloklarını değiştirme: solda yapının 3B resmi, sağda içindeki blok türleri. Bir türe tıklanınca aynı biçimin başka
 * ağaç, taş ya da renkteki karşılıkları simgeleriyle görünür; tek tıkla değişir, resim hemen yenilenir. Değişiklikler yapıyla
 * birlikte saklanır, istenince geri alınır.
 */
public final class BuildEditScreen extends PcScreen {
	private final LiveImage image = new LiveImage("pclient-build-edit");
	private Miniature model;
	/** Resmi çizilen değişiklikler; değişince yeni resim hazırlanır. */
	private Map<String, String> drawnSwaps;
	private boolean loading;
	private float yaw = 35, pitch = 26, zoom = 1;
	private float drawnYaw = Float.NaN, drawnPitch, drawnZoom;
	private int drawnW, drawnH;
	private boolean drawnFine, turning;
	private long movedAt;
	private int modelX1, modelX2, modelY1, modelY2, listY1, listY2;
	private double scroll, maxScroll;
	/** Seçili blok türü (asıl adıyla). */
	private String selected;
	/** Blok adı → yapıda kaç tane (asıl yapıda, sırayla). */
	private final Map<String, Integer> counts = new LinkedHashMap<>();
	private final Map<String, ItemInfo> items = new HashMap<>();

	public BuildEditScreen(ScreenRef parent) {
		super("title.builds", parent);
		Workshop.Site site = Workshop.site();
		if (site == null) return;
		Blueprint b = site.original();
		int[] n = b.counts();
		Map<String, Integer> all = new TreeMap<>();
		for (int i = 1; i < b.palette.length; i++) all.merge(b.palette[i].name, n[i], Integer::sum);
		all.entrySet().stream().sorted((x, y) -> Integer.compare(y.getValue(), x.getValue())).forEach(e -> counts.put(e.getKey(), e.getValue()));
	}

	@Override protected String dock() { return null; }

	@Override public void tick() {
		Workshop.Site site = Workshop.site();
		if (site == null) {
			onClose();
			return;
		}
		if (loading || site.swaps().equals(drawnSwaps)) return;
		loading = true;
		final Map<String, String> now = new TreeMap<>(site.swaps());
		final Blueprint b = site.edited();
		Async.io(() -> new Miniature(b)).whenComplete((m, failure) -> Platform.game().execute(() -> {
			loading = false;
			if (m == null) return;
			model = m;
			drawnSwaps = now;
			drawnYaw = Float.NaN;
		}));
	}

	private ItemInfo item(String block) {
		ItemInfo i = items.get(block);
		if (i == null && !items.containsKey(block)) {
			i = com.patron.pclient.builds.Materials.info(new BlockDef(block, java.util.Collections.<String, String>emptyMap()));
			items.put(block, i);
		}
		return i;
	}

	private String label(String block) {
		ItemInfo i = item(block);
		return i != null && !i.empty ? i.name : BuildScreen.pretty(block);
	}

	@Override protected void draw(Gfx g, int mx, int my) {
		Workshop.Site site = Workshop.site();
		if (site == null) return;
		int x1 = width < 560 ? 8 : 14, y1 = 12, x2 = width - x1, y2 = height - 44, side = Math.max(220, Math.min(300, (x2 - x1) * 40 / 100)), mid = x2 - side;
		panel(g, x1, y1, x2, y2);
		modelX1 = x1 + 1;
		modelX2 = mid;
		modelY1 = y1 + 1;
		modelY2 = y2 - 1;
		g.gradient(modelX1 + 8, modelY1 + 8, modelX2, modelY2 - 1, 0x30293750, 0x50141B29);
		drawModel(g);
		iconButton(g, x1 + 10, y1 + 12, 18, "back", this::onClose);
		g.text(Theme.ellipsize(L.t("builds.editHeader", site.name), mid - x1 - 50), x1 + 36, y1 + 17, Theme.TEXT, false);
		g.fill(mid, y1 + 10, mid + 1, y2 - 10, Theme.LINE);
		blocks(g, mid + 12, y1 + 12, x2 - 12, y2 - 12);
		int by = height - 36;
		button(g, x1, by, x1 + 140, by + 22, L.t("builds.unswapAll"), Style.GHOST, site.swaps().isEmpty() ? null : Workshop::unswapAll);
		button(g, x2 - 120, by, x2, by + 22, L.up("builds.done"), Style.PRIMARY, this::onClose);
		String note = site.swaps().isEmpty() ? L.t("builds.editHint") : L.t("builds.edited", site.swaps().size());
		Draw.centeredText(g, Theme.ellipsize(note, x2 - x1 - 280), (x1 + x2) / 2, by + 7, site.swaps().isEmpty() ? Theme.FAINT : BuildsScreen.AMBER, false);
	}

	private void drawModel(Gfx g) {
		int cx = (modelX1 + modelX2) / 2, cy = (modelY1 + modelY2) / 2, w = modelX2 - modelX1, h = modelY2 - modelY1;
		if (model == null) {
			Draw.centeredText(g, L.t("builds.loading"), cx, cy - 4, Theme.MUTED, false);
			return;
		}
		boolean moved = yaw != drawnYaw || pitch != drawnPitch || zoom != drawnZoom || w != drawnW || h != drawnH;
		boolean rested = Platform.devShots() || System.nanoTime() - movedAt > 180_000_000L;
		if (image.idle() && (moved || rested && !drawnFine)) {
			final float a = drawnYaw = yaw, p = drawnPitch = pitch, z = drawnZoom = zoom;
			drawnW = w;
			drawnH = h;
			final boolean fine = drawnFine = rested;
			final int pw = w * 2, ph = h * 2;
			final Miniature m = model;
			image.paint(pw, ph, out -> m.draw(out, pw, ph, a, p, z, fine));
		}
		Texture t = image.texture();
		if (t != null) g.blit(t, modelX1, modelY1, 0, 0, w, h, t.width(), t.height(), t.width(), t.height());
		Draw.centeredText(g, L.t("builds.modelHint"), cx, modelY2 - 14, Theme.FAINT, false);
	}

	/** Sağ taraf: hızlı ağaç türü, blok listesi ve seçilenin karşılıkları. */
	private void blocks(Gfx g, int x1, int y, int x2, int y2) {
		final WorldPort port = Platform.world();
		final Workshop.Site site = Workshop.site();
		// Yapıda ağaç bloğu varsa: bütün ağacı tek tıkla başka türe çevir.
		List<String> woods = new ArrayList<>();
		for (String name : counts.keySet()) if (Families.family(name) == Families.WOOD) woods.add(name);
		if (!woods.isEmpty() && port != null) {
			Theme.spaced(g, L.up("builds.woodType"), x1, y, Theme.FAINT, 1);
			y += 12;
			int x = x1;
			for (final String m : Families.WOOD) {
				final String planks = Families.swap("oak_planks", m, port::has);
				if (planks == null) continue;
				if (x + 18 > x2) break;
				ItemInfo icon = item(planks);
				boolean hov = hit(x, y, x + 18, y + 18, () -> swapWood(woods, m));
				Theme.notched(g, x, y, x + 18, y + 18, 2, hov ? 0x40FFFFFF : 0x14FFFFFF);
				if (icon != null && !icon.empty) g.item(icon.stack, x + 1, y + 1);
				if (hov) tipNow(L.t("builds.woodTo", label(planks)));
				x += 20;
			}
			y += 24;
		}
		// Seçilenin karşılıkları altta; liste aradaki yeri doldurur.
		int pickH = selected == null ? 0 : 84;
		Theme.spaced(g, L.up("builds.blockTypes"), x1, y, Theme.FAINT, 1);
		listY1 = y + 12;
		listY2 = y2 - pickH;
		maxScroll = Math.max(0, counts.size() * 20 - (listY2 - listY1));
		scroll = Math.max(0, Math.min(maxScroll, scroll));
		g.scissor(x1, listY1, x2, listY2);
		int ry = listY1 - (int) scroll;
		for (final Map.Entry<String, Integer> e : counts.entrySet()) {
			if (ry + 20 > listY1 && ry < listY2) row(g, e.getKey(), e.getValue(), site.swaps().get(e.getKey()), x1, ry, x2);
			ry += 20;
		}
		g.endScissor();
		BuildScreen.scrollbar(g, x2, listY1, listY2, counts.size() * 20, scroll, maxScroll);
		if (selected != null) pick(g, x1, listY2 + 6, x2, y2);
	}

	private void row(Gfx g, final String name, int count, String to, int x1, int y, int x2) {
		boolean on = name.equals(selected), hov = hover(x1, Math.max(y, listY1), x2, Math.min(y + 19, listY2)) && hit(x1, y, x2, y + 19, () -> selected = name.equals(selected) ? null : name);
		if (on || hov) Theme.notched(g, x1 - 3, y, x2 + 1, y + 19, 2, on ? Theme.withAlpha(Theme.accent(), 0x40) : 0x16FFFFFF);
		String shown = to == null ? name : to.isEmpty() ? name : to;
		ItemInfo icon = item(shown);
		if (icon != null && !icon.empty) g.item(icon.stack, x1, y + 1);
		String amount = BuildsScreen.number(count);
		int room = x2 - x1 - 26 - font().width(amount) - 8;
		if (to == null) g.text(Theme.ellipsize(label(name), room), x1 + 22, y + 6, Theme.TEXT, false);
		else {
			String text = to.isEmpty() ? L.t("builds.removed", label(name)) : label(name) + " \u2192 " + label(to);
			g.text(Theme.ellipsize(text, room), x1 + 22, y + 6, to.isEmpty() ? BuildsScreen.RED : BuildsScreen.AMBER, false);
		}
		g.text(amount, x2 - 4 - font().width(amount), y + 6, Theme.MUTED, false);
	}

	/** Seçili türün karşılıkları (simgeler), boş bırakma ve geri alma. */
	private void pick(Gfx g, int x1, int y, int x2, int y2) {
		final String name = selected;
		final WorldPort port = Platform.world();
		g.fill(x1, y - 3, x2, y - 2, Theme.LINE);
		String current = Workshop.site().swaps().get(name);
		List<String> options = port == null ? new ArrayList<String>() : Families.options(name, port::has);
		if (options.isEmpty()) g.text(Theme.ellipsize(L.t("builds.noFamily"), x2 - x1), x1, y + 4, Theme.MUTED, false);
		int x = x1, top = y;
		for (final String m : options) {
			final String block = Families.swap(name, m, port::has);
			if (x + 20 > x2) {
				x = x1;
				y += 20;
			}
			if (y + 20 > y2 - 22) break;
			boolean chosen = block.equals(current == null ? name : current);
			boolean hov = hit(x, y, x + 19, y + 19, () -> Workshop.swap(name, block.equals(name) ? null : block));
			Theme.notched(g, x, y, x + 19, y + 19, 2, chosen ? Theme.withAlpha(Theme.accent(), 0x70) : hov ? 0x40FFFFFF : 0x14FFFFFF);
			ItemInfo icon = item(block);
			if (icon != null && !icon.empty) g.item(icon.stack, x + 1, y + 1);
			if (hov) tipNow(label(block));
			x += 21;
		}
		int by = Math.max(top + 24, y2 - 18), half = (x1 + x2) / 2;
		button(g, x1, by, half - 2, by + 18, L.t("builds.leaveEmpty"), Style.GHOST, "".equals(current) ? null : () -> Workshop.swap(name, ""));
		button(g, half + 2, by, x2, by + 18, L.t("builds.original"), Style.GHOST, current == null ? null : () -> Workshop.swap(name, null));
	}

	private void swapWood(List<String> woods, String material) {
		WorldPort port = Platform.world();
		Map<String, String> changes = new LinkedHashMap<>();
		for (String name : woods) {
			String to = Families.swap(name, material, port::has);
			changes.put(name, to == null || to.equals(name) ? null : to);
		}
		Workshop.swap(changes);
	}

	// --- Girdi ---

	private boolean onModel(double x, double y) { return x >= modelX1 && x < modelX2 && y >= modelY1 && y < modelY2; }

	@Override public boolean mouseClicked(double x, double y, int button) {
		if (super.mouseClicked(x, y, button)) return true;
		turning = button == Keys.MOUSE_LEFT && onModel(x, y);
		return turning;
	}

	@Override public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
		if (!turning) return false;
		yaw = (yaw - (float) dx * 0.8f) % 360;
		pitch = Math.max(-60, Math.min(89, pitch + (float) dy * 0.6f));
		movedAt = System.nanoTime();
		return true;
	}

	@Override public boolean mouseReleased(double x, double y, int button) {
		turning = false;
		return super.mouseReleased(x, y, button);
	}

	@Override public boolean mouseScrolled(double x, double y, double h, double v) {
		if (onModel(x, y)) {
			zoom = (float) Math.max(0.6, Math.min(6, zoom * Math.pow(1.15, v)));
			movedAt = System.nanoTime();
			return true;
		}
		if (y >= listY1 && y < listY2 && x >= modelX2) {
			scroll = Math.max(0, Math.min(maxScroll, scroll - v * 40));
			return true;
		}
		return super.mouseScrolled(x, y, h, v);
	}
}
