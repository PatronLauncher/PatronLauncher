package com.patron.pclient.fabric;

import com.patron.pclient.cosmetics.Cosmetics;
//#if MC >= 1.15
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.texture.OverlayTexture;
//#else
//$ import com.mojang.blaze3d.platform.GLX;
//$ import com.mojang.blaze3d.platform.GlStateManager;
//$ import com.mojang.blaze3d.vertex.BufferBuilder;
//$ import com.mojang.blaze3d.vertex.DefaultVertexFormat;
//$ import com.mojang.blaze3d.vertex.Tesselator;
//$ import net.minecraft.client.Minecraft;
//$ import net.minecraft.resources.Identifier;
//#endif

/** Kozmetiklerin dörtgenleri ({@link Cosmetics} biçiminde), varlık çizimiyle aynı ışık ve gölgeyle. */
public final class Quads121 {
	private Quads121() {}

	//#if MC >= 1.15
	public static void emit(PoseStack.Pose pose, VertexConsumer out, float[] v, int light) {
		for (int i = 0; i < v.length; i += Cosmetics.STRIDE) {
			//#if MC >= 1.21
			out.addVertex(pose, v[i], v[i + 1], v[i + 2]).setColor(255, 255, 255, 255).setUv(v[i + 3], v[i + 4]).setOverlay(OverlayTexture.NO_OVERLAY)
				.setLight(light).setNormal(pose, v[i + 5], v[i + 6], v[i + 7]);
			//#else
			//$ out.vertex(pose.pose(), v[i], v[i + 1], v[i + 2]).color(255, 255, 255, 255).uv(v[i + 3], v[i + 4]).overlayCoords(OverlayTexture.NO_OVERLAY)
			//$ 	.uv2(light).normal(pose.normal(), v[i + 5], v[i + 6], v[i + 7]).endVertex();
			//#endif
		}
	}
	//#else
	//$ public static void light(int light) { GLX.glMultiTexCoord2f(GLX.GL_TEXTURE1, light % 65536, light / 65536); }
	//$
	//$ /** Işık haritası ve gölgelendirme açıkken çağrılır, açık bırakılır. */
	//$ public static void emit(Identifier id, float[] v, int light, boolean glow) {
	//$ 	Minecraft.getInstance().getTextureManager().bind(id);
	//$ 	GlStateManager.color4f(1f, 1f, 1f, 1f);
	//$ 	GlStateManager.enableBlend();
	//$ 	GlStateManager.blendFunc(770, 771);
	//$ 	if (glow) GlStateManager.disableLighting();
	//$ 	light(light);
	//$ 	BufferBuilder out = Tesselator.getInstance().getBuilder();
	//$ 	out.begin(7, DefaultVertexFormat.POSITION_TEX_NORMAL);
	//$ 	for (int i = 0; i < v.length; i += Cosmetics.STRIDE) {
	//$ 		out.vertex(v[i], v[i + 1], v[i + 2]).uv(v[i + 3], v[i + 4]).normal(0f, 0f, 0f).endVertex();
	//$ 		// Bu sürümde normal() değeri önce tam sayıya çevirir: eğik yüzler ışıksız kalır. postNormal doğru çevirir
	//$ 		// ve son dörtgenin dört köşesine birden yazar.
	//$ 		if ((i / Cosmetics.STRIDE & 3) == 3) out.postNormal(v[i + 5], v[i + 6], v[i + 7]);
	//$ 	}
	//$ 	Tesselator.getInstance().end();
	//$ 	if (glow) GlStateManager.enableLighting();
	//$ 	GlStateManager.disableBlend();
	//$ }
	//#endif
}
