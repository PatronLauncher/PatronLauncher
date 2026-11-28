package com.patron.pclient.mixin;

import net.minecraft.client.renderer.LightTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tam aydınlatma: ışık haritasına gece görüşü yoğunluğu ekler (yalnızca görüntü). */
@Mixin(LightTexture.class)
public abstract class LightmapMixin {
	@Shadow private boolean updateLightTexture;

	/** Fullbright açılıp kapanınca ışık haritası hemen yenilensin (menüde oyun duraklarken tik gelmez). */
	@Inject(method = "updateLightTexture", at = @At("HEAD"))
	private void pclient$refresh(float partialTick, CallbackInfo ci) {
		if (com.patron.pclient.platform.Hooks.fullbrightChanged()) updateLightTexture = true;
	}

	/** Işık haritası tamponunun dördüncü değeri gece görüşü yoğunluğudur. */
	@ModifyArg(method = "updateLightTexture", at = @At(value = "INVOKE",
		target = "Lcom/mojang/blaze3d/buffers/Std140Builder;putFloat(F)Lcom/mojang/blaze3d/buffers/Std140Builder;", ordinal = 3))
	private float pclient$fullbright(float nightVision) {
		float f = com.patron.pclient.platform.Hooks.fullbright();
		return f > 0 ? Math.max(nightVision, f) : nightVision;
	}
}
