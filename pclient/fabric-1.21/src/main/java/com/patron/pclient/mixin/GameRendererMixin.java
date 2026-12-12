package com.patron.pclient.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Hasar sallantısını ve bulantıyı kapatma, yakınlaştırma (görüş alanı). */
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

	/**
	 * Bulantıda (ve portalda) görüntünün bükülmesi: "Bulantıyı gizle" açıkken şiddeti sıfırdır. Yeşil katman ayrıca gizlenir;
	 * varsayılan ayarda Minecraft katmanı değil bu bükülmeyi gösterir.
	 */
	//#if MC >= 1.21.5
	@Redirect(method = "renderLevel", at = @At(value = "INVOKE", target = "Ljava/lang/Math;max(FF)F", ordinal = 0, remap = false))
	private float pclient$nausea(float portal, float nausea) {
		return com.patron.pclient.modules.InterfaceModules.ScreenEffects.hideNausea() ? 0 : Math.max(portal, nausea);
	}
	//#else
	//#if MC >= 1.15
	//$ @Redirect(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/Mth;lerp(FFF)F"))
	//#else
	//$ @Redirect(method = "setupCamera", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/Mth;lerp(FFF)F"))
	//#endif
	//$ private float pclient$nausea(float partialTick, float previous, float current) {
	//$ 	return com.patron.pclient.modules.InterfaceModules.ScreenEffects.hideNausea() ? 0 : net.minecraft.util.Mth.lerp(partialTick, previous, current);
	//$ }
	//#endif

	// 1.21.2'de bu katman arayüze (HudMixin) taşındı; 1.15 öncesinde yoktur.
	//#if MC >= 1.15 && MC < 1.21.2
	//$ @Inject(method = "renderConfusionOverlay", at = @At("HEAD"), cancellable = true)
	//#if MC >= 1.20
	//$ private void pclient$nauseaOverlay(net.minecraft.client.gui.GuiGraphics graphics, float strength, CallbackInfo ci) {
	//#else
	//$ private void pclient$nauseaOverlay(float strength, CallbackInfo ci) {
	//#endif
	//$ 	if (com.patron.pclient.modules.InterfaceModules.ScreenEffects.hideNausea()) ci.cancel();
	//$ }
	//#endif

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
