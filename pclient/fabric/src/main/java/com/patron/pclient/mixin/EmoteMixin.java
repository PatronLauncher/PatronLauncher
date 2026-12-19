package com.patron.pclient.mixin;

import com.patron.pclient.cosmetics.Emotes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Emote oynayan oyuncunun duruşu. Zırh ve pelerin modelleri de aynı yöntemle hazırlandığından hareketi birlikte alır. */
@Mixin(HumanoidModel.class)
public abstract class EmoteMixin {
	@Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;)V", at = @At("TAIL"))
	private void pclient$emote(HumanoidRenderState state, CallbackInfo ci) {
		if (!Emotes.any() || !(state instanceof AvatarRenderState avatar) || Minecraft.getInstance().level == null
			|| !(Minecraft.getInstance().level.getEntity(avatar.id) instanceof AbstractClientPlayer p)) return;
		double dx = p.getX() - p.xo, dz = p.getZ() - p.zo;
		//#if MC >= 26.3
		boolean swinging = p.isSwinging();
		//#else
		//$ boolean swinging = p.swinging;
		//#endif
		HumanoidModel<?> model = (HumanoidModel<?>) (Object) this;
		ModelPart[] parts = { model.head, model.body, model.rightArm, model.leftArm, model.rightLeg, model.leftLeg };
		float[] v = new float[36];
		for (int i = 0; i < 6; i++) pclient$read(parts[i], v, i * 6);
		if (Emotes.pose(p.getUUID(), dx * dx + dz * dz > 1e-4 || swinging || p.isCrouching() || p.hurtTime > 0, v))
			for (int i = 0; i < 6; i++) pclient$write(parts[i], v, i * 6);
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
