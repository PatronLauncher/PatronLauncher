package com.patron.pclient.lf.mixin;

import com.patron.pclient.cosmetics.Emotes;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.entity.model.BiPedModel;
import net.minecraft.client.render.model.ModelPart;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Emote oynayan oyuncunun duruşu. Zırh modelleri de kendi açılarını aynı yöntemle hesapladığından hareketi birlikte yapar. */
@Mixin(BiPedModel.class)
public abstract class EmoteMixin {
	/** Oyun parçaları kareler arasında sıfırlamaz: emote'tan önceki duruş bir sonraki karede geri konur. */
	@Unique private float[] pclient$before;

	@Inject(method = "setAngles(FFFFFFLnet/minecraft/entity/Entity;)V", at = @At("HEAD"))
	private void pclient$restore(float a, float b, float c, float d, float e, float f, Entity entity, CallbackInfo ci) {
		if (pclient$before == null) return;
		ModelPart[] parts = pclient$parts();
		for (int i = 0; i < 6; i++) pclient$write(parts[i], pclient$before, i * 6);
		pclient$before = null;
	}

	@Inject(method = "setAngles(FFFFFFLnet/minecraft/entity/Entity;)V", at = @At("TAIL"))
	private void pclient$emote(float a, float b, float c, float d, float e, float f, Entity entity, CallbackInfo ci) {
		if (!Emotes.any() || !(entity instanceof AbstractClientPlayerEntity)) return;
		AbstractClientPlayerEntity p = (AbstractClientPlayerEntity) entity;
		double dx = p.x - p.prevX, dz = p.z - p.prevZ;
		ModelPart[] parts = pclient$parts();
		float[] v = new float[36];
		for (int i = 0; i < 6; i++) pclient$read(parts[i], v, i * 6);
		float[] before = v.clone();
		if (!Emotes.pose(p.getUuid(), dx * dx + dz * dz > 1e-4 || p.handSwinging || p.isSneaking() || p.hurtTime > 0, v)) return;
		for (int i = 0; i < 6; i++) pclient$write(parts[i], v, i * 6);
		pclient$before = before;
		// Şapka katmanı başın çocuğu değildir.
		pclient$write(((BiPedModel) (Object) this).hat, v, 0);
	}

	@Unique
	private ModelPart[] pclient$parts() {
		BiPedModel model = (BiPedModel) (Object) this;
		return new ModelPart[] { model.head, model.body, model.rightArm, model.leftArm, model.rightLeg, model.leftLeg };
	}

	/** Bu sürümlerin eşlemesinde dönüş açıları posX, posY, posZ adını taşır. */
	@Unique
	private static void pclient$read(ModelPart p, float[] v, int at) {
		v[at] = p.pivotX;
		v[at + 1] = p.pivotY;
		v[at + 2] = p.pivotZ;
		v[at + 3] = p.posX;
		v[at + 4] = p.posY;
		v[at + 5] = p.posZ;
	}

	@Unique
	private static void pclient$write(ModelPart p, float[] v, int at) {
		p.pivotX = v[at];
		p.pivotY = v[at + 1];
		p.pivotZ = v[at + 2];
		p.posX = v[at + 3];
		p.posY = v[at + 4];
		p.posZ = v[at + 5];
	}
}
