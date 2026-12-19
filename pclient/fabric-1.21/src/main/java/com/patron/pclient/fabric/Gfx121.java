package com.patron.pclient.fabric;

import com.patron.pclient.platform.Fonts;
import com.patron.pclient.platform.Gfx;
import com.patron.pclient.platform.Texture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
//#if MC >= 1.21.6
import net.minecraft.client.renderer.RenderPipelines;
//#endif
import net.minecraft.world.item.ItemStack;

/** Minecraft 1.21.11 çizim yüzeyi (GuiGraphics). */
public final class Gfx121 implements Gfx {
	private final GuiGraphics g;

	private Gfx121(GuiGraphics g) { this.g = g; }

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
		return (float) (window.calculateScale(2, false) / window.getGuiScale());
	}

	/** Çizimi sabit ölçekte yapar (HUD): oyunun arayüz ölçeği ne olursa olsun ölçek 2'deki gibi görünür. */
	public void drawFixed(Runnable draw) {
		float k = fixedScale();
		Pose2D.push(g);
		Pose2D.scale(g, k, k);
		uiScale(k);
		try {
			draw.run();
		} finally {
			uiScale(1f);
			Pose2D.pop(g);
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
			nextStratum();
		}
	}

	/** 1.21.6+: yeni çizim katmanı. Öncesinde çizim anında yapılır; biriken parçaları göndermek yeterlidir. */
	private void nextStratum() {
		//#if MC >= 1.21.6
		g.nextStratum();
		//#else
		//$ g.flush();
		//#endif
	}

	private static Gfx121 last;

	/** Aynı kare için aynı sarmalayıcı döner (her çağrıda yeni nesne üretilmez). Yalnızca ana iş parçacığında. */
	public static Gfx121 of(GuiGraphics g) {
		Gfx121 cached = last;
		if (cached != null && cached.g == g) return cached;
		return last = new Gfx121(g);
	}

	public GuiGraphics raw() { return g; }

	/** Henüz çekirdeğe taşınmamış sürüme özgü kodun çizim nesnesine geri dönmesi için. */
	public static GuiGraphics raw(Gfx gfx) { return ((Gfx121) gfx).g; }

	@Override public int width() { return uiScale == 1f ? g.guiWidth() : (int) Math.ceil(g.guiWidth() / uiScale); }
	@Override public int height() { return uiScale == 1f ? g.guiHeight() : (int) Math.ceil(g.guiHeight() / uiScale); }
	@Override public void fill(int x1, int y1, int x2, int y2, int argb) { g.fill(x1, y1, x2, y2, argb); submitted(); }
	@Override public void gradient(int x1, int y1, int x2, int y2, int top, int bottom) { g.fillGradient(x1, y1, x2, y2, top, bottom); submitted(); }
	@Override public void outline(int x, int y, int w, int h, int argb) { g.renderOutline(x, y, w, h, argb); submitted(); }
	@Override public void text(String s, int x, int y, int argb, boolean shadow) { g.drawString(Minecraft.getInstance().font, s, x, y, argb, shadow); submitted(); }
	@Override public void push() { Pose2D.push(g); }
	@Override public void pop() { Pose2D.pop(g); }
	@Override public void translate(float x, float y) { Pose2D.translate(g, x, y); }
	@Override public void scale(float x, float y) { Pose2D.scale(g, x, y); }
	@Override public void rotate(float radians) { Pose2D.rotate(g, radians); }
	@Override public void scissor(int x1, int y1, int x2, int y2) { scissor(g, x1, y1, x2, y2); }

	/** Kırpma alanı çizim dönüşümüyle birlikte (1.21.2 öncesi oyun dönüşümü kendisi uygulamaz). */
	public static void scissor(GuiGraphics g, int x1, int y1, int x2, int y2) {
		//#if MC >= 1.21.2
		g.enableScissor(x1, y1, x2, y2);
		//#elif MC >= 1.19.3
		//$ var m = g.pose().last().pose();
		//$ var a = m.transformPosition(new org.joml.Vector3f(x1, y1, 0f));
		//$ var b = m.transformPosition(new org.joml.Vector3f(x2, y2, 0f));
		//$ g.enableScissor((int) Math.floor(Math.min(a.x, b.x)), (int) Math.floor(Math.min(a.y, b.y)),
		//$ 	(int) Math.ceil(Math.max(a.x, b.x)), (int) Math.ceil(Math.max(a.y, b.y)));
		//#elif MC < 1.15
		//$ // 1.15 öncesi dönüşüm GL matris yığınında.
		//$ float[] a = com.patron.pclient.legacy.PoseStack.apply(x1, y1), b = com.patron.pclient.legacy.PoseStack.apply(x2, y2);
		//$ g.enableScissor((int) Math.floor(Math.min(a[0], b[0])), (int) Math.floor(Math.min(a[1], b[1])),
		//$ 	(int) Math.ceil(Math.max(a[0], b[0])), (int) Math.ceil(Math.max(a[1], b[1])));
		//#else
		//$ var m = g.pose().last().pose();
		//$ var a = new com.mojang.math.Vector4f(x1, y1, 0f, 1f);
		//$ var b = new com.mojang.math.Vector4f(x2, y2, 0f, 1f);
		//$ a.transform(m);
		//$ b.transform(m);
		//$ g.enableScissor((int) Math.floor(Math.min(a.x(), b.x())), (int) Math.floor(Math.min(a.y(), b.y())),
		//$ 	(int) Math.ceil(Math.max(a.x(), b.x())), (int) Math.ceil(Math.max(a.y(), b.y())));
		//#endif
	}
	@Override public void endScissor() { g.disableScissor(); }

	@Override public void blit(Texture t, int x, int y, float u, float v, int w, int h, int regionW, int regionH, int texW, int texH) {
		blit(g, ((Textures121.Tex) t).id(), x, y, u, v, w, h, regionW, regionH, texW, texH);
		submitted();
	}

	/** Dokudan bir bölgeyi çizer; çizim API'si sürümle değiştiği için tek yerde. */
	public static void blit(GuiGraphics g, net.minecraft.resources.Identifier id, int x, int y, float u, float v, int w, int h, int regionW, int regionH, int texW, int texH) {
		//#if MC >= 1.21.6
		g.blit(RenderPipelines.GUI_TEXTURED, id, x, y, u, v, w, h, regionW, regionH, texW, texH);
		//#elif MC >= 1.21.2
		//$ g.blit(net.minecraft.client.renderer.RenderType::guiTextured, id, x, y, u, v, w, h, regionW, regionH, texW, texH);
		//#else
		//$ // 1.21.2 öncesi doku hemen çizilir, dolgular toplu: sıra bozulmasın diye bekleyenler önce gönderilir.
		//$ g.flush();
		//$ // 1.20'de blit karıştırmayı açmaz: yarı saydam dokular (ışıklar) düz renk çıkardı.
		//$ com.mojang.blaze3d.systems.RenderSystem.enableBlend();
		//$ com.mojang.blaze3d.systems.RenderSystem.defaultBlendFunc();
		//$ g.blit(id, x, y, w, h, u, v, regionW, regionH, texW, texH);
		//$ com.mojang.blaze3d.systems.RenderSystem.disableBlend();
		//#endif
	}

	@Override public void item(Object stack, int x, int y) { g.renderFakeItem((ItemStack) stack, x, y); submitted(); }
	@Override public void nextLayer() {
		sinceStratum = 0;
		nextStratum();
	}

	@Override public void effectIcon(String effectId, int x, int y, int size) {
		var holder = Mc.effect(Mc.id(effectId));
		//#if MC >= 1.21.6
		if (holder.isPresent()) g.blitSprite(RenderPipelines.GUI_TEXTURED, net.minecraft.client.gui.Gui.getMobEffectSprite(holder.get()), x, y, size, size);
		//#elif MC >= 1.21.2
		//$ if (holder.isPresent()) g.blitSprite(net.minecraft.client.renderer.RenderType::guiTextured, Minecraft.getInstance().getMobEffectTextures().get(holder.get()), x, y, size, size);
		//#else
		//$ g.flush();
		//$ if (holder.isPresent()) g.blit(x, y, 0, size, size, Minecraft.getInstance().getMobEffectTextures().get(holder.get()));
		//#endif
		submitted();
	}

	@Override public void styledText(Object line, int x, int y, int argb, boolean shadow) {
		//#if MC >= 1.16
		if (line instanceof String text) g.drawString(Minecraft.getInstance().font, text, x, y, argb, shadow);
		else g.drawString(Minecraft.getInstance().font, (net.minecraft.util.FormattedCharSequence) line, x, y, argb, shadow);
		//#else
		//$ g.drawString(Minecraft.getInstance().font, String.valueOf(line), x, y, argb, shadow);
		//#endif
		submitted();
	}
	@Override public Fonts fonts() { return Fonts121.INSTANCE; }
}
