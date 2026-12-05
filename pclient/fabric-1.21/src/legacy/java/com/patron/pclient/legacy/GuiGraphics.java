package com.patron.pclient.legacy;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayDeque;
import java.util.Deque;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiComponent;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;

/**
 * 1.20 öncesi için GuiGraphics yerine geçen küçük sınıf. 1.20'de gelen çizim nesnesinin PClient'ın kullandığı
 * kısmını PoseStack ve GuiComponent ile yapar; böylece uyarlama kodu her sürümde aynı çağrıları kullanır. Oyunun
 * eski çizimi çoğunlukla anında yapılır; flush() yalnızca toplu çizimleri gönderir. Kırpma alanları 1.20'deki gibi iç içe kesişir.
 */
public final class GuiGraphics {
	private static GuiGraphics last;

	private final PoseStack pose;
	private final Deque<int[]> scissors = new ArrayDeque<>();

	private GuiGraphics(PoseStack pose) { this.pose = pose; }

	/** Aynı PoseStack için aynı nesne (her karede yeni nesne üretilmez). Yalnızca ana iş parçacığında. */
	public static GuiGraphics of(PoseStack pose) {
		GuiGraphics cached = last;
		if (cached != null && cached.pose == pose) return cached;
		return last = new GuiGraphics(pose);
	}

	public PoseStack pose() { return pose; }

	public int guiWidth() { return Minecraft.getInstance().getWindow().getGuiScaledWidth(); }

	public int guiHeight() { return Minecraft.getInstance().getWindow().getGuiScaledHeight(); }

	public net.minecraft.client.renderer.MultiBufferSource.BufferSource bufferSource() { return Minecraft.getInstance().renderBuffers().bufferSource(); }

	/** Toplu çizimleri (ör. oyuncu modeli) gönderir; diğer çizimler zaten anında yapılır. */
	public void flush() {
		RenderSystem.disableDepthTest();
		bufferSource().endBatch();
		RenderSystem.enableDepthTest();
	}

	public void fill(int x1, int y1, int x2, int y2, int argb) { GuiComponent.fill(pose, x1, y1, x2, y2, argb); }

	public void fillGradient(int x1, int y1, int x2, int y2, int top, int bottom) { Access.gradient(pose, x1, y1, x2, y2, top, bottom); }

	public void renderOutline(int x, int y, int w, int h, int argb) {
		fill(x, y, x + w, y + 1, argb);
		fill(x, y + h - 1, x + w, y + h, argb);
		fill(x, y + 1, x + 1, y + h - 1, argb);
		fill(x + w - 1, y + 1, x + w, y + h - 1, argb);
	}

	public int drawString(Font font, String text, int x, int y, int argb, boolean shadow) {
		return shadow ? font.drawShadow(pose, text, x, y, argb) : font.draw(pose, text, x, y, argb);
	}

	public int drawString(Font font, FormattedCharSequence text, int x, int y, int argb, boolean shadow) {
		return shadow ? font.drawShadow(pose, text, x, y, argb) : font.draw(pose, text, x, y, argb);
	}

	public int drawString(Font font, Component text, int x, int y, int argb, boolean shadow) {
		return drawString(font, text.getVisualOrderText(), x, y, argb, shadow);
	}

	/** Dokudan bir bölge: (x, y) konumunda w×h, kaynakta (u, v)'den regionW×regionH, doku texW×texH. */
	public void blit(ResourceLocation id, int x, int y, int w, int h, float u, float v, int regionW, int regionH, int texW, int texH) {
		RenderSystem.setShaderTexture(0, id);
		RenderSystem.enableBlend();
		RenderSystem.defaultBlendFunc();
		GuiComponent.blit(pose, x, y, w, h, u, v, regionW, regionH, texW, texH);
		RenderSystem.disableBlend();
	}

	/** Atlas parçası (ör. etki simgesi). */
	public void blit(int x, int y, int z, int w, int h, TextureAtlasSprite sprite) {
		RenderSystem.setShaderTexture(0, sprite.atlasLocation());
		RenderSystem.enableBlend();
		RenderSystem.defaultBlendFunc();
		GuiComponent.blit(pose, x, y, z, w, h, sprite);
		RenderSystem.disableBlend();
	}

	public void renderFakeItem(ItemStack stack, int x, int y) {
		Minecraft.getInstance().getItemRenderer().renderAndDecorateFakeItem(pose, stack, x, y);
	}

	/** Kırpma (arayüz koordinatı); açık bir alan varsa kesişimi kullanılır. */
	public void enableScissor(int x1, int y1, int x2, int y2) {
		int[] r = { x1, y1, x2, y2 };
		int[] top = scissors.peek();
		if (top != null) r = new int[] { Math.max(x1, top[0]), Math.max(y1, top[1]), Math.min(x2, top[2]), Math.min(y2, top[3]) };
		if (r[2] < r[0]) r[2] = r[0];
		if (r[3] < r[1]) r[3] = r[1];
		scissors.push(r);
		GuiComponent.enableScissor(r[0], r[1], r[2], r[3]);
	}

	public void disableScissor() {
		scissors.poll();
		int[] top = scissors.peek();
		if (top != null) GuiComponent.enableScissor(top[0], top[1], top[2], top[3]);
		else GuiComponent.disableScissor();
	}

	/** GuiComponent'in korumalı çizimlerine erişim. */
	private static final class Access extends GuiComponent {
		static void gradient(PoseStack pose, int x1, int y1, int x2, int y2, int top, int bottom) { fillGradient(pose, x1, y1, x2, y2, top, bottom); }
	}
}
