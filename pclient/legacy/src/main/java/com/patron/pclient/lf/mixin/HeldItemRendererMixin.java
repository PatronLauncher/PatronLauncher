package com.patron.pclient.lf.mixin;

import com.mojang.blaze3d.platform.GlStateManager;
import com.patron.pclient.modules.InterfaceModules;
import com.patron.pclient.platform.Hooks;
import net.minecraft.client.render.item.HeldItemRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Birinci şahısta el görünümü ve alçak ateş. */
@Mixin(HeldItemRenderer.class)
public abstract class HeldItemRendererMixin {
	@Unique private boolean pclient$handPushed, pclient$firePushed;

	@Inject(method = "renderArmHoldingItem", at = @At("HEAD"))
	private void pclient$hand(float tickDelta, CallbackInfo ci) { pclient$handPushed = InterfaceModules.HandView.begin(); }

	@Inject(method = "renderArmHoldingItem", at = @At("RETURN"))
	private void pclient$handEnd(float tickDelta, CallbackInfo ci) {
		if (pclient$handPushed) GlStateManager.popMatrix();
		pclient$handPushed = false;
	}

	//#if MC >= 1.12
	//$ @Inject(method = "method_14680", at = @At("HEAD"))
	//$ private void pclient$fire(CallbackInfo ci) { pclient$fireStart(); }
	//$
	//$ @Inject(method = "method_14680", at = @At("RETURN"))
	//$ private void pclient$fireEnd(CallbackInfo ci) { pclient$fireStop(); }
	//#else
	@Inject(method = "renderFireOverlay", at = @At("HEAD"))
	private void pclient$fire(float tickDelta, CallbackInfo ci) { pclient$fireStart(); }

	@Inject(method = "renderFireOverlay", at = @At("RETURN"))
	private void pclient$fireEnd(float tickDelta, CallbackInfo ci) { pclient$fireStop(); }
	//#endif

	@Unique private void pclient$fireStart() {
		float shift = Hooks.fireShift();
		pclient$firePushed = shift > 0;
		if (!pclient$firePushed) return;
		GlStateManager.pushMatrix();
		GlStateManager.translate(0f, -shift, 0f);
	}

	@Unique private void pclient$fireStop() {
		if (pclient$firePushed) GlStateManager.popMatrix();
		pclient$firePushed = false;
	}
}
