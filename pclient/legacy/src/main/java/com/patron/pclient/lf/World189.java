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
}
