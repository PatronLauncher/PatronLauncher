package com.patron.pclient.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Hasar sallantısını ve bulantıyı kapatma. */
@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
	@Inject(method = "bobHurt", at = @At("HEAD"), cancellable = true)
	private void pclient$noHurtCam(CameraRenderState camera, PoseStack pose, CallbackInfo ci) {
		if (!com.patron.pclient.platform.Hooks.cameraShake()) ci.cancel();
	}

	/**
	 * Bulantıda (ve portalda) görüntünün bükülmesi: "Bulantıyı gizle" açıkken şiddeti sıfırdır. Yeşil katman ayrıca gizlenir;
	 * varsayılan ayarda Minecraft katmanı değil bu bükülmeyi gösterir.
	 */
	@Redirect(method = "renderLevel", at = @At(value = "INVOKE", target = "Ljava/lang/Math;max(FF)F", ordinal = 0, remap = false))
	private float pclient$nausea(float portal, float nausea) {
		return com.patron.pclient.modules.InterfaceModules.ScreenEffects.hideNausea() ? 0 : Math.max(portal, nausea);
	}
}
