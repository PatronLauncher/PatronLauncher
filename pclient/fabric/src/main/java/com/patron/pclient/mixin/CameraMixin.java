package com.patron.pclient.mixin;

import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Yakınlaştırma (görüş alanı) ve serbest bakış (kamera açısı karakterden bağımsız). */
@Mixin(Camera.class)
public abstract class CameraMixin {
	@Shadow protected abstract void setRotation(float yRot, float xRot);

	@Inject(method = "calculateFov", at = @At("RETURN"), cancellable = true)
	private void pclient$zoom(float partialTick, CallbackInfoReturnable<Float> cir) {
		cir.setReturnValue(com.patron.pclient.platform.Hooks.zoomFov(cir.getReturnValueF()));
	}

	@Redirect(method = "alignWithEntity", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;setRotation(FF)V"))
	private void pclient$freelook(Camera camera, float yRot, float xRot) {
		if (com.patron.pclient.platform.Hooks.freelook()) setRotation(com.patron.pclient.platform.Hooks.freelookYaw(), com.patron.pclient.platform.Hooks.freelookPitch());
		else setRotation(yRot, xRot);
	}
}
