package com.patron.pclient.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Serbest bakış: kamera açısı karakterden bağımsız (yakınlaştırma GameRendererMixin'de). */
@Mixin(Camera.class)
public abstract class CameraMixin {
	/** setup'taki ilk iki setRotation karakterin bakışını alır (vagonda / normal); üçüncüsü ön görünüm çevirmesidir. */
	@WrapOperation(method = "setup", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;setRotation(FF)V", ordinal = 0))
	private void pclient$freelookCart(Camera camera, float yRot, float xRot, Operation<Void> original) { pclient$rotate(camera, yRot, xRot, original); }

	@WrapOperation(method = "setup", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;setRotation(FF)V", ordinal = 1))
	private void pclient$freelook(Camera camera, float yRot, float xRot, Operation<Void> original) { pclient$rotate(camera, yRot, xRot, original); }

	@org.spongepowered.asm.mixin.Unique
	private static void pclient$rotate(Camera camera, float yRot, float xRot, Operation<Void> original) {
		if (com.patron.pclient.platform.Hooks.freelook()) original.call(camera, com.patron.pclient.platform.Hooks.freelookYaw(), com.patron.pclient.platform.Hooks.freelookPitch());
		else original.call(camera, yRot, xRot);
	}
}
