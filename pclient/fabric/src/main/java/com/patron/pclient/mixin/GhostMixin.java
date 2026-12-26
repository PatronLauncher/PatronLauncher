package com.patron.pclient.mixin;

import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
//#if MC >= 26.3
import com.mojang.renderpearl.api.commands.RenderPass;
import com.patron.pclient.fabric.Ghost26;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//#endif

/** Hayalet yapı (Yapı Atölyesi): kare başında hazırlanır, katı bloklardan hemen sonra çizilir. */
@Mixin(LevelRenderer.class)
public abstract class GhostMixin {
	//#if MC >= 26.3
	@Shadow @Final private LevelRenderState levelRenderState;

	@Inject(method = "render", at = @At("HEAD"))
	private void pclient$prepareGhost(CallbackInfo ci) { Ghost26.prepare(levelRenderState.cameraRenderState); }

	@Inject(method = "executeSolid", at = @At("TAIL"))
	private void pclient$ghost(CallbackInfo ci, @com.llamalad7.mixinextras.sugar.Local(argsOnly = true) RenderPass pass) { Ghost26.draw(pass, levelRenderState.cameraRenderState); }
	//#endif
}
