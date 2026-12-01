package com.patron.pclient.module;

import com.patron.pclient.gui.Theme;
import com.patron.pclient.module.setting.BoolSetting;
import com.patron.pclient.module.setting.ColorSetting;
import com.patron.pclient.module.setting.SliderSetting;
import java.util.List;
import com.patron.pclient.platform.Fonts;
import com.patron.pclient.platform.Gfx;

/**
 * Ekranda konumlandırılabilen modül. Konum, ekranın boş alanına göre 0..1 oranıyla tutulur;
 * böylece pencere boyutu değişse de öğe ekran dışına taşmaz.
 */
public abstract class HudModule extends Module {
	public double fx, fy;
	private final double defX, defY;
	public final SliderSetting scale = add(new SliderSetting("scale", "setting.scale", 1.0, 0.5, 2.0, 0.05, "%.2fx"));
	public final BoolSetting background = add(new BoolSetting("background", "setting.background", true));
	public final com.patron.pclient.module.setting.ColorSetting color = add(new ColorSetting("color", "setting.textColor", 0xFFFFFFFF));

	/** Son çizimdeki ölçeksiz boyut (düzenleyici için). */
	protected int w = 40, h = 16;

	protected HudModule(String id, Category category, String icon, boolean on, double defX, double defY) {
		super(id, category, icon, on);
		double[] layout = DefaultLayout.position(id);
		this.defX = this.fx = layout != null ? layout[0] : defX;
		this.defY = this.fy = layout != null ? layout[1] : defY;
	}

	@Override public void resetToDefaults() {
		super.resetToDefaults();
		fx = defX;
		fy = defY;
	}

	public double defaultX() { return defX; }

	public double defaultY() { return defY; }

	/** Yalnızca konumu ve boyutu varsayılana döndürür; diğer ayarlara dokunmaz. */
	public void resetLayout() {
		fx = defX;
		fy = defY;
		scale.reset();
	}

	/** Öğeyi (0,0) noktasına ölçeksiz çizer ve boyutunu w/h olarak günceller. preview: örnek veriyle çiz. */
	protected abstract void draw(Gfx g, boolean preview);

	/** Gösterilecek bir şey yoksa false (ör. etkin iksir yokken). Önizlemede her zaman görünür. */
	public boolean visible(boolean preview) { return true; }

	public int scaledW() { return (int) Math.ceil(w * scale.get()); }

	public int scaledH() { return (int) Math.ceil(h * scale.get()); }

	public int x(int screenW) { return (int) Math.round(fx * Math.max(0, screenW - scaledW())); }

	public int y(int screenH) { return (int) Math.round(fy * Math.max(0, screenH - scaledH())); }

	public void moveTo(int x, int y, int screenW, int screenH) {
		int fw = Math.max(1, screenW - scaledW()), fh = Math.max(1, screenH - scaledH());
		fx = Math.max(0, Math.min(1, x / (double) fw));
		fy = Math.max(0, Math.min(1, y / (double) fh));
	}

	/**
	 * Köşe tutamacıyla sürüklerken yeni ölçek: farenin sabit köşeye uzaklığı (yatay + dikey), başlangıçtaki
	 * ölçekli boyuta oranlanır. Ayarın sınırları ve adımı {@link #resize} içinde uygulanır.
	 */
	public static double cornerScale(double startScale, int startW, int startH, int anchorX, int anchorY, double mx, double my) {
		double ratio = (Math.abs(mx - anchorX) + Math.abs(my - anchorY)) / Math.max(1, startW + startH);
		return startScale * ratio;
	}

	/** Ölçeği değiştirir; keepRight/keepBottom seçilen kenar, değilse sol/üst kenar yerinde kalır. */
	public void resize(double newScale, boolean keepRight, boolean keepBottom, int screenW, int screenH) {
		int left = x(screenW), top = y(screenH), right = left + scaledW(), bottom = top + scaledH();
		scale.set(newScale);
		moveTo(keepRight ? right - scaledW() : left, keepBottom ? bottom - scaledH() : top, screenW, screenH);
	}

	public final void render(Gfx g, boolean preview) {
		if (!visible(preview)) return;
		float s = scale.get().floatValue();
		g.push();
		g.translate(x(g.width()), y(g.height()));
		g.scale(s, s);
		draw(g, preview);
		g.pop();
	}

	// --- Ortak çizim yardımcıları ---

	/** Tek satırlık kutu: arka plan + metin; boyutu günceller. */
	protected void textBox(Gfx g, String text) {
		Fonts font = g.fonts();
		w = font.width(text) + 10;
		h = 16;
		if (background.on()) Theme.hudBox(g, 0, 0, w, h);
		g.text(text, 5, 4, color.get(), true);
	}

	/** Çok satırlı kutu. */
	protected void linesBox(Gfx g, List<String> lines) {
		Fonts font = g.fonts();
		int width = 0;
		for (String l : lines) width = Math.max(width, font.width(l));
		w = width + 10;
		h = lines.size() * 10 + 6;
		if (background.on()) Theme.hudBox(g, 0, 0, w, h);
		for (int i = 0; i < lines.size(); i++) g.text(lines.get(i), 5, 4 + i * 10, color.get(), true);
	}
}
