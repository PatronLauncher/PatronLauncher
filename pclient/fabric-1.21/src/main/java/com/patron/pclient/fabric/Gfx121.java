package com.patron.pclient.fabric;

import com.patron.pclient.platform.Fonts;
import com.patron.pclient.platform.Gfx;
import com.patron.pclient.platform.Texture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.world.item.ItemStack;

/** Minecraft 1.21.11 çizim yüzeyi (GuiGraphics). */
public final class Gfx121 implements Gfx {
	private final GuiGraphics g;

	private Gfx121(GuiGraphics g) { this.g = g; }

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

	@Override public int width() { return g.guiWidth(); }
	@Override public int height() { return g.guiHeight(); }
	@Override public void fill(int x1, int y1, int x2, int y2, int argb) { g.fill(x1, y1, x2, y2, argb); }
	@Override public void gradient(int x1, int y1, int x2, int y2, int top, int bottom) { g.fillGradient(x1, y1, x2, y2, top, bottom); }
	@Override public void outline(int x, int y, int w, int h, int argb) { g.renderOutline(x, y, w, h, argb); }
	@Override public void text(String s, int x, int y, int argb, boolean shadow) { g.drawString(Minecraft.getInstance().font, s, x, y, argb, shadow); }
	@Override public void push() { g.pose().pushMatrix(); }
	@Override public void pop() { g.pose().popMatrix(); }
	@Override public void translate(float x, float y) { g.pose().translate(x, y); }
	@Override public void scale(float x, float y) { g.pose().scale(x, y); }
	@Override public void rotate(float radians) { g.pose().rotate(radians); }
	@Override public void scissor(int x1, int y1, int x2, int y2) { g.enableScissor(x1, y1, x2, y2); }
	@Override public void endScissor() { g.disableScissor(); }

	@Override public void blit(Texture t, int x, int y, float u, float v, int w, int h, int regionW, int regionH, int texW, int texH) {
		g.blit(RenderPipelines.GUI_TEXTURED, ((Textures121.Tex) t).id(), x, y, u, v, w, h, regionW, regionH, texW, texH);
	}

	@Override public void item(Object stack, int x, int y) { g.renderFakeItem((ItemStack) stack, x, y); }
	@Override public void nextLayer() { g.nextStratum(); }

	@Override public void effectIcon(String effectId, int x, int y, int size) {
		var holder = net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.get(net.minecraft.resources.Identifier.parse(effectId));
		if (holder.isPresent()) g.blitSprite(RenderPipelines.GUI_TEXTURED, net.minecraft.client.gui.Gui.getMobEffectSprite(holder.get()), x, y, size, size);
	}

	@Override public void styledText(Object line, int x, int y, int argb, boolean shadow) {
		if (line instanceof String text) g.drawString(Minecraft.getInstance().font, text, x, y, argb, shadow);
		else g.drawString(Minecraft.getInstance().font, (net.minecraft.util.FormattedCharSequence) line, x, y, argb, shadow);
	}
	@Override public Fonts fonts() { return Fonts121.INSTANCE; }
}
