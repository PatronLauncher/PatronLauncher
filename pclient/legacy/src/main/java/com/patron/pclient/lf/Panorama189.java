package com.patron.pclient.lf;

import com.mojang.blaze3d.platform.GlStateManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.Identifier;
import org.lwjgl.opengl.GL11;
import org.lwjgl.util.glu.Project;

/**
 * "Minecraft" menü teması: oyunun dönen panoraması. 1.8.9/1.12.2'de bu çizim ana menüye özeldir ve bulanıktır;
 * burada sonraki sürümlerdeki gibi net ve aynı hızda döner.
 */
final class Panorama189 {
	private static final Identifier[] FACES = new Identifier[6];
	/** Her yüzün köşeleri; doku köşeleri sırayla (0,0) (0,1) (1,1) (1,0). */
	private static final int[][] CORNERS = {
		{-1, -1, 1, -1, 1, 1, 1, 1, 1, 1, -1, 1},
		{1, -1, 1, 1, 1, 1, 1, 1, -1, 1, -1, -1},
		{1, -1, -1, 1, 1, -1, -1, 1, -1, -1, -1, -1},
		{-1, -1, -1, -1, 1, -1, -1, 1, 1, -1, -1, 1},
		{-1, -1, -1, -1, -1, 1, 1, -1, 1, 1, -1, -1},
		{-1, 1, 1, -1, 1, -1, 1, 1, -1, 1, 1, 1},
	};

	static {
		for (int i = 0; i < FACES.length; i++) FACES[i] = new Identifier("minecraft", "textures/gui/title/background/panorama_" + i + ".png");
	}

	private Panorama189() {}

	static void draw(int width, int height) {
		float ticks = (float) (System.nanoTime() / 50_000_000.0 % 7200);
		GlStateManager.matrixMode(GL11.GL_PROJECTION);
		GlStateManager.pushMatrix();
		GlStateManager.loadIdentity();
		Project.gluPerspective(85f, (float) width / Math.max(1, height), 0.05f, 10f);
		GlStateManager.matrixMode(GL11.GL_MODELVIEW);
		GlStateManager.pushMatrix();
		GlStateManager.loadIdentity();
		GlStateManager.color(1f, 1f, 1f, 1f);
		GlStateManager.enableTexture();
		GlStateManager.disableCull();
		GlStateManager.disableBlend();
		GlStateManager.depthMask(false);
		GlStateManager.rotate(180f, 1f, 0f, 0f);
		GlStateManager.rotate((float) Math.sin(ticks * Math.PI / 3600) * 5f + 25f, 1f, 0f, 0f);
		GlStateManager.rotate(-ticks * 0.1f, 0f, 1f, 0f);
		Tessellator t = Tessellator.getInstance();
		BufferBuilder b = t.getBuffer();
		for (int face = 0; face < FACES.length; face++) {
			MinecraftClient.getInstance().getTextureManager().bindTexture(FACES[face]);
			int[] c = CORNERS[face];
			b.begin(GL11.GL_QUADS, VertexFormats.POSITION_TEXTURE);
			b.vertex(c[0], c[1], c[2]).texture(0, 0).next();
			b.vertex(c[3], c[4], c[5]).texture(0, 1).next();
			b.vertex(c[6], c[7], c[8]).texture(1, 1).next();
			b.vertex(c[9], c[10], c[11]).texture(1, 0).next();
			t.draw();
		}
		GlStateManager.matrixMode(GL11.GL_PROJECTION);
		GlStateManager.popMatrix();
		GlStateManager.matrixMode(GL11.GL_MODELVIEW);
		GlStateManager.popMatrix();
		GlStateManager.depthMask(true);
		GlStateManager.enableCull();
		GlStateManager.enableBlend();
	}
}
