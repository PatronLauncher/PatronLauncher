package com.patron.pclient.fabric;

import com.patron.pclient.platform.Fonts;
import com.patron.pclient.platform.Gfx;
import com.patron.pclient.platform.Texture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.world.item.ItemStack;

/** Minecraft 26.3 çizim yüzeyi (GuiGraphicsExtractor). */
public final class Gfx26 implements Gfx {
	private final GuiGraphicsExtractor g;

	private Gfx26(GuiGraphicsExtractor g) { this.g = g; }

	/**
	 * Minecraft her yeni çizim parçasını aynı katmandaki önceki parçaların hepsiyle çakışma için karşılaştırır
	 * (GuiRenderState.hasIntersection). PClient ekranları kare başına binlerce küçük parça çizdiği için bu karesel
	 * büyür ve FPS'i düşürür. Belirli sayıda parçadan sonra yeni katman açmak taramayı kısa tutar; arayüz zaten
	 * çizim sırasıyla üst üste konduğu için görünüm değişmez. Yalnızca ekran içeriği çizilirken açıktır: arka plan
	 * bulanıklığı "bu katmandan öncekiler" diye işaretlendiği için arka plan çiziminde katman açılmamalı.
	 */
	static final int ELEMENTS_PER_STRATUM = 128;
	private int sinceStratum;
	private boolean split;
	/** PClient ekranının sabit ölçeği: çekirdek koordinatı × uiScale = oyunun arayüz koordinatı (1: ölçeksiz). */
	private float uiScale = 1f;

	public void uiScale(float k) { uiScale = k; }

	public float uiScale() { return uiScale; }

	/** Sabit ölçek 2 (pencere küçükse sığan en büyük ölçek) için çarpan: çekirdek koordinatı × k = arayüz koordinatı. */
	public static float fixedScale() {
		var window = Minecraft.getInstance().getWindow();
		return (float) window.calculateScale(2, false) / window.getGuiScale();
	}

	/** Çizimi sabit ölçekte yapar (HUD): oyunun arayüz ölçeği ne olursa olsun ölçek 2'deki gibi görünür. */
	public void drawFixed(Runnable draw) {
		float k = fixedScale();
		g.pose().pushMatrix();
		g.pose().scale(k, k);
		uiScale(k);
		try {
			draw.run();
		} finally {
			uiScale(1f);
			g.pose().popMatrix();
		}
	}

	/** Ekran içeriğinin çizimi boyunca katmanlara bölmeyi açar/kapatır. */
	public void splitStrata(boolean on) {
		split = on;
		sinceStratum = 0;
	}

	private void submitted() {
		if (split && ++sinceStratum >= ELEMENTS_PER_STRATUM) {
			sinceStratum = 0;
			g.nextStratum();
		}
	}

	private static Gfx26 last;

	/** Aynı kare için aynı sarmalayıcı döner (her çağrıda yeni nesne üretilmez). Yalnızca ana iş parçacığında. */
	public static Gfx26 of(GuiGraphicsExtractor g) {
		Gfx26 cached = last;
		if (cached != null && cached.g == g) return cached;
		return last = new Gfx26(g);
	}

	public GuiGraphicsExtractor raw() { return g; }

	/** Henüz çekirdeğe taşınmamış 26.3 kodunun çizim nesnesine geri dönmesi için. */
	public static GuiGraphicsExtractor raw(Gfx gfx) { return ((Gfx26) gfx).g; }

	@Override public int width() { return uiScale == 1f ? g.guiWidth() : (int) Math.ceil(g.guiWidth() / uiScale); }
	@Override public int height() { return uiScale == 1f ? g.guiHeight() : (int) Math.ceil(g.guiHeight() / uiScale); }
	@Override public void fill(int x1, int y1, int x2, int y2, int argb) { g.fill(x1, y1, x2, y2, argb); submitted(); }
	@Override public void gradient(int x1, int y1, int x2, int y2, int top, int bottom) { g.fillGradient(x1, y1, x2, y2, top, bottom); submitted(); }
	@Override public void outline(int x, int y, int w, int h, int argb) { g.outline(x, y, w, h, argb); submitted(); }
	@Override public void text(String s, int x, int y, int argb, boolean shadow) { g.text(Minecraft.getInstance().font, s, x, y, argb, shadow); submitted(); }
	@Override public void push() { g.pose().pushMatrix(); }
	@Override public void pop() { g.pose().popMatrix(); }
	@Override public void translate(float x, float y) { g.pose().translate(x, y); }
	@Override public void scale(float x, float y) { g.pose().scale(x, y); }
	@Override public void rotate(float radians) { g.pose().rotate(radians); }
	@Override public void scissor(int x1, int y1, int x2, int y2) { g.enableScissor(x1, y1, x2, y2); }
	@Override public void endScissor() { g.disableScissor(); }

	@Override public void blit(Texture t, int x, int y, float u, float v, int w, int h, int regionW, int regionH, int texW, int texH) {
		g.blit(RenderPipelines.GUI_TEXTURED, ((Textures26.Tex) t).id(), x, y, u, v, w, h, regionW, regionH, texW, texH);
		submitted();
	}

	@Override public void item(Object stack, int x, int y) { g.fakeItem((ItemStack) stack, x, y); submitted(); }
	@Override public void nextLayer() {
		sinceStratum = 0;
		g.nextStratum();
	}

	@Override public void effectIcon(String effectId, int x, int y, int size) {
		var holder = net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.get(net.minecraft.resources.Identifier.parse(effectId));
		if (holder.isPresent()) g.blitSprite(RenderPipelines.GUI_TEXTURED, net.minecraft.client.gui.Hud.getMobEffectSprite(holder.get()), x, y, size, size);
		submitted();
	}

	@Override public void styledText(Object line, int x, int y, int argb, boolean shadow) {
		if (line instanceof String text) g.text(Minecraft.getInstance().font, text, x, y, argb, shadow);
		else g.text(Minecraft.getInstance().font, (net.minecraft.util.FormattedCharSequence) line, x, y, argb, shadow);
		submitted();
	}
	@Override public Fonts fonts() { return Fonts26.INSTANCE; }
}
