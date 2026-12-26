package com.patron.pclient.gui;

import com.patron.pclient.L;
import com.patron.pclient.builds.Blueprint;
import com.patron.pclient.builds.Catalog;
import com.patron.pclient.builds.Materials;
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
import java.util.List;

/** Bir yapının incelenmesi: döndürülebilen 3B model, ölçüler, malzemeler ve künye; buradan dünyaya yerleştirilir. */
public final class BuildScreen extends PcScreen {
	private final String source, name;
	/** Katalogdaki yapı; oyuncunun kendi dosyasında null. */
	private final Catalog.Entry entry;
	private final LiveImage image = new LiveImage("pclient-build-model");
	private Blueprint build;
	private Miniature model;
	private List<Materials.Line> materials;
	private boolean failed, tooBig, turning;
	private int fit = -1;
	private float yaw = 35, pitch = 26, zoom = 1;
	/** Çizilmiş olan bakış; değişince yeniden çizilir. Durunca bir kez de ayrıntılı çizilir. */
	private float drawnYaw = Float.NaN, drawnPitch, drawnZoom;
	private int drawnW, drawnH;
	private boolean drawnFine;
	private long movedAt;
	private int modelX1, modelX2, modelY1, modelY2, listY1, listY2;
	private double scroll, maxScroll;

	public BuildScreen(Catalog.Entry entry, ScreenRef parent) { this("catalog:" + entry.id, entry.name, entry, parent); }

	BuildScreen(String file, String name, ScreenRef parent) { this("file:" + file, name, null, parent); }

	private BuildScreen(final String source, String name, Catalog.Entry entry, ScreenRef parent) {
		super("title.builds", parent);
		this.source = source;
		this.name = name;
		this.entry = entry;
		final WorldPort port = Platform.world();
		Async.io(() -> {
			Blueprint b = Workshop.open(source);
			return new Object[] { b, new Miniature(b), Materials.of(b, port == null ? null : port::has) };
		}).whenComplete((r, failure) -> Platform.game().execute(() -> {
			if (failure != null) {
				Platform.log().warn("Yapı açılamadı: {}", source, failure);
				failed = true;
				tooBig = Blueprint.tooBig(failure);
				return;
			}
			build = (Blueprint) r[0];
			model = (Miniature) r[1];
			@SuppressWarnings("unchecked")
			List<Materials.Line> list = (List<Materials.Line>) r[2];
			materials = list;
			fit = entry != null ? entry.fit() : port == null ? -1 : build.fit(port::has);
		}));
	}

	@Override protected String dock() { return "schematics"; }

	/** Yapı dünyaya konur ve oyuna dönülür: yapı nişangahı izler, oyuncu yürüyüp yerini seçer. */
	private void place() {
		Workshop.place(source, name, build);
		com.patron.pclient.config.PClientConfig.get().buildsTips++;
		com.patron.pclient.config.PClientConfig.save();
		Platform.screens().open(null);
		Platform.game().grabMouse();
	}

	@Override protected void draw(Gfx g, int mx, int my) {
		int x1 = width < 560 ? 8 : 14, y1 = 12, x2 = width - x1, y2 = height - 44, side = Math.max(190, Math.min(270, (x2 - x1) * 34 / 100)), mid = x2 - side;
		panel(g, x1, y1, x2, y2);
		modelX1 = x1 + 1;
		modelX2 = mid;
		modelY1 = y1 + 1;
		modelY2 = y2 - 1;
		g.gradient(modelX1 + 8, modelY1 + 8, modelX2, modelY2 - 1, 0x30293750, 0x50141B29);
		drawModel(g);
		iconButton(g, x1 + 10, y1 + 12, 18, "back", this::onClose);
		g.fill(mid, y1 + 10, mid + 1, y2 - 10, Theme.LINE);
		details(g, mid + 12, y1 + 14, x2 - 12, y2 - 12);
	}

