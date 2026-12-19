package com.patron.pclient.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.patron.pclient.cosmetics.Cosmetics;
import com.patron.pclient.fabric.Textures26;
import com.patron.pclient.platform.Texture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.CapeLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.ClientAsset;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.world.item.Items;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** PatronLauncher kozmetikleri: pelerin oyunun kendi pelerin dokusunun yerine geçer, modelli olanlar pelerin katmanında çizilir. */
public final class CosmeticMixins {
	private CosmeticMixins() {}

	/** Pelerin katmanı her oyuncu için çağrılır (pelerini olmasa da); gövde parçaları o karenin pozundadır. */
	@Mixin(CapeLayer.class)
	public abstract static class Layer {
		@Inject(method = "submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/client/renderer/entity/state/AvatarRenderState;FF)V", at = @At("HEAD"))
		private void pclient$cosmetics(PoseStack pose, SubmitNodeCollector out, int light, AvatarRenderState state, float yaw, float pitch, CallbackInfo ci) {
			if (Minecraft.getInstance().level == null || state.isInvisible || !(Minecraft.getInstance().level.getEntity(state.id) instanceof AbstractClientPlayer p)) return;
			HumanoidModel<?> model = (HumanoidModel<?>) ((RenderLayer<?, ?>) (Object) this).getParentModel();
			boolean elytra = p.getItemBySlot(EquipmentSlot.CHEST).getItem() == Items.ELYTRA;
			Cosmetics.draw(p.getUUID(), elytra, p.isFallFlying(), p.isCrouching(), p.isSprinting(), p.getX() - p.xo, p.getZ() - p.zo, (part, texture, vertices, glow) -> {
				int shade = glow ? 0xF000F0 : light;
				pose.pushPose();
				// Eğilen oyuncu 0,125 blok aşağıda çizilir; aura yere gömülmesin.
				if (!part.equals("root")) pclient$part(model, part).translateAndRotate(pose);
				else if (p.isCrouching()) pose.translate(0, -0.134, 0);
				out.submitCustomGeometry(pose, RenderTypes.entityTranslucent(((Textures26.Tex) texture).id()), (entry, buffer) -> pclient$emit(entry, buffer, vertices, shade));
				pose.popPose();
			});
		}

		@Unique
		private static ModelPart pclient$part(HumanoidModel<?> model, String part) {
			switch (part) {
				case "head": return model.head;
				case "rightArm": return model.rightArm;
				case "leftArm": return model.leftArm;
				case "rightLeg": return model.rightLeg;
				case "leftLeg": return model.leftLeg;
				default: return model.body;
			}
		}

		@Unique
		private static void pclient$emit(PoseStack.Pose pose, VertexConsumer out, float[] v, int light) {
			for (int i = 0; i < v.length; i += Cosmetics.STRIDE)
				out.addVertex(pose, v[i], v[i + 1], v[i + 2]).setColor(255, 255, 255, 255).setUv(v[i + 3], v[i + 4]).setOverlay(OverlayTexture.NO_OVERLAY)
					.setLight(light).setNormal(pose, v[i + 5], v[i + 6], v[i + 7]);
		}
	}

	/**
	 * Kozmetik pelerin, oyuncunun Minecraft pelerininin yerine geçer. Oyun, elytra dokusu olmayan oyuncuda elytrayı
	 * pelerin dokusundan çizer; kozmetik dokularda o bölge boştur, bu yüzden elytra eskiden neyle çiziliyorsa o verilir.
	 */
	@Mixin(AbstractClientPlayer.class)
	public abstract static class Skin {
		@Unique private static final Identifier PCLIENT$ELYTRA = Identifier.withDefaultNamespace("textures/entity/equipment/wings/elytra.png");

		@Inject(method = "getSkin", at = @At("RETURN"), cancellable = true)
		private void pclient$skin(CallbackInfoReturnable<PlayerSkin> cir) {
			Texture texture = Cosmetics.cape(((AbstractClientPlayer) (Object) this).getUUID());
			if (texture == null) return;
			Identifier cape = ((Textures26.Tex) texture).id();
			PlayerSkin s = cir.getReturnValue();
			ClientAsset.Texture elytra = s.elytra() != null ? s.elytra() : s.cape() != null ? s.cape() : new ClientAsset.ResourceTexture(PCLIENT$ELYTRA, PCLIENT$ELYTRA);
			cir.setReturnValue(new PlayerSkin(s.body(), new ClientAsset.ResourceTexture(cape, cape), elytra, s.model(), s.secure()));
		}
	}
}
