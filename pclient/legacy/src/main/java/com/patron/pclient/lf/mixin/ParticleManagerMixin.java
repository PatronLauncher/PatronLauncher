package com.patron.pclient.lf.mixin;

import com.patron.pclient.platform.Hooks;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Parçacık azaltma. */
@Mixin(ParticleManager.class)
public abstract class ParticleManagerMixin {
	//#if MC >= 1.12
	//$ @Inject(method = "method_12256(Lnet/minecraft/client/particle/Particle;)V", at = @At("HEAD"), cancellable = true)
	//#else
	@Inject(method = "addParticle(Lnet/minecraft/client/particle/Particle;)V", at = @At("HEAD"), cancellable = true)
	//#endif
	private void pclient$particle(Particle particle, CallbackInfo ci) {
		if (Hooks.dropParticle()) ci.cancel();
	}
}
