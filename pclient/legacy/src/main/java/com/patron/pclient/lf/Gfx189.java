package com.patron.pclient.lf;

import com.mojang.blaze3d.platform.GlStateManager;
import com.patron.pclient.platform.Fonts;
import com.patron.pclient.platform.Gfx;
import com.patron.pclient.platform.Texture;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawableHelper;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.DiffuseLighting;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.Window;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

import java.nio.FloatBuffer;
import java.util.ArrayDeque;
import java.util.Deque;

/** Minecraft 1.8.9 çizim yüzeyi: sabit işlevli GL (GlStateManager, Tessellator) ve DrawableHelper. */
public final class Gfx189 implements Gfx {
	public static final Gfx189 INSTANCE = new Gfx189();
	private static final Identifier INVENTORY = new Identifier("textures/gui/container/inventory.png");

	/** PClient ekranının sabit ölçeği: çekirdek koordinatı × uiScale = oyunun arayüz koordinatı (1: ölçeksiz). */
	private float uiScale = 1f;
	private final Deque<int[]> scissors = new ArrayDeque<>();
	private final FloatBuffer matrix = BufferUtils.createFloatBuffer(16);

	private Gfx189() {}

	private static MinecraftClient mc() { return MinecraftClient.getInstance(); }

	public void uiScale(float k) { uiScale = k; }

	/** Arayüz ölçeği 2'deki görünüm için çarpan (pencere küçükse sığan en büyük ölçek, vanilla kuralıyla). */
	public static float fixedScale() {
		MinecraftClient mc = mc();
		int scale = 1;
		while (scale < 2 && mc.width / (scale + 1) >= 320 && mc.height / (scale + 1) >= 240) scale++;
		return (float) scale / new Window(mc).getScaleFactor();
	}

	/** Çizimi sabit ölçekte yapar (HUD). */
	public void drawFixed(Runnable draw) {
		float k = fixedScale();
		GlStateManager.pushMatrix();
		GlStateManager.scale(k, k, 1f);
		uiScale = k;
		try {
			draw.run();
		} finally {
			uiScale = 1f;
			GlStateManager.popMatrix();
		}
	}

	private static Window window() { return new Window(mc()); }

	@Override public int width() { return (int) Math.ceil(window().getScaledWidth() / uiScale); }
	@Override public int height() { return (int) Math.ceil(window().getScaledHeight() / uiScale); }

	@Override public void fill(int x1, int y1, int x2, int y2, int argb) {
		if ((argb >>> 24) == 0) return;
		DrawableHelper.fill(x1, y1, x2, y2, argb);
		GlStateManager.color(1f, 1f, 1f, 1f);
	}

	@Override public void gradient(int x1, int y1, int x2, int y2, int top, int bottom) {
		GlStateManager.disableTexture();
		GlStateManager.enableBlend();
		GlStateManager.disableAlphaTest();
		GlStateManager.blendFuncSeparate(770, 771, 1, 0);
		GlStateManager.shadeModel(GL11.GL_SMOOTH);
		Tessellator t = Tessellator.getInstance();
		BufferBuilder b = t.getBuffer();
		b.begin(GL11.GL_QUADS, VertexFormats.POSITION_COLOR);
		vertex(b, x2, y1, top);
		vertex(b, x1, y1, top);
		vertex(b, x1, y2, bottom);
		vertex(b, x2, y2, bottom);
		t.draw();
		GlStateManager.shadeModel(GL11.GL_FLAT);
		GlStateManager.enableAlphaTest();
		GlStateManager.enableTexture();
		GlStateManager.color(1f, 1f, 1f, 1f);
	}

	private static void vertex(BufferBuilder b, int x, int y, int argb) {
		b.vertex(x, y, 0).color(argb >> 16 & 255, argb >> 8 & 255, argb & 255, argb >>> 24).next();
	}

	@Override public void outline(int x, int y, int w, int h, int argb) {
		fill(x, y, x + w, y + 1, argb);
		fill(x, y + h - 1, x + w, y + h, argb);
		fill(x, y + 1, x + 1, y + h - 1, argb);
		fill(x + w - 1, y + 1, x + w, y + h - 1, argb);
	}

	@Override public void text(String s, int x, int y, int argb, boolean shadow) {
		if ((argb >>> 24) < 4) return; // 1.8.9 neredeyse saydam rengi opak çizer.
		GlStateManager.enableBlend();
		mc().textRenderer.draw(s, (float) x, (float) y, argb, shadow);
		GlStateManager.color(1f, 1f, 1f, 1f);
	}

	@Override public void push() { GlStateManager.pushMatrix(); }
	@Override public void pop() { GlStateManager.popMatrix(); }
	@Override public void translate(float x, float y) { GlStateManager.translate(x, y, 0f); }
	@Override public void scale(float x, float y) { GlStateManager.scale(x, y, 1f); }
	@Override public void rotate(float radians) { GlStateManager.rotate((float) Math.toDegrees(radians), 0f, 0f, 1f); }