	private void drawModel(Gfx g) {
		int cx = (modelX1 + modelX2) / 2, cy = (modelY1 + modelY2) / 2, w = modelX2 - modelX1, h = modelY2 - modelY1;
		if (model == null) {
			if (tooBig) {
				// Sınırı aşan yapı: nedeni ve daha büyükleri için Litematica.
				int y = cy - 14;
				Draw.centeredText(g, L.t("builds.tooBig"), cx, y, BuildsScreen.RED, false);
				for (String l : font().split(L.t("builds.tooBigText", BuildsScreen.number(Blueprint.MAX_BLOCKS), Blueprint.MAX_SIDE), Math.max(80, w - 24))) Draw.centeredText(g, l, cx, y += 12, Theme.MUTED, false);
				return;
			}
			Draw.centeredText(g, L.t(!failed ? "builds.loading" : entry != null && entry.sha != null ? "builds.noDownload" : "builds.broken"), cx, cy - 4, failed ? BuildsScreen.RED : Theme.MUTED, false);
			return;
		}
		boolean moved = yaw != drawnYaw || pitch != drawnPitch || zoom != drawnZoom || w != drawnW || h != drawnH;
		boolean rested = Platform.devShots() || System.nanoTime() - movedAt > 180_000_000L;
		if (image.idle() && (moved || rested && !drawnFine)) {
			final float a = drawnYaw = yaw, p = drawnPitch = pitch, z = drawnZoom = zoom;
			drawnW = w;
			drawnH = h;
			final boolean fine = drawnFine = rested;
			// Ekranın gerçek çözünürlüğü (ölçek 2); dönerken de aynı boyutta kalır ki resim kaymasın.
			final int pw = w * 2, ph = h * 2;
			final Miniature m = model;
			image.paint(pw, ph, out -> m.draw(out, pw, ph, a, p, z, fine));
		}
		Texture t = image.texture();
		if (t != null) g.blit(t, modelX1, modelY1, 0, 0, w, h, t.width(), t.height(), t.width(), t.height());
		Draw.centeredText(g, L.t("builds.modelHint"), cx, modelY2 - 14, Theme.FAINT, false);
	}

	private void details(Gfx g, int x1, int y, int x2, int y2) {
		int w = x2 - x1;
		for (String l : font().split(name, (int) (w / 1.5f))) {
			Theme.scaledText(g, l, x1, y, 1.5f, Theme.TEXT, false);
			y += 15;
		}
		if (entry != null) {
			g.text(Theme.ellipsize(L.t("builds.by", entry.author), w), x1, y, Theme.MUTED, false);
			y += 12;
		}
		y += 4;
		if (build != null) {
			line(g, x1, y, x2, L.t("builds.sizeLabel"), L.t("builds.size", build.sx, build.sz, build.sy));
			line(g, x1, y + 12, x2, L.t("builds.blocksLabel"), BuildsScreen.number(build.count()));
			y += 24;
		}
		if (fit >= 0) {
			String text = BuildsScreen.fitText(fit);
			if (hover(x1, y - 1, x2, y + 10)) tip("fit", L.t(fit >= 100 ? "builds.fitFullTip" : "builds.fitPartTip", Platform.game().minecraftVersion()));
			g.text(Platform.game().minecraftVersion(), x1, y, Theme.MUTED, false);
			g.text(text, x2 - font().width(text), y, BuildsScreen.color(fit), false);
			y += 12;
		}
		int bottom = y2 - 24;
		boolean world = Platform.game().inWorld(), can = world && Workshop.supported() && build != null;
		button(g, x1, y2 - 22, x2, y2, L.up("builds.place"), can ? Style.PRIMARY : Style.SECONDARY, can ? this::place : null);
		if (!can && build != null) {
			for (String l : font().split(L.t(Workshop.supported() ? "builds.needWorld" : "builds.versionLater", Platform.game().minecraftVersion()), w)) bottom -= 10;
			int ty = bottom - 2;
			for (String l : font().split(L.t(Workshop.supported() ? "builds.needWorld" : "builds.versionLater", Platform.game().minecraftVersion()), w)) {
				g.text(l, x1, ty, BuildsScreen.AMBER, false);
				ty += 10;
			}
			bottom -= 4;
		}
		if (entry != null) bottom = credits(g, x1, bottom - 6, x2);
		materials(g, x1, y + 6, x2, bottom - 8);
	}

