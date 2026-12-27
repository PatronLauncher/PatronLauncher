package com.patron.pclient.mixin;

import com.patron.pclient.fabric.Ghost26;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Hayalet yapı (Yapı Atölyesi): katı bloklardan sonra, yarı saydam arazi ve sudan önce çizilir. */
@Mixin(LevelRenderer.class)
public abstract class GhostMixin {
	@Shadow @Final private LevelRenderState levelRenderState;

	//#if MC >= 26.3
	@Inject(method = "render", at = @At("HEAD"))
	private void pclient$prepareGhost(CallbackInfo ci) { Ghost26.prepare(levelRenderState.cameraRenderState); }

	@Inject(method = "executeSolid", at = @At("TAIL"))
	private void pclient$ghost(CallbackInfo ci, @com.llamalad7.mixinextras.sugar.Local(argsOnly = true) com.mojang.renderpearl.api.commands.RenderPass pass) { Ghost26.draw(pass, levelRenderState.cameraRenderState); }
	//#elif MC >= 26.2
	//$ @Inject(method = "lambda$addMainPass$0", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher$PreparedFrame;executeSolid()V", shift = At.Shift.AFTER))
	//$ private void pclient$ghost(CallbackInfo ci) { Ghost26.draw(levelRenderState.cameraRenderState); }
	//#else
	//$ @Inject(method = "finalizeGizmoCollection", at = @At("HEAD"))
	//$ private void pclient$ghost(CallbackInfo ci) { Ghost26.draw(levelRenderState.cameraRenderState); }
	//#endif
}
