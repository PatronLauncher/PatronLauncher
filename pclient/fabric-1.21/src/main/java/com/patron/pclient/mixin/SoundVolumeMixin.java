package com.patron.pclient.mixin;

import com.patron.pclient.platform.WarmStart;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.sounds.SoundSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Hazır bekleyen oyun gösterilene kadar sessizdir (ana menü müziği dahil); gösterilince ses düzeyleri yenilenir. */
@Mixin(SoundEngine.class)
public abstract class SoundVolumeMixin {
	//#if MC >= 1.19
	@Inject(method = "calculateVolume(FLnet/minecraft/sounds/SoundSource;)F", at = @At("RETURN"), cancellable = true)
	private void pclient$silentWhileHidden(float volume, SoundSource source, CallbackInfoReturnable<Float> cir) {
	//#else
	//$ @Inject(method = "calculateVolume(Lnet/minecraft/client/resources/sounds/SoundInstance;)F", at = @At("RETURN"), cancellable = true)
	//$ private void pclient$silentWhileHidden(net.minecraft.client.resources.sounds.SoundInstance sound, CallbackInfoReturnable<Float> cir) {
	//#endif
		if (WarmStart.hidden()) cir.setReturnValue(0.0F);
	}
}
