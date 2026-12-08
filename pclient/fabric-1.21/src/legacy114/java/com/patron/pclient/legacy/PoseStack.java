package com.patron.pclient.legacy;

import com.mojang.blaze3d.platform.GlStateManager;
import java.nio.FloatBuffer;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

/**
 * 1.15 öncesi için PoseStack yerine geçen küçük sınıf. 1.14'te çizim dönüşümü doğrudan OpenGL matris yığınındadır;
 * bu sınıf PClient'ın kullandığı çağrıları o yığına iletir. Böylece uyarlama kodu her sürümde aynı çağrıları kullanır.
 */
public final class PoseStack {
	/** Ekranların ve HUD'un kullandığı tek yığın (GL yığını zaten tektir). */
	public static final PoseStack GL = new PoseStack();
	private static final FloatBuffer MATRIX = BufferUtils.createFloatBuffer(16);

	public void pushPose() { GlStateManager.pushMatrix(); }

	public void popPose() { GlStateManager.popMatrix(); }

	public void translate(double x, double y, double z) { GlStateManager.translated(x, y, z); }

	public void scale(float x, float y, float z) { GlStateManager.scalef(x, y, z); }

	/** Ekran düzleminde (z ekseni) döndürme, radyan. */
	public void rotateZ(float radians) { GlStateManager.rotatef((float) Math.toDegrees(radians), 0f, 0f, 1f); }

	/** Noktayı geçerli model-görünüm matrisiyle arayüz koordinatına çevirir (kırpma alanı için). */
	public static float[] apply(float x, float y) {
		MATRIX.clear();
		GL11.glGetFloatv(GL11.GL_MODELVIEW_MATRIX, MATRIX);
		return new float[] { MATRIX.get(0) * x + MATRIX.get(4) * y + MATRIX.get(12), MATRIX.get(1) * x + MATRIX.get(5) * y + MATRIX.get(13) };
	}
}
