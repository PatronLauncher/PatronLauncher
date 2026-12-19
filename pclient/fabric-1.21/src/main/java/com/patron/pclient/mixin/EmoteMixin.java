package com.patron.pclient.mixin;

import com.patron.pclient.cosmetics.Emotes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
//#if MC >= 1.21.9
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
//#elif MC >= 1.21.2
//$ import net.minecraft.client.renderer.entity.state.PlayerRenderState;
//#endif
//#if MC >= 1.21.2
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
//#else
//$ import net.minecraft.world.entity.LivingEntity;
//#endif
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Emote oynayan oyuncunun duruşu. Zırh modelleri duruşu oyuncunun modelinden aldığından hareketi birlikte yapar. */
@Mixin(HumanoidModel.class)
public abstract class EmoteMixin {
	//#if MC >= 1.21.2
	@Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;)V", at = @At("TAIL"))
	private void pclient$emote(HumanoidRenderState state, CallbackInfo ci) {
		//#if MC >= 1.21.9
		if (!Emotes.any() || !(state instanceof AvatarRenderState player)) return;
		//#else
		//$ if (!Emotes.any() || !(state instanceof PlayerRenderState player)) return;
		//#endif
		if (Minecraft.getInstance().level != null && Minecraft.getInstance().level.getEntity(player.id) instanceof AbstractClientPlayer p) pclient$pose(p);
	}
	//#else
	//$ /** Oyun bu sürümlerde parçaları kareler arasında sıfırlamaz: emote'tan önceki duruş bir sonraki karede geri konur. */
	//$ @Unique private float[] pclient$before;
	//$
	//#if MC >= 1.15
	//$ @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("HEAD"))
	//$ private void pclient$restore(LivingEntity entity, float a, float b, float c, float d, float e, CallbackInfo ci) {
	//#else
	//$ @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFFF)V", at = @At("HEAD"))
	//$ private void pclient$restore(LivingEntity entity, float a, float b, float c, float d, float e, float f, CallbackInfo ci) {
	//#endif
	//$ 	if (pclient$before == null) return;
	//$ 	ModelPart[] parts = pclient$parts();
	//$ 	for (int i = 0; i < 6; i++) pclient$write(parts[i], pclient$before, i * 6);
	//$ 	pclient$before = null;
	//$ }
	//$
	//#if MC >= 1.15
	//$ @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
	//$ private void pclient$emote(LivingEntity entity, float a, float b, float c, float d, float e, CallbackInfo ci) {
	//#else
	//$ @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFFF)V", at = @At("TAIL"))
	//$ private void pclient$emote(LivingEntity entity, float a, float b, float c, float d, float e, float f, CallbackInfo ci) {
	//#endif
	//$ 	if (Emotes.any() && entity instanceof AbstractClientPlayer) pclient$pose((AbstractClientPlayer) entity);
	//$ }
	//#endif

	@Unique
	private void pclient$pose(AbstractClientPlayer p) {
		double dx = p.getX() - p.xo, dz = p.getZ() - p.zo;
		//#if MC >= 1.15
		boolean sneaking = p.isCrouching();
		//#else
		//$ boolean sneaking = p.isVisuallySneaking();
		//#endif
		ModelPart[] parts = pclient$parts();
		float[] v = new float[36];
		for (int i = 0; i < 6; i++) pclient$read(parts[i], v, i * 6);
		//#if MC < 1.21.2
		//$ float[] before = v.clone();
		//#endif
		if (!Emotes.pose(p.getUUID(), dx * dx + dz * dz > 1e-4 || p.swinging || sneaking || p.hurtTime > 0, v)) return;
		for (int i = 0; i < 6; i++) pclient$write(parts[i], v, i * 6);
		//#if MC < 1.21.2
		//$ pclient$before = before;
		//$ // Bu sürümlerde şapka katmanı başın çocuğu değildir.
		//$ ((HumanoidModel<?>) (Object) this).hat.copyFrom(parts[0]);
		//#endif
	}

	@Unique
	private ModelPart[] pclient$parts() {
		HumanoidModel<?> model = (HumanoidModel<?>) (Object) this;
		return new ModelPart[] { model.head, model.body, model.rightArm, model.leftArm, model.rightLeg, model.leftLeg };
	}

	@Unique
	private static void pclient$read(ModelPart p, float[] v, int at) {
		v[at] = p.x;
		v[at + 1] = p.y;
		v[at + 2] = p.z;
		v[at + 3] = p.xRot;
		v[at + 4] = p.yRot;
		v[at + 5] = p.zRot;
	}

	@Unique
	private static void pclient$write(ModelPart p, float[] v, int at) {
		p.x = v[at];
		p.y = v[at + 1];
		p.z = v[at + 2];
		p.xRot = v[at + 3];
		p.yRot = v[at + 4];
		p.zRot = v[at + 5];
	}
}
