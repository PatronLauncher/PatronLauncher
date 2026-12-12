package com.patron.pclient.lf.mixin;

import com.patron.pclient.platform.WarmStart;
import net.minecraft.client.sound.SoundSystem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Hazır bekleyen oyun gösterilene kadar sessizdir (ana menü müziği dahil); gösterilince ses düzeyleri yenilenir. */
@Mixin(SoundSystem.class)
public abstract class SoundSystemMixin {
	//#if MC >= 1.12
	//$ @Inject(method = "method_12540", at = @At("RETURN"), cancellable = true)
	//#else
	@Inject(method = "method_7100", at = @At("RETURN"), cancellable = true)
	//#endif
	private void pclient$silentWhileHidden(CallbackInfoReturnable<Float> cir) {
		if (WarmStart.hidden()) cir.setReturnValue(0.0F);
	}
}
