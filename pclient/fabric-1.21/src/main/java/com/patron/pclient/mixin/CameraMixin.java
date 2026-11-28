package com.patron.pclient.mixin;

import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Serbest bakış: kamera açısı karakterden bağımsız (yakınlaştırma GameRendererMixin'de). */
@Mixin(Camera.class)
public abstract class CameraMixin {
	@Shadow protected abstract void setRotation(float yRot, float xRot);

	/** setup'taki ilk iki setRotation karakterin bakışını alır (vagonda / normal); üçüncüsü ön görünüm çevirmesidir. */
	@Redirect(method = "setup", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;setRotation(FF)V", ordinal = 0))
	private void pclient$freelookCart(Camera camera, float yRot, float xRot) { pclient$rotate(yRot, xRot); }

	@Redirect(method = "setup", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;setRotation(FF)V", ordinal = 1))
	private void pclient$freelook(Camera camera, float yRot, float xRot) { pclient$rotate(yRot, xRot); }

	@org.spongepowered.asm.mixin.Unique
	private void pclient$rotate(float yRot, float xRot) {
		if (com.patron.pclient.platform.Hooks.freelook()) setRotation(com.patron.pclient.platform.Hooks.freelookYaw(), com.patron.pclient.platform.Hooks.freelookPitch());
		else setRotation(yRot, xRot);
	}
}
