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
//#if MC >= 1.16
import net.minecraft.util.FormattedCharSequence;
//#endif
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

	//#if MC >= 1.15
	public net.minecraft.client.renderer.MultiBufferSource.BufferSource bufferSource() { return Minecraft.getInstance().renderBuffers().bufferSource(); }

	/** Toplu çizimleri (ör. oyuncu modeli) gönderir; diğer çizimler zaten anında yapılır. */
	public void flush() {
		RenderSystem.disableDepthTest();
		bufferSource().endBatch();
		RenderSystem.enableDepthTest();
	}

	public void fill(int x1, int y1, int x2, int y2, int argb) { GuiComponent.fill(pose, x1, y1, x2, y2, argb); }
	//#else
	//$ /** 1.15 öncesi toplu çizim yok: her şey anında çizilir. */
	//$ public void flush() {}
	//$
	//$ public void fill(int x1, int y1, int x2, int y2, int argb) { GuiComponent.fill(x1, y1, x2, y2, argb); }
	//#endif

	public void fillGradient(int x1, int y1, int x2, int y2, int top, int bottom) { Access.gradient(pose, x1, y1, x2, y2, top, bottom); }

	public void renderOutline(int x, int y, int w, int h, int argb) {
		fill(x, y, x + w, y + 1, argb);
		fill(x, y + h - 1, x + w, y + h, argb);
		fill(x, y + 1, x + 1, y + h - 1, argb);
		fill(x + w - 1, y + 1, x + w, y + h - 1, argb);
	}

	//#if MC >= 1.16
	public int drawString(Font font, String text, int x, int y, int argb, boolean shadow) {
		return shadow ? font.drawShadow(pose, text, x, y, argb) : font.draw(pose, text, x, y, argb);
	}

	public int drawString(Font font, FormattedCharSequence text, int x, int y, int argb, boolean shadow) {
		return shadow ? font.drawShadow(pose, text, x, y, argb) : font.draw(pose, text, x, y, argb);
	}

	public int drawString(Font font, Component text, int x, int y, int argb, boolean shadow) {
		return drawString(font, text.getVisualOrderText(), x, y, argb, shadow);
	}
	//#else
	//$ // 1.16 öncesi: metin GL matris yığınına göre çizilir; biçim § kodlarıyla taşınır.
	//$ public int drawString(Font font, String text, int x, int y, int argb, boolean shadow) {
	//$ 	return shadow ? font.drawShadow(text, x, y, argb) : font.draw(text, x, y, argb);
	//$ }
	//$
	//$ public int drawString(Font font, Component text, int x, int y, int argb, boolean shadow) {
	//$ 	return drawString(font, text.getColoredString(), x, y, argb, shadow);
	//$ }
	//#endif

	/** Dokudan bir bölge: (x, y) konumunda w×h, kaynakta (u, v)'den regionW×regionH, doku texW×texH. */
	public void blit(ResourceLocation id, int x, int y, int w, int h, float u, float v, int regionW, int regionH, int texW, int texH) {
		bind(id);
		RenderSystem.enableBlend();
		RenderSystem.defaultBlendFunc();
		// 1.17 öncesi: alfa eşiği çok saydam pikselleri atar, ışıkların kenarı kesik görünürdü (1.16'da blit eşiği kendi açar).
		//#if MC < 1.15
		//$ RenderSystem.disableAlphaTest();
		//#elif MC < 1.17
		//$ RenderSystem.alphaFunc(516, 0f);
		//#endif
		//#if MC >= 1.16
		GuiComponent.blit(pose, x, y, w, h, u, v, regionW, regionH, texW, texH);
		//#else
		//$ GuiComponent.blit(x, y, w, h, u, v, regionW, regionH, texW, texH);
		//#endif
		//#if MC < 1.15
		//$ RenderSystem.enableAlphaTest();
		//#elif MC < 1.17
		//$ RenderSystem.defaultAlphaFunc();
		//#endif
		RenderSystem.disableBlend();
	}

	/** Atlas parçası (ör. etki simgesi). */
	public void blit(int x, int y, int z, int w, int h, TextureAtlasSprite sprite) {
		//#if MC >= 1.19.4
		bind(sprite.atlasLocation());
		//#elif MC >= 1.15
		//$ bind(sprite.atlas().location());
		//#else
		//$ // 1.14: parça atlasını bilmez; PClient bunu yalnızca etki simgeleri için kullanır.
		//$ bind(net.minecraft.client.renderer.texture.TextureAtlas.LOCATION_MOB_EFFECTS);
		//#endif
		RenderSystem.enableBlend();
		RenderSystem.defaultBlendFunc();
		//#if MC >= 1.16
		GuiComponent.blit(pose, x, y, z, w, h, sprite);
		//#else
		//$ GuiComponent.blit(x, y, z, w, h, sprite);
		//#endif
		RenderSystem.disableBlend();
	}

	/** Çizilecek dokuyu seçer (1.17'den beri gölgelendiriciye verilir, öncesinde doğrudan bağlanır). */
	private static void bind(ResourceLocation id) {
		//#if MC >= 1.17
		RenderSystem.setShaderTexture(0, id);
		//#else
		//$ Minecraft.getInstance().getTextureManager().bind(id);
		//$ RenderSystem.color4f(1f, 1f, 1f, 1f);
		//#endif
	}

	public void renderFakeItem(ItemStack stack, int x, int y) {
		//#if MC >= 1.19.4
		Minecraft.getInstance().getItemRenderer().renderAndDecorateFakeItem(pose, stack, x, y);
		//#elif MC >= 1.17
		//$ // 1.19.4 öncesi eşya çizimi dönüşümü model-görünüm yığınından alır.
		//$ var view = RenderSystem.getModelViewStack();
		//$ view.pushPose();
		//$ view.mulPoseMatrix(pose.last().pose());
		//$ RenderSystem.applyModelViewMatrix();
		//$ Minecraft.getInstance().getItemRenderer().renderAndDecorateFakeItem(stack, x, y);
		//$ view.popPose();
		//$ RenderSystem.applyModelViewMatrix();
		//#elif MC >= 1.15
		//$ // 1.16: sabit işlevli matris yığını.
		//$ RenderSystem.pushMatrix();
		//$ RenderSystem.multMatrix(pose.last().pose());
		//$ Minecraft.getInstance().getItemRenderer().renderAndDecorateFakeItem(stack, x, y);
		//$ RenderSystem.popMatrix();
		//#else
		//$ // 1.14: dönüşüm zaten GL matris yığınında; eşya ışığı arayüz için açılıp kapatılır.
		//$ com.mojang.blaze3d.platform.Lighting.turnOnGui();
		//$ Minecraft.getInstance().getItemRenderer().renderAndDecorateItem(stack, x, y);
		//$ com.mojang.blaze3d.platform.Lighting.turnOff();
		//#endif
	}

	/** Kırpma (arayüz koordinatı); açık bir alan varsa kesişimi kullanılır. */
	public void enableScissor(int x1, int y1, int x2, int y2) {
		int[] r = { x1, y1, x2, y2 };
		int[] top = scissors.peek();
		if (top != null) r = new int[] { Math.max(x1, top[0]), Math.max(y1, top[1]), Math.min(x2, top[2]), Math.min(y2, top[3]) };
		if (r[2] < r[0]) r[2] = r[0];
		if (r[3] < r[1]) r[3] = r[1];
		scissors.push(r);
		scissor(r);
	}

	/** Arayüz koordinatında kırpma (1.19.4 öncesinde GuiComponent'te yoktu: pencere pikseline çevrilir). */
	private static void scissor(int[] r) {
		//#if MC >= 1.19.4
		GuiComponent.enableScissor(r[0], r[1], r[2], r[3]);
		//#else
		//$ var window = Minecraft.getInstance().getWindow();
		//$ double s = window.getGuiScale();
		//$ RenderSystem.enableScissor((int) (r[0] * s), (int) (window.getHeight() - r[3] * s),
		//$ 	Math.max(0, (int) ((r[2] - r[0]) * s)), Math.max(0, (int) ((r[3] - r[1]) * s)));
		//#endif
	}

	public void disableScissor() {
		scissors.poll();
		int[] top = scissors.peek();
		if (top != null) scissor(top);
		//#if MC >= 1.19.4
		else GuiComponent.disableScissor();
		//#else
		//$ else RenderSystem.disableScissor();
		//#endif
	}

	/** GuiComponent'in korumalı çizimlerine erişim. */
	private static final class Access extends GuiComponent {
		//#if MC >= 1.19.4
		static void gradient(PoseStack pose, int x1, int y1, int x2, int y2, int top, int bottom) { fillGradient(pose, x1, y1, x2, y2, top, bottom); }
		//#elif MC >= 1.17
		//$ static void gradient(PoseStack pose, int x1, int y1, int x2, int y2, int top, int bottom) { fillGradient(pose, x1, y1, x2, y2, top, bottom, 0); }
		//#elif MC >= 1.16
		//$ // 1.16: korumalı örnek yöntemi.
		//$ private static final Access INSTANCE = new Access();
		//$ static void gradient(PoseStack pose, int x1, int y1, int x2, int y2, int top, int bottom) { INSTANCE.fillGradient(pose, x1, y1, x2, y2, top, bottom); }
		//#else
		//$ // 1.16 öncesi: dönüşüm GL matris yığınında, yöntem dönüşüm almaz.
		//$ private static final Access INSTANCE = new Access();
		//$ static void gradient(PoseStack pose, int x1, int y1, int x2, int y2, int top, int bottom) { INSTANCE.fillGradient(x1, y1, x2, y2, top, bottom); }
		//#endif
	}
}
