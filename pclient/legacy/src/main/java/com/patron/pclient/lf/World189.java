package com.patron.pclient.lf;

import com.patron.pclient.lf.mixin.CameraAccessor;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.TntEntity;
import net.minecraft.util.math.Vec3d;

import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.List;

/**
 * Dünyadan ekrana iz düşüm: oyun her karede kameranın matrislerini Camera'da tutar (1.8.9 ActiveRenderInfo).
 * Model görünüm matrisi kamera varlığının ara konumuna göredir.
 */
public final class World189 {
	/** GameRenderer.renderWorld'ün o karedeki ara değeri. */
	public static volatile float tickDelta;
	private static final List<TntEntity> TNT = new ArrayList<>();

	private World189() {}

	private static MinecraftClient mc() { return MinecraftClient.getInstance(); }

	private static double lerp(double a, double b) { return a + (b - a) * tickDelta; }

	/** Kameranın dünyadaki konumu (üçüncü şahıs uzaklığı dahil). */
	static double[] cameraPos() {
		Entity e = mc().getCameraEntity();
		if (e == null) return null;
		//#if MC >= 1.12
		//$ Vec3d off = CameraAccessor.pclient$position();
		//#else
		Vec3d off = net.minecraft.client.render.Camera.getPosition();
		//#endif
		return new double[] { lerp(e.prevTickX, e.x) + off.x, lerp(e.prevTickY, e.y) + e.getEyeHeight() + off.y, lerp(e.prevTickZ, e.z) + off.z };
	}

	static int[] project(double x, double y, double z, int screenWidth, int screenHeight) {
		Entity e = mc().getCameraEntity();
		if (e == null) return null;
		FloatBuffer m = CameraAccessor.pclient$modelMatrix(), p = CameraAccessor.pclient$projectionMatrix();
		float rx = (float) (x - lerp(e.prevTickX, e.x)), ry = (float) (y - lerp(e.prevTickY, e.y)), rz = (float) (z - lerp(e.prevTickZ, e.z));
		float[] v = mul(m, rx, ry, rz, 1f);
		float[] c = mul(p, v[0], v[1], v[2], v[3]);
		if (c[3] <= 0.05f) return null;
		float nx = c[0] / c[3], ny = c[1] / c[3];
		if (nx < -1 || nx > 1 || ny < -1 || ny > 1) return null;
		return new int[] { Math.round((nx + 1f) / 2f * screenWidth), Math.round((1f - ny) / 2f * screenHeight) };
	}

	/** Sütun öncelikli 4×4 matris × vektör. */
	private static float[] mul(FloatBuffer m, float x, float y, float z, float w) {
		float[] out = new float[4];
		for (int r = 0; r < 4; r++) out[r] = m.get(r) * x + m.get(4 + r) * y + m.get(8 + r) * z + m.get(12 + r) * w;
		return out;
	}

	static void trackTnt(double range) {
		TNT.clear();
		if (mc().world == null || mc().player == null) return;
		double r2 = range * range;
		for (Object o : mc().world.loadedEntities)
			if (o instanceof TntEntity && ((TntEntity) o).squaredDistanceTo(mc().player) <= r2) TNT.add((TntEntity) o);
	}

	static List<int[]> tntMarks(int screenWidth, int screenHeight) {
		List<int[]> out = new ArrayList<>();
		for (TntEntity t : TNT) {
			int[] at = project(lerp(t.prevTickX, t.x), lerp(t.prevTickY, t.y) + 1.2, lerp(t.prevTickZ, t.z), screenWidth, screenHeight);
			//#if MC >= 1.12
			//$ if (at != null) out.add(new int[] { at[0], at[1], t.getRemainingFuse() });
			//#else
			if (at != null) out.add(new int[] { at[0], at[1], t.fuseTimer });
			//#endif
		}
		return out;
	}

