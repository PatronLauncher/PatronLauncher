package com.patron.pclient.lf.mixin;

import net.minecraft.client.render.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.nio.FloatBuffer;

/** Kameranın o karedeki matrisleri (iz düşüm: yol noktaları, TNT sayacı). */
@Mixin(Camera.class)
public interface CameraAccessor {
	@Accessor("MODEL_MATRIX")
	static FloatBuffer pclient$modelMatrix() { throw new AssertionError(); }

	@Accessor("PROJECTION_MATRIX")
	static FloatBuffer pclient$projectionMatrix() { throw new AssertionError(); }
	//#if MC >= 1.12

	//$ /** Kameranın oyuncu gözüne göre konumu (1.8.9'da Camera.getPosition() herkese açık). */
	//$ @Accessor("position")
	//$ static net.minecraft.util.math.Vec3d pclient$position() { throw new AssertionError(); }
	//#endif
}
