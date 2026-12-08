package com.patron.pclient.fabric;

import net.minecraft.client.gui.GuiGraphics;

/**
 * Arayüz çizim dönüşümleri. 1.21.6'dan beri GuiGraphics.pose() 2B bir matris yığını (Matrix3x2fStack); öncesinde 3B
 * PoseStack'tir. Bütün çağrılar buradan geçer ki sürüm farkı tek yerde kalsın.
 */
public final class Pose2D {
	private Pose2D() {}

	public static void push(GuiGraphics g) {
		//#if MC >= 1.21.6
		g.pose().pushMatrix();
		//#else
		//$ g.pose().pushPose();
		//#endif
	}

	public static void pop(GuiGraphics g) {
		//#if MC >= 1.21.6
		g.pose().popMatrix();
		//#else
		//$ g.pose().popPose();
		//#endif
	}

	public static void translate(GuiGraphics g, float x, float y) {
		//#if MC >= 1.21.6
		g.pose().translate(x, y);
		//#else
		//$ g.pose().translate(x, y, 0f);
		//#endif
	}

	public static void scale(GuiGraphics g, float x, float y) {
		//#if MC >= 1.21.6
		g.pose().scale(x, y);
		//#else
		//$ g.pose().scale(x, y, 1f);
		//#endif
	}

	/** Ekran düzleminde döndürme (radyan, saat yönü ekranın y ekseni aşağı olduğu için). */
	public static void rotate(GuiGraphics g, float radians) {
		//#if MC >= 1.21.6
		g.pose().rotate(radians);
		//#elif MC >= 1.15
		//$ g.pose().mulPose(com.mojang.math.Axis.ZP.rotation(radians));
		//#else
		//$ g.pose().rotateZ(radians);
		//#endif
	}
}
