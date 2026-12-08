package com.patron.pclient.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Hasar sallantısını kapatma ve yakınlaştırma (görüş alanı). */
@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
	@Inject(method = "bobHurt", at = @At("HEAD"), cancellable = true)
	//#if MC >= 1.15
	private void pclient$noHurtCam(PoseStack pose, float partialTick, CallbackInfo ci) {
	//#else
	//$ private void pclient$noHurtCam(float partialTick, CallbackInfo ci) {
	//#endif
		if (!com.patron.pclient.platform.Hooks.cameraShake()) ci.cancel();
	}

	@Inject(method = "getFov", at = @At("RETURN"), cancellable = true)
	//#if MC >= 1.21.2
	private void pclient$zoom(Camera camera, float partialTick, boolean useFovSetting, CallbackInfoReturnable<Float> cir) {
		// El/eşya katmanı getFov(…, false) ile çizilir; yakınlaştırma yalnızca dünyaya uygulanır (26.3'teki calculateFov gibi).
		if (useFovSetting) cir.setReturnValue(com.patron.pclient.platform.Hooks.zoomFov(cir.getReturnValueF()));
	//#else
	//$ private void pclient$zoom(Camera camera, float partialTick, boolean useFovSetting, CallbackInfoReturnable<Double> cir) {
	//$ 	if (useFovSetting) cir.setReturnValue((double) com.patron.pclient.platform.Hooks.zoomFov((float) cir.getReturnValueD()));
	//#endif
	}
}
