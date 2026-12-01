package com.patron.pclient.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.ScreenEffectRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Alçak ateş: ekrandaki ateş katmanı aşağı kaydırılır; dönüşüm yalnızca bu çizim için geçerlidir. */
@Mixin(ScreenEffectRenderer.class)
public abstract class ScreenEffectRendererMixin {
	@Inject(method = "renderFire", at = @At("HEAD"))
	//#if MC >= 1.21.9
	private static void pclient$lowerFire(PoseStack pose, MultiBufferSource buffers, TextureAtlasSprite sprite, CallbackInfo ci) {
	//#elif MC >= 1.21.2
	//$ private static void pclient$lowerFire(PoseStack pose, MultiBufferSource buffers, CallbackInfo ci) {
	//#else
	//$ private static void pclient$lowerFire(net.minecraft.client.Minecraft mc, PoseStack pose, CallbackInfo ci) {
	//#endif
		pose.pushPose();
		pose.translate(0f, -com.patron.pclient.platform.Hooks.fireShift(), 0f);
	}

	@Inject(method = "renderFire", at = @At("TAIL"))
	//#if MC >= 1.21.9
	private static void pclient$restoreFire(PoseStack pose, MultiBufferSource buffers, TextureAtlasSprite sprite, CallbackInfo ci) {
	//#elif MC >= 1.21.2
	//$ private static void pclient$restoreFire(PoseStack pose, MultiBufferSource buffers, CallbackInfo ci) {
	//#else
	//$ private static void pclient$restoreFire(net.minecraft.client.Minecraft mc, PoseStack pose, CallbackInfo ci) {
	//#endif
		pose.popPose();
	}
}
