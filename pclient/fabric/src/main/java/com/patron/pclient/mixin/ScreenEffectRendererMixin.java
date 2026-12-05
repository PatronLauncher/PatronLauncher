package com.patron.pclient.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.ScreenEffectRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Alçak ateş: ekrandaki ateş katmanı aşağı kaydırılır; dönüşüm yalnızca bu çizim için geçerlidir. */
@Mixin(ScreenEffectRenderer.class)
public abstract class ScreenEffectRendererMixin {
	//#if MC >= 26.2
	@Inject(method = "submitFire", at = @At("HEAD"))
	private static void pclient$lowerFire(PoseStack pose, SubmitNodeCollector collector, TextureAtlasSprite sprite, CallbackInfo ci) {
	//#else
	//$ @Inject(method = "renderFire", at = @At("HEAD"))
	//$ private static void pclient$lowerFire(PoseStack pose, net.minecraft.client.renderer.MultiBufferSource buffers, TextureAtlasSprite sprite, CallbackInfo ci) {
	//#endif
		pose.pushPose();
		pose.translate(0f, -com.patron.pclient.platform.Hooks.fireShift(), 0f);
	}

	//#if MC >= 26.2
	@Inject(method = "submitFire", at = @At("TAIL"))
	private static void pclient$restoreFire(PoseStack pose, SubmitNodeCollector collector, TextureAtlasSprite sprite, CallbackInfo ci) {
	//#else
	//$ @Inject(method = "renderFire", at = @At("TAIL"))
	//$ private static void pclient$restoreFire(PoseStack pose, net.minecraft.client.renderer.MultiBufferSource buffers, TextureAtlasSprite sprite, CallbackInfo ci) {
	//#endif
		pose.popPose();
	}
}