	private void line(Gfx g, int x1, int y, int x2, String label, String value) {
		g.text(label, x1, y, Theme.MUTED, false);
		g.text(value, x2 - font().width(value), y, Theme.TEXT, false);
	}

	/** Künye: paket, lisans ve bağlantılar; üst sınırını verir. */
	private int credits(Gfx g, int x1, int y2, int x2) {
		int y = y2 - 52, half = (x1 + x2) / 2;
		g.fill(x1, y, x2, y + 1, Theme.LINE);
		g.text(Theme.ellipsize(L.t("builds.pack", entry.pack), x2 - x1), x1, y + 7, Theme.MUTED, false);
		g.text(Theme.ellipsize(L.t("builds.license", entry.license), x2 - x1), x1, y + 18, Theme.MUTED, false);
		button(g, x1, y + 32, half - 2, y + 48, L.t("builds.source"), Style.GHOST, () -> Platform.game().openUri(entry.url));
		button(g, half + 2, y + 32, x2, y + 48, L.t("builds.licenseText"), Style.GHOST, () -> Async.io(() -> Catalog.license(entry)).whenComplete((file, failure) -> Platform.game().execute(() -> {
			if (file != null) Platform.game().openPath(file);
			else Platform.log().warn("Lisans metni açılamadı", failure);
		})));
		return y;
	}

	private void materials(Gfx g, int x1, int y1, int x2, int y2) {
		if (materials == null || y2 - y1 < 40) return;
		Theme.spaced(g, L.up("builds.materials"), x1, y1, Theme.FAINT, 1);
		listY1 = y1 + 12;
		listY2 = y2;
		maxScroll = Math.max(0, materials.size() * 17 - (listY2 - listY1));
		scroll = Math.max(0, Math.min(maxScroll, scroll));
		g.scissor(x1, listY1, x2, listY2);
		for (int i = 0; i < materials.size(); i++) {
			int y = listY1 + i * 17 - (int) scroll;
			if (y + 17 > listY1 && y < listY2) material(g, materials.get(i), x1, y, x2, BuildsScreen.number(materials.get(i).total), Theme.TEXT);
		}
		g.endScissor();
		scrollbar(g, x2, listY1, listY2, materials.size() * 17, scroll, maxScroll);
	}

	/** Malzeme satırı: simge, ad ve sayı. Dünya yokken eşyanın simgesi olmaz. */
	static void material(Gfx g, Materials.Line m, int x1, int y, int x2, String amount, int color) {
		ItemInfo info = m.info();
		int tx = x1;
		if (info != null && !info.empty) {
			g.item(info.stack, x1, y);
			tx += 20;
		}
		String name = info != null && !info.empty ? info.name : pretty(m.item);
		g.text(Theme.ellipsize(name, x2 - tx - font(amount) - 10), tx, y + 5, Theme.MUTED, false);
		g.text(amount, x2 - 4 - font(amount), y + 5, color, false);
	}

	private static int font(String s) { return Theme.font().width(s); }

	/** "oak_planks" → "Oak Planks". */
	static String pretty(String id) {
		StringBuilder out = new StringBuilder();
		for (String w : id.substring(id.indexOf(':') + 1).split("_")) if (!w.isEmpty()) out.append(out.length() == 0 ? "" : " ").append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
		return out.toString();
	}

	static void scrollbar(Gfx g, int x2, int y1, int y2, int content, double scroll, double max) {
		if (max <= 0) return;
		int view = y2 - y1, thumb = Math.max(12, view * view / content), y = y1 + (int) ((view - thumb) * scroll / max);
		g.fill(x2 - 1, y, x2 + 1, y + thumb, Theme.LINE_STRONG);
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
		if (y < listY1 || y >= listY2 || x < modelX2) return super.mouseScrolled(x, y, h, v);
		scroll = Math.max(0, Math.min(maxScroll, scroll - v * 34));
		return true;
	}
}
