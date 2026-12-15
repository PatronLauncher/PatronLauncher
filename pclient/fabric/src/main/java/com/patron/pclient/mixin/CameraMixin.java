package com.patron.pclient.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Yakınlaştırma (görüş alanı) ve serbest bakış (kamera açısı karakterden bağımsız). */
@Mixin(Camera.class)
public abstract class CameraMixin {
	@Inject(method = "calculateFov", at = @At("RETURN"), cancellable = true)
	private void pclient$zoom(float partialTick, CallbackInfoReturnable<Float> cir) {
		cir.setReturnValue(com.patron.pclient.platform.Hooks.zoomFov(cir.getReturnValueF()));
	}

	@WrapOperation(method = "alignWithEntity", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;setRotation(FF)V"))
	private void pclient$freelook(Camera camera, float yRot, float xRot, Operation<Void> original) {
		if (com.patron.pclient.platform.Hooks.freelook()) original.call(camera, com.patron.pclient.platform.Hooks.freelookYaw(), com.patron.pclient.platform.Hooks.freelookPitch());
		else original.call(camera, yRot, xRot);
	}
}
