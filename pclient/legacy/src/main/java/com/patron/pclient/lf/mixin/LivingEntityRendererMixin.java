package com.patron.pclient.lf.mixin;

import com.patron.pclient.modules.InterfaceModules;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Kendi isim etiketin (üçüncü şahıs) ve hasar rengi. */
@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin {
	@org.spongepowered.asm.mixin.Shadow public abstract void method_10208(net.minecraft.entity.Entity entity, double x, double y, double z);

	/** Duvarın arkasındaki varlığın gövdesi çizilmez; isim etiketi Minecraft'taki gibi kalır. */
	@Inject(method = "render(Lnet/minecraft/entity/LivingEntity;DDDFF)V", at = @At("HEAD"), cancellable = true)
	private void pclient$behindWall(LivingEntity entity, double x, double y, double z, float yaw, float tickDelta, org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
		if (!com.patron.pclient.lf.Cull189.hiddenLiving(entity)) return;
		method_10208(entity, x, y, z);
		ci.cancel();
	}

	@Inject(method = "hasLabel(Lnet/minecraft/entity/LivingEntity;)Z", at = @At("HEAD"), cancellable = true)
	private void pclient$ownName(LivingEntity entity, CallbackInfoReturnable<Boolean> cir) {
		if (InterfaceModules.OwnName.shows(entity)) cir.setReturnValue(true);
	}

	/** Hasar rengi GL renk tamponuna kırmızı, yeşil, mavi, saydamlık sırasıyla yazılır (ilk dört put). */
	@ModifyArg(method = "method_10252", at = @At(value = "INVOKE", target = "Ljava/nio/FloatBuffer;put(F)Ljava/nio/FloatBuffer;", ordinal = 0, remap = false))
	private float pclient$hitRed(float v) { return channel(v, 0); }

	@ModifyArg(method = "method_10252", at = @At(value = "INVOKE", target = "Ljava/nio/FloatBuffer;put(F)Ljava/nio/FloatBuffer;", ordinal = 1, remap = false))
	private float pclient$hitGreen(float v) { return channel(v, 1); }

	@ModifyArg(method = "method_10252", at = @At(value = "INVOKE", target = "Ljava/nio/FloatBuffer;put(F)Ljava/nio/FloatBuffer;", ordinal = 2, remap = false))
	private float pclient$hitBlue(float v) { return channel(v, 2); }

	private static float channel(float vanilla, int i) {
		float[] c = InterfaceModules.HitColor.rgb();
		return c == null ? vanilla : c[i];
	}
}
