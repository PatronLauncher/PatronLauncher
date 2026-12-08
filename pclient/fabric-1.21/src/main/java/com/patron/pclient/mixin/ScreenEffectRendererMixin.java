package com.patron.pclient.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
//#if MC >= 1.15
import net.minecraft.client.renderer.ScreenEffectRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
//#endif
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Alçak ateş: ekrandaki ateş katmanı aşağı kaydırılır; dönüşüm yalnızca bu çizim için geçerlidir. */
//#if MC >= 1.15
@Mixin(ScreenEffectRenderer.class)
//#else
//$ // 1.15 öncesi ekran ateşi ItemInHandRenderer'ın kendi (örnek) yöntemi; dönüşüm GL yığınında.
//$ @Mixin(net.minecraft.client.renderer.ItemInHandRenderer.class)
//#endif
public abstract class ScreenEffectRendererMixin {
	@Inject(method = "renderFire", at = @At("HEAD"))
	//#if MC >= 1.21.9
	private static void pclient$lowerFire(PoseStack pose, MultiBufferSource buffers, TextureAtlasSprite sprite, CallbackInfo ci) {
	//#elif MC >= 1.21.2
	//$ private static void pclient$lowerFire(PoseStack pose, MultiBufferSource buffers, CallbackInfo ci) {
	//#elif MC >= 1.15
	//$ private static void pclient$lowerFire(net.minecraft.client.Minecraft mc, PoseStack pose, CallbackInfo ci) {
	//#else
	//$ private void pclient$lowerFire(CallbackInfo ci) {
	//$ 	PoseStack pose = PoseStack.GL;
	//#endif
		pose.pushPose();
		pose.translate(0f, -com.patron.pclient.platform.Hooks.fireShift(), 0f);
	}

	@Inject(method = "renderFire", at = @At("TAIL"))
	//#if MC >= 1.21.9
	private static void pclient$restoreFire(PoseStack pose, MultiBufferSource buffers, TextureAtlasSprite sprite, CallbackInfo ci) {
	//#elif MC >= 1.21.2
	//$ private static void pclient$restoreFire(PoseStack pose, MultiBufferSource buffers, CallbackInfo ci) {
	//#elif MC >= 1.15
	//$ private static void pclient$restoreFire(net.minecraft.client.Minecraft mc, PoseStack pose, CallbackInfo ci) {
	//#else
	//$ private void pclient$restoreFire(CallbackInfo ci) {
	//$ 	PoseStack pose = PoseStack.GL;
	//#endif
		pose.popPose();
	}
}