	/** 1.8.9'da F3+G yoktur: chunk sınırları PClient tarafından çizilir (1.12.2'deki görüntüyle aynı renkler). */
	public static boolean chunkBorders;

	/** Dünya çiziminin içinde (kamera dönüşümü uygulanmış) çağrılır. */
	public static void renderChunkBorders() {
		Entity e = mc().getCameraEntity();
		if (!chunkBorders || e == null || mc().world == null) return;
		double cx = lerp(e.prevTickX, e.x), cy = lerp(e.prevTickY, e.y), cz = lerp(e.prevTickZ, e.z);
		double x0 = (Math.floor(e.x / 16.0) * 16.0) - cx, z0 = (Math.floor(e.z / 16.0) * 16.0) - cz;
		double bottom = -cy, top = 256.0 - cy;
		// Varlıklardan hemen sonra ışık haritası ve gölgelendirme hâlâ açıktır (Minecraft bir sonraki adımda kapatır).
		mc().gameRenderer.disableLightmap();
		net.minecraft.client.render.DiffuseLighting.disable();
		com.mojang.blaze3d.platform.GlStateManager.disableTexture();
		com.mojang.blaze3d.platform.GlStateManager.disableBlend();
		com.mojang.blaze3d.platform.GlStateManager.disableFog();
		org.lwjgl.opengl.GL11.glLineWidth(1f);
		org.lwjgl.opengl.GL11.glBegin(org.lwjgl.opengl.GL11.GL_LINES);
		// Komşu parçaların köşeleri: kırmızı dikey çizgiler.
		org.lwjgl.opengl.GL11.glColor4f(1f, 0f, 0f, 1f);
		for (int i = -16; i <= 32; i += 16)
			for (int j = -16; j <= 32; j += 16) {
				org.lwjgl.opengl.GL11.glVertex3d(x0 + i, bottom, z0 + j);
				org.lwjgl.opengl.GL11.glVertex3d(x0 + i, top, z0 + j);
			}
		// Bulunduğun parçanın kenarları: her 2 blokta sarı dikey, her 2 blokta sarı yatay, her 16 blokta mavi yatay.
		org.lwjgl.opengl.GL11.glColor4f(1f, 1f, 0f, 1f);
		for (int k = 2; k < 16; k += 2) {
			line(x0 + k, bottom, z0, x0 + k, top, z0);
			line(x0 + k, bottom, z0 + 16, x0 + k, top, z0 + 16);
			line(x0, bottom, z0 + k, x0, top, z0 + k);
			line(x0 + 16, bottom, z0 + k, x0 + 16, top, z0 + k);
		}
		for (int y = 0; y <= 256; y += 2) {
			double ly = y - cy;
			if (y % 16 == 0) org.lwjgl.opengl.GL11.glColor4f(0.25f, 0.25f, 1f, 1f);
			else org.lwjgl.opengl.GL11.glColor4f(1f, 1f, 0f, 1f);
			line(x0, ly, z0, x0 + 16, ly, z0);
			line(x0 + 16, ly, z0, x0 + 16, ly, z0 + 16);
			line(x0 + 16, ly, z0 + 16, x0, ly, z0 + 16);
			line(x0, ly, z0 + 16, x0, ly, z0);
		}
		org.lwjgl.opengl.GL11.glEnd();
		org.lwjgl.opengl.GL11.glColor4f(1f, 1f, 1f, 1f);
		com.mojang.blaze3d.platform.GlStateManager.color(1f, 1f, 1f, 1f);
		com.mojang.blaze3d.platform.GlStateManager.enableFog();
		com.mojang.blaze3d.platform.GlStateManager.enableTexture();
	}

	private static void line(double x1, double y1, double z1, double x2, double y2, double z2) {
		org.lwjgl.opengl.GL11.glVertex3d(x1, y1, z1);
		org.lwjgl.opengl.GL11.glVertex3d(x2, y2, z2);
	}
}