	/** Arayüz noktasını o anki GL dönüşümüyle (model görünüm matrisi) arayüz uzayına taşır. */
	private float[] apply(float x, float y) {
		matrix.clear();
		GL11.glGetFloat(GL11.GL_MODELVIEW_MATRIX, matrix);
		// Arayüz kamerası z = -2000'de; yalnızca x/y ölçek ve öteleme gerekir.
		float ax = matrix.get(0) * x + matrix.get(4) * y + matrix.get(12);
		float ay = matrix.get(1) * x + matrix.get(5) * y + matrix.get(13);
		return new float[] { ax, ay };
	}

	@Override public void scissor(int x1, int y1, int x2, int y2) {
		float[] a = apply(x1, y1), b = apply(x2, y2);
		int[] box = { (int) Math.floor(Math.min(a[0], b[0])), (int) Math.floor(Math.min(a[1], b[1])),
			(int) Math.ceil(Math.max(a[0], b[0])), (int) Math.ceil(Math.max(a[1], b[1])) };
		int[] outer = scissors.peek();
		if (outer != null) {
			box[0] = Math.max(box[0], outer[0]);
			box[1] = Math.max(box[1], outer[1]);
			box[2] = Math.max(box[0], Math.min(box[2], outer[2]));
			box[3] = Math.max(box[1], Math.min(box[3], outer[3]));
		}
		scissors.push(box);
		applyScissor(box);
	}

	/** Model görünüm matrisi arayüz kamerasının ötelemesini (z) de içerir; ekran pikseline yalnızca ölçek çarpanı kalır. */
	private void applyScissor(int[] box) {
		int k = window().getScaleFactor();
		GL11.glEnable(GL11.GL_SCISSOR_TEST);
		GL11.glScissor(box[0] * k, mc().height - box[3] * k, Math.max(0, (box[2] - box[0]) * k), Math.max(0, (box[3] - box[1]) * k));
	}

	@Override public void endScissor() {
		scissors.poll();
		int[] outer = scissors.peek();
		if (outer != null) applyScissor(outer);
		else GL11.glDisable(GL11.GL_SCISSOR_TEST);
	}

	@Override public void blit(Texture t, int x, int y, float u, float v, int w, int h, int regionW, int regionH, int texW, int texH) {
		blit(((Textures189.Tex) t).id, x, y, u, v, w, h, regionW, regionH, texW, texH);
	}

	/** Dokudan bir bölgeyi w×h boyutunda çizer. */
	public static void blit(Identifier id, int x, int y, float u, float v, int w, int h, int regionW, int regionH, int texW, int texH) {
		mc().getTextureManager().bindTexture(id);
		GlStateManager.enableBlend();
		GlStateManager.blendFuncSeparate(770, 771, 1, 0);
		GlStateManager.color(1f, 1f, 1f, 1f);
		// Alfa eşiği çok saydam pikselleri atar: ışıkların kenarı kesik görünürdü.
		GlStateManager.disableAlphaTest();
		DrawableHelper.drawTexture(x, y, u, v, regionW, regionH, w, h, (float) texW, (float) texH);
		GlStateManager.enableAlphaTest();
	}

	@Override public void item(Object stack, int x, int y) {
		if (!(stack instanceof ItemStack)) return;
		GlStateManager.pushMatrix();
		GlStateManager.enableRescaleNormal();
		DiffuseLighting.enable();
		//#if MC >= 1.12
		//$ mc().getItemRenderer().method_12461((ItemStack) stack, x, y);
		//#else
		mc().getItemRenderer().renderInGuiWithOverrides((ItemStack) stack, x, y);
		//#endif
		DiffuseLighting.disable();
		GlStateManager.disableRescaleNormal();
		GlStateManager.disableDepthTest();
		GlStateManager.enableBlend();
		GlStateManager.popMatrix();
		GlStateManager.color(1f, 1f, 1f, 1f);
	}

	@Override public void nextLayer() {}

	@Override public Fonts fonts() { return Fonts189.INSTANCE; }

	@Override public void styledText(Object line, int x, int y, int argb, boolean shadow) { text(String.valueOf(line), x, y, argb, shadow); }

	/** 1.8.9 etki simgeleri envanter dokusunda 18×18 karelerdir. */
	@Override public void effectIcon(String effectId, int x, int y, int size) {
		StatusEffect effect = Effects189.byId(effectId);
		if (effect == null || !effect.hasIcon()) return;
		int index = effect.getIconLevel();
		blit(INVENTORY, x, y, index % 8 * 18, 198 + index / 8 * 18, size, size, 18, 18, 256, 256);
	}
}
