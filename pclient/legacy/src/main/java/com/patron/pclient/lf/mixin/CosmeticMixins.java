package com.patron.pclient.lf.mixin;

import com.mojang.blaze3d.platform.GLX;
import com.mojang.blaze3d.platform.GlStateManager;
import com.patron.pclient.cosmetics.Cosmetics;
import com.patron.pclient.cosmetics.Emotes;
import com.patron.pclient.lf.Textures189;
import com.patron.pclient.platform.Texture;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.render.entity.feature.CapeFeatureRenderer;
import net.minecraft.client.render.entity.model.BiPedModel;
import net.minecraft.client.render.model.ModelPart;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** PatronLauncher kozmetikleri: pelerin oyunun kendi pelerin dokusunun yerine geçer, modelli olanlar pelerin katmanında çizilir. */
public final class CosmeticMixins {
	private CosmeticMixins() {}

	/** Pelerin katmanı her oyuncu için çağrılır (pelerini olmasa da); gövde parçaları o karenin pozundadır. */
	@Mixin(CapeFeatureRenderer.class)
	public abstract static class Layer {
		@Shadow @Final private PlayerEntityRenderer playerRenderer;

		@Inject(method = "render(Lnet/minecraft/client/network/AbstractClientPlayerEntity;FFFFFFF)V", at = @At("HEAD"))
		private void pclient$cosmetics(AbstractClientPlayerEntity player, float a, float b, float tickDelta, float d, float e, float f, float scale, CallbackInfo ci) {
			if (player.isInvisible()) return;
			BiPedModel model = playerRenderer.getModel();
			//#if MC >= 1.9
			//$ boolean elytra = player.getStack(net.minecraft.entity.EquipmentSlot.CHEST).getItem() == net.minecraft.item.Items.ELYTRA, gliding = player.method_13055();
			//#else
			boolean elytra = false, gliding = false;
			//#endif
			Cosmetics.draw(player.getUuid(), elytra, gliding, player.isSneaking(), player.isSprinting(), player.x - player.prevX, player.z - player.prevZ,
				(part, texture, vertices, glow) -> {
					GlStateManager.pushMatrix();
					// Bu sürümlerde eğilme, katmanların her birinde ayrıca uygulanır.
					boolean root = part.equals("root");
					//#if MC >= 1.9
					//$ boolean lowered = true;
					//#else
					boolean lowered = !(player instanceof net.minecraft.entity.player.ClientPlayerEntity);
					//#endif
					// Eğilen oyuncu (1.8'de kendisi hariç) 0,125 blok aşağıda çizilir; aura yere gömülmesin.
					if (player.isSneaking()) GlStateManager.translate(0f, root ? lowered ? -0.134f : 0f : 0.2f, 0f);
					if (!root) pclient$part(model, part).preRender(0.0625f);
					pclient$emit(player, tickDelta, ((Textures189.Tex) texture).id(), vertices, glow);
					GlStateManager.popMatrix();
				});
			// Pelerin gövdeden bağımsız çizilir: emote sırasında gövdeyle birlikte taşınır.
			pclient$carried = Emotes.playing(player.getUuid());
			if (!pclient$carried) return;
			GlStateManager.pushMatrix();
			model.body.preRender(0.0625f);
		}

		@Unique private boolean pclient$carried;

		@Inject(method = "render(Lnet/minecraft/client/network/AbstractClientPlayerEntity;FFFFFFF)V", at = @At("RETURN"))
		private void pclient$putDown(AbstractClientPlayerEntity player, float a, float b, float tickDelta, float d, float e, float f, float scale, CallbackInfo ci) {
			if (pclient$carried) GlStateManager.popMatrix();
			pclient$carried = false;
		}

		@Unique
		private static ModelPart pclient$part(BiPedModel model, String part) {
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
		private static void pclient$emit(AbstractClientPlayerEntity player, float tickDelta, Identifier id, float[] v, boolean glow) {
			MinecraftClient.getInstance().getTextureManager().bindTexture(id);
			GlStateManager.color(1f, 1f, 1f, 1f);
			GlStateManager.enableBlend();
			GlStateManager.blendFunc(770, 771);
			if (glow) {
				GlStateManager.disableLighting();
				GLX.gl13MultiTexCoord2f(GLX.lightmapTextureUnit, 240f, 240f);
			}
			BufferBuilder out = Tessellator.getInstance().getBuffer();
			out.begin(7, VertexFormats.POSITION_TEXTURE_NORMAL);
			for (int i = 0; i < v.length; i += Cosmetics.STRIDE) {
				out.vertex(v[i], v[i + 1], v[i + 2]).texture(v[i + 3], v[i + 4]).normal(0f, 0f, 0f).next();
				// Oyunun normal() yöntemi değeri önce tam sayıya çevirir: eğik yüzler ışıksız kalır. putNormal doğru çevirir
				// ve son dörtgenin dört köşesine birden yazar.
				if ((i / Cosmetics.STRIDE & 3) == 3) out.putNormal(v[i + 5], v[i + 6], v[i + 7]);
			}
			Tessellator.getInstance().draw();
			if (glow) {
				//#if MC >= 1.9
				//$ int light = player.getLightmapCoordinates();
				//#else
				int light = player.getLightmapCoordinates(tickDelta);
				//#endif
				GLX.gl13MultiTexCoord2f(GLX.lightmapTextureUnit, light % 65536, light / 65536);
				GlStateManager.enableLighting();
			}
			GlStateManager.disableBlend();
		}
	}

	/** Kozmetik pelerin, oyuncunun Minecraft pelerininin yerine geçer. Bu sürümlerin eşlemesinde pelerini getSkinId() verir (adı yanıltıcıdır). */
	@Mixin(AbstractClientPlayerEntity.class)
	public abstract static class Skin {
		@Unique
		private Identifier pclient$cape() {
			Texture cape = Cosmetics.cape(((AbstractClientPlayerEntity) (Object) this).getUuid());
			return cape == null ? null : ((Textures189.Tex) cape).id();
		}

		@Inject(method = "getSkinId()Lnet/minecraft/util/Identifier;", at = @At("RETURN"), cancellable = true)
		private void pclient$cloak(CallbackInfoReturnable<Identifier> cir) {
			Identifier cape = pclient$cape();
			if (cape != null) cir.setReturnValue(cape);
		}

		//#if MC >= 1.9
		//$ @Shadow protected abstract net.minecraft.client.network.PlayerListEntry getPlayerListEntry();
		//$
		//$ /** Oyun, elytra dokusu olmayan oyuncuda elytrayı pelerin dokusundan çizer; kozmetik dokularda o bölge boştur. */
		//$ @Inject(method = "method_12264", at = @At("RETURN"), cancellable = true)
		//$ private void pclient$elytra(CallbackInfoReturnable<Identifier> cir) {
		//$ 	if (cir.getReturnValue() != null || pclient$cape() == null) return;
		//$ 	Identifier own = getPlayerListEntry() == null ? null : getPlayerListEntry().getElytraTexture();
		//$ 	cir.setReturnValue(own != null ? own : new Identifier("textures/entity/elytra.png"));
		//$ }
		//#endif
	}
}
