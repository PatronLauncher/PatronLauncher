package com.patron.pclient.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.patron.pclient.cosmetics.Cosmetics;
import com.patron.pclient.cosmetics.Emotes;
import com.patron.pclient.fabric.Mc;
import com.patron.pclient.fabric.Quads121;
import com.patron.pclient.fabric.Textures121;
import com.patron.pclient.platform.Texture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
//#if MC >= 1.21.9
import net.minecraft.client.renderer.SubmitNodeCollector;
//#elif MC >= 1.15
//$ import net.minecraft.client.renderer.MultiBufferSource;
//#endif
import net.minecraft.client.renderer.entity.layers.CapeLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
//#if MC >= 1.21.9
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
//#elif MC >= 1.21.2
//$ import net.minecraft.client.renderer.entity.state.PlayerRenderState;
//#endif
//#if MC >= 1.21.11
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
//#elif MC >= 1.15
//$ import net.minecraft.client.renderer.RenderType;
//#endif
//#if MC >= 1.21.9
import net.minecraft.core.ClientAsset;
//#endif
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;
//#if MC >= 1.21.9
import net.minecraft.world.entity.player.PlayerSkin;
//#elif MC >= 1.20.2
//$ import net.minecraft.client.resources.PlayerSkin;
//#endif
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
		//#if MC >= 1.21.9
		@Inject(method = "submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/client/renderer/entity/state/AvatarRenderState;FF)V", at = @At("HEAD"))
		private void pclient$cosmetics(PoseStack pose, SubmitNodeCollector out, int light, AvatarRenderState state, float yaw, float pitch, CallbackInfo ci) {
			if (Minecraft.getInstance().level == null || state.isInvisible || !(Minecraft.getInstance().level.getEntity(state.id) instanceof AbstractClientPlayer p)) return;
		//#elif MC >= 1.21.2
		//$ @Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/client/renderer/entity/state/PlayerRenderState;FF)V", at = @At("HEAD"))
		//$ private void pclient$cosmetics(PoseStack pose, MultiBufferSource out, int light, PlayerRenderState state, float yaw, float pitch, CallbackInfo ci) {
		//$ 	if (Minecraft.getInstance().level == null || state.isInvisible || !(Minecraft.getInstance().level.getEntity(state.id) instanceof AbstractClientPlayer p)) return;
		//#elif MC >= 1.15
		//$ @Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/client/player/AbstractClientPlayer;FFFFFF)V", at = @At("HEAD"))
		//$ private void pclient$cosmetics(PoseStack pose, MultiBufferSource out, int light, AbstractClientPlayer p, float a, float b, float c, float d, float e, float f, CallbackInfo ci) {
		//$ 	if (p.isInvisible()) return;
		//#else
		//$ @Inject(method = "render(Lnet/minecraft/client/player/AbstractClientPlayer;FFFFFFF)V", at = @At("HEAD"))
		//$ private void pclient$cosmetics(AbstractClientPlayer p, float a, float b, float c, float d, float e, float f, float scale, CallbackInfo ci) {
		//$ 	if (p.isInvisible()) return;
		//#endif
			HumanoidModel<?> model = (HumanoidModel<?>) ((RenderLayer<?, ?>) (Object) this).getParentModel();
			boolean elytra = p.getItemBySlot(EquipmentSlot.CHEST).getItem() == Items.ELYTRA;
			//#if MC >= 1.15
			boolean sneaking = p.isCrouching();
			//#else
			//$ boolean sneaking = p.isVisuallySneaking();
			//#endif
			Cosmetics.draw(p.getUUID(), elytra, p.isFallFlying(), sneaking, p.isSprinting(), p.getX() - p.xo, p.getZ() - p.zo, (part, texture, vertices, glow) -> {
				Identifier id = ((Textures121.Tex) texture).id();
				//#if MC >= 1.15
				int shade = glow ? 0xF000F0 : light;
				pose.pushPose();
				// Eğilen oyuncu 0,125 blok aşağıda çizilir; aura yere gömülmesin.
				if (!part.equals("root")) pclient$part(model, part).translateAndRotate(pose);
				else if (sneaking) pose.translate(0, -0.134, 0);
				//#if MC >= 1.21.11
				RenderType type = RenderTypes.entityTranslucent(id);
				//#else
				//$ RenderType type = RenderType.entityTranslucent(id);
				//#endif
				//#if MC >= 1.21.9
				out.submitCustomGeometry(pose, type, (entry, buffer) -> Quads121.emit(entry, buffer, vertices, shade));
				//#else
				//$ Quads121.emit(pose.last(), out.getBuffer(type), vertices, shade);
				//#endif
				pose.popPose();
				//#else
				//$ PoseStack.GL.pushPose();
				//$ // Bu sürümlerde eğilme, katmanların her birinde ayrıca uygulanır.
				//$ boolean root = part.equals("root");
				//$ if (sneaking) PoseStack.GL.translate(0, root ? -0.134 : 0.2, 0);
				//$ if (!root) pclient$part(model, part).translateTo(0.0625f);
				//$ Quads121.emit(id, vertices, glow ? 0xF000F0 : p.getLightColor(), glow);
				//$ if (glow) Quads121.light(p.getLightColor());
				//$ PoseStack.GL.popPose();
				//#endif
			});
			//#if MC < 1.21.2
			//$ // Bu sürümlerde pelerin gövdeden bağımsız çizilir: emote sırasında gövdeyle birlikte taşınır.
			//$ pclient$carried = Emotes.playing(p.getUUID());
			//$ if (!pclient$carried) return;
			//#if MC >= 1.15
			//$ pose.pushPose();
			//$ model.body.translateAndRotate(pose);
			//#else
			//$ PoseStack.GL.pushPose();
			//$ model.body.translateTo(0.0625f);
			//#endif
			//#endif
		}

		//#if MC < 1.21.2
		//$ @Unique private boolean pclient$carried;
		//$
		//#if MC >= 1.15
		//$ @Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/client/player/AbstractClientPlayer;FFFFFF)V", at = @At("RETURN"))
		//$ private void pclient$putDown(PoseStack pose, MultiBufferSource out, int light, AbstractClientPlayer p, float a, float b, float c, float d, float e, float f, CallbackInfo ci) {
		//$ 	if (pclient$carried) pose.popPose();
		//#else
		//$ @Inject(method = "render(Lnet/minecraft/client/player/AbstractClientPlayer;FFFFFFF)V", at = @At("RETURN"))
		//$ private void pclient$putDown(AbstractClientPlayer p, float a, float b, float c, float d, float e, float f, float scale, CallbackInfo ci) {
		//$ 	if (pclient$carried) PoseStack.GL.popPose();
		//#endif
		//$ 	pclient$carried = false;
		//$ }
		//#endif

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
	}

	/**
	 * Kozmetik pelerin, oyuncunun Minecraft pelerininin yerine geçer. Oyun, elytra dokusu olmayan oyuncuda elytrayı
	 * pelerin dokusundan çizer; kozmetik dokularda o bölge boştur, bu yüzden elytra eskiden neyle çiziliyorsa o verilir.
	 */
	@Mixin(AbstractClientPlayer.class)
	public abstract static class Skin {
		//#if MC >= 1.21.2
		@Unique private static final Identifier PCLIENT$ELYTRA = Mc.id("minecraft", "textures/entity/equipment/wings/elytra.png");
		//#else
		//$ @Unique private static final Identifier PCLIENT$ELYTRA = Mc.id("minecraft", "textures/entity/elytra.png");
		//#endif

		@Unique
		private Identifier pclient$cape() {
			Texture cape = Cosmetics.cape(((AbstractClientPlayer) (Object) this).getUUID());
			return cape == null ? null : ((Textures121.Tex) cape).id();
		}

		//#if MC >= 1.20.2
		@Inject(method = "getSkin", at = @At("RETURN"), cancellable = true)
		private void pclient$skin(CallbackInfoReturnable<PlayerSkin> cir) {
			Identifier cape = pclient$cape();
			if (cape == null) return;
			PlayerSkin s = cir.getReturnValue();
			//#if MC >= 1.21.9
			ClientAsset.Texture elytra = s.elytra() != null ? s.elytra() : s.cape() != null ? s.cape() : new ClientAsset.ResourceTexture(PCLIENT$ELYTRA, PCLIENT$ELYTRA);
			cir.setReturnValue(new PlayerSkin(s.body(), new ClientAsset.ResourceTexture(cape, cape), elytra, s.model(), s.secure()));
			//#else
			//$ Identifier elytra = s.elytraTexture() != null ? s.elytraTexture() : s.capeTexture() != null ? s.capeTexture() : PCLIENT$ELYTRA;
			//$ cir.setReturnValue(new PlayerSkin(s.texture(), s.textureUrl(), cape, elytra, s.model(), s.secure()));
			//#endif
		}
		//#else
		//$ @org.spongepowered.asm.mixin.Shadow
		//$ protected abstract net.minecraft.client.multiplayer.PlayerInfo getPlayerInfo();
		//$
		//$ @Inject(method = "getCloakTextureLocation", at = @At("RETURN"), cancellable = true)
		//$ private void pclient$cloak(CallbackInfoReturnable<Identifier> cir) {
		//$ 	Identifier cape = pclient$cape();
		//$ 	if (cape != null) cir.setReturnValue(cape);
		//$ }
		//$
		//$ @Inject(method = "getElytraTextureLocation", at = @At("RETURN"), cancellable = true)
		//$ private void pclient$elytra(CallbackInfoReturnable<Identifier> cir) {
		//$ 	if (cir.getReturnValue() != null || pclient$cape() == null) return;
		//$ 	Identifier own = getPlayerInfo() == null ? null : getPlayerInfo().getCapeLocation();
		//$ 	cir.setReturnValue(own != null ? own : PCLIENT$ELYTRA);
		//$ }
		//#endif
	}
}
