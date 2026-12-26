package com.patron.pclient.mixin;

import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
//#if MC >= 1.21.11
import com.patron.pclient.fabric.Ghost121;
import net.minecraft.client.renderer.state.LevelRenderState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//#endif

/** Hayalet yapı (Yapı Atölyesi): katı bloklar ve varlıklardan sonra, yarı saydam arazi ve sudan önce çizilir. */
@Mixin(LevelRenderer.class)
public abstract class GhostMixin {
	//#if MC >= 1.21.11
	@Shadow @Final private LevelRenderState levelRenderState;

	@Inject(method = "finalizeGizmoCollection", at = @At("HEAD"))
	private void pclient$ghost(CallbackInfo ci) { Ghost121.draw(levelRenderState.cameraRenderState); }
	//#endif
}
