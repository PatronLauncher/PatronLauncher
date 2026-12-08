package com.patron.pclient.legacy;

import com.mojang.blaze3d.platform.GlStateManager;
import org.lwjgl.opengl.GL11;

/**
 * 1.15 öncesi için RenderSystem yerine geçen küçük sınıf: PClient'ın kullandığı durum çağrılarını 1.14'ün
 * GlStateManager'ına iletir (1.15'te bu çağrılar RenderSystem'e taşındı, adları aynı kaldı).
 */
public final class RenderSystem {
	private RenderSystem() {}

	public static void enableBlend() { GlStateManager.enableBlend(); }

	public static void disableBlend() { GlStateManager.disableBlend(); }

	public static void defaultBlendFunc() {
		GlStateManager.blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
	}

	public static void blendFuncSeparate(int srcRgb, int dstRgb, int srcAlpha, int dstAlpha) {
		GlStateManager.blendFuncSeparate(srcRgb, dstRgb, srcAlpha, dstAlpha);
	}

	public static void enableDepthTest() { GlStateManager.enableDepthTest(); }

	public static void disableDepthTest() { GlStateManager.disableDepthTest(); }

	public static void depthMask(boolean on) { GlStateManager.depthMask(on); }

	public static void enableTexture() { GlStateManager.enableTexture(); }

	public static void disableTexture() { GlStateManager.disableTexture(); }

	public static void enableAlphaTest() { GlStateManager.enableAlphaTest(); }

	public static void disableAlphaTest() { GlStateManager.disableAlphaTest(); }

	public static void enableCull() { GlStateManager.enableCull(); }

	public static void disableCull() { GlStateManager.disableCull(); }

	public static void color4f(float r, float g, float b, float a) { GlStateManager.color4f(r, g, b, a); }

	public static void pushMatrix() { GlStateManager.pushMatrix(); }

	public static void popMatrix() { GlStateManager.popMatrix(); }

	public static void translatef(float x, float y, float z) { GlStateManager.translatef(x, y, z); }

	public static void scalef(float x, float y, float z) { GlStateManager.scalef(x, y, z); }

	public static void clear(int mask, boolean checkError) { GlStateManager.clear(mask, checkError); }

	/** Pencere pikseliyle kırpma (sol alt köşe başlangıçlı). */
	public static void enableScissor(int x, int y, int w, int h) {
		GL11.glEnable(GL11.GL_SCISSOR_TEST);
		GL11.glScissor(x, y, w, h);
	}

	public static void disableScissor() { GL11.glDisable(GL11.GL_SCISSOR_TEST); }
}
