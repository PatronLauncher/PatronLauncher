package com.patron.pclient.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.patron.pclient.modules.InterfaceModules;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastManager;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
//#if MC >= 1.21.9
import net.minecraft.client.renderer.SubmitNodeCollector;
//#endif
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
//#if MC >= 1.21.9
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
//#endif
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Küçük bağlantı noktaları tek yerde; her biri modül kapalıyken hemen çıkar. */
public final class RenderLimitMixins {
	private RenderLimitMixins() {}

	@Mixin(EntityRenderer.class)
	public abstract static class Entities {
		@Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
		private void pclient$limit(Entity entity, Frustum frustum, double camX, double camY, double camZ, CallbackInfoReturnable<Boolean> cir) {
			if (com.patron.pclient.platform.Hooks.fpsBoost() && com.patron.pclient.platform.Hooks.skipEntity(entity instanceof net.minecraft.world.entity.player.Player,
				entity instanceof net.minecraft.world.entity.decoration.ArmorStand, entity.distanceToSqr(camX, camY, camZ))) cir.setReturnValue(false);
		}
	}

	@Mixin(BlockEntityRenderDispatcher.class)
	public abstract static class BlockEntities {
		//#if MC >= 1.21.9
		@Inject(method = "tryExtractRenderState", at = @At("HEAD"), cancellable = true)
		private void pclient$limit(BlockEntity blockEntity, float partialTick, ModelFeatureRenderer.CrumblingOverlay overlay, CallbackInfoReturnable<Object> cir) {
			if (skip(blockEntity)) cir.setReturnValue(null);
		}
		//#else
		//$ @Inject(method = "render", at = @At("HEAD"), cancellable = true)
		//$ private void pclient$limit(BlockEntity blockEntity, float partialTick, PoseStack pose, net.minecraft.client.renderer.MultiBufferSource buffers, CallbackInfo ci) {
		//$ 	if (skip(blockEntity)) ci.cancel();
		//$ }
		//#endif

		@Unique
		private static boolean skip(BlockEntity blockEntity) {
			return com.patron.pclient.platform.Hooks.fpsBoost() && com.patron.pclient.platform.Hooks.skipBlockEntity(blockEntity instanceof net.minecraft.world.level.block.entity.BeaconBlockEntity,
				blockEntity.getBlockPos().getX(), blockEntity.getBlockPos().getY(), blockEntity.getBlockPos().getZ());
		}
	}

	@Mixin(ParticleEngine.class)
	public abstract static class Particles {
		@Inject(method = "add", at = @At("HEAD"), cancellable = true)
		private void pclient$limit(Particle particle, CallbackInfo ci) {
			if (com.patron.pclient.platform.Hooks.dropParticle()) ci.cancel();
		}
	}

	@Mixin(ToastManager.class)
	public abstract static class Toasts {
		@Inject(method = "addToast", at = @At("HEAD"), cancellable = true)
		private void pclient$hide(Toast toast, CallbackInfo ci) {
			if (InterfaceModules.HideToasts.blocks(toast)) ci.cancel();
		}
	}

	@Mixin(PlayerTabOverlay.class)
	public abstract static class TabList {
		@Inject(method = "renderPingIcon", at = @At("HEAD"), cancellable = true)
		//#if MC >= 1.20
		private void pclient$ping(GuiGraphics g, int width, int x, int y, PlayerInfo info, CallbackInfo ci) {
		//#else
		//$ private void pclient$ping(com.mojang.blaze3d.vertex.PoseStack pose, int width, int x, int y, PlayerInfo info, CallbackInfo ci) {
		//$ 	GuiGraphics g = GuiGraphics.of(pose);
		//#endif
			if (InterfaceModules.TabPing.draw(g, width, x, y, info)) ci.cancel();
		}

		@Inject(method = "getNameForDisplay", at = @At("RETURN"), cancellable = true)
		private void pclient$badge(PlayerInfo info, CallbackInfoReturnable<net.minecraft.network.chat.Component> cir) {
			cir.setReturnValue(com.patron.pclient.modules.PClientBadge.tab(info, cir.getReturnValue()));
		}
	}

	/** Kafanın üstündeki isim etiketi: PClient kullanan oyuncuların adının önüne logo. */
	@Mixin(EntityRenderer.class)
	public abstract static class NameTag {
		//#if MC >= 1.21.2
		@Inject(method = "getNameTag(Lnet/minecraft/world/entity/Entity;)Lnet/minecraft/network/chat/Component;", at = @At("RETURN"), cancellable = true)
		private void pclient$badge(Entity entity, CallbackInfoReturnable<net.minecraft.network.chat.Component> cir) {
			cir.setReturnValue(com.patron.pclient.modules.PClientBadge.nameTag(entity, cir.getReturnValue()));
		}
		//#else
		//$ // 1.21.2 öncesi etiket metni doğrudan renderNameTag'e verilir.
		//$ @ModifyVariable(method = "renderNameTag", at = @At("HEAD"), argsOnly = true, ordinal = 0)
		//$ private net.minecraft.network.chat.Component pclient$badge(net.minecraft.network.chat.Component name, Entity entity) {
		//$ 	return com.patron.pclient.modules.PClientBadge.nameTag(entity, name);
		//$ }
		//#endif
	}

	@Mixin(LivingEntityRenderer.class)
	public abstract static class Names {
		//#if MC >= 1.21.2
		@Inject(method = "shouldShowName(Lnet/minecraft/world/entity/LivingEntity;D)Z", at = @At("HEAD"), cancellable = true)
		private void pclient$ownName(LivingEntity entity, double distanceSq, CallbackInfoReturnable<Boolean> cir) {
		//#else
		//$ @Inject(method = "shouldShowName(Lnet/minecraft/world/entity/LivingEntity;)Z", at = @At("HEAD"), cancellable = true)
		//$ private void pclient$ownName(LivingEntity entity, CallbackInfoReturnable<Boolean> cir) {
		//#endif
			if (InterfaceModules.OwnName.shows(entity)) cir.setReturnValue(true);
		}
	}

	@Mixin(LevelRenderer.class)
	public abstract static class Outline {
		// Kenar rengi parametresi 1.21.2'de geldi; öncesinde çizgi her zaman siyahtır.
		//#if MC >= 1.21.2
		@ModifyVariable(method = "renderHitOutline", at = @At("HEAD"), argsOnly = true, ordinal = 0)
		private int pclient$color(int color) { return InterfaceModules.BlockOutline.color(color); }
		//#endif

		// Çizgi kalınlığı parametresi 1.21.9'da geldi; öncesinde yalnızca renk değişir.
		//#if MC >= 1.21.9
		@ModifyVariable(method = "renderHitOutline", at = @At("HEAD"), argsOnly = true, ordinal = 0)
		private float pclient$width(float width) { return InterfaceModules.BlockOutline.width(width); }
		//#endif
	}

	@Mixin(ItemInHandRenderer.class)
	public abstract static class Hands {
		@Unique private boolean pclient$pushed;

		//#if MC >= 1.21.9
		@Inject(method = "renderHandsWithItems", at = @At("HEAD"))
		private void pclient$begin(float partialTick, PoseStack pose, SubmitNodeCollector collector, LocalPlayer player, int light, CallbackInfo ci) {
		//#else
		//$ @Inject(method = "renderHandsWithItems", at = @At("HEAD"))
		//$ private void pclient$begin(float partialTick, PoseStack pose, net.minecraft.client.renderer.MultiBufferSource.BufferSource buffers, LocalPlayer player, int light, CallbackInfo ci) {
		//#endif
			pclient$pushed = InterfaceModules.HandView.begin(pose);
		}

		//#if MC >= 1.21.9
		@Inject(method = "renderHandsWithItems", at = @At("RETURN"))
		private void pclient$end(float partialTick, PoseStack pose, SubmitNodeCollector collector, LocalPlayer player, int light, CallbackInfo ci) {
		//#else
		//$ @Inject(method = "renderHandsWithItems", at = @At("RETURN"))
		//$ private void pclient$end(float partialTick, PoseStack pose, net.minecraft.client.renderer.MultiBufferSource.BufferSource buffers, LocalPlayer player, int light, CallbackInfo ci) {
		//#endif
			if (pclient$pushed) pose.popPose();
			pclient$pushed = false;
		}
	}

	@Mixin(GameRenderer.class)
	public abstract static class Totem {
		@Inject(method = "displayItemActivation", at = @At("HEAD"), cancellable = true)
		private void pclient$hide(ItemStack item, CallbackInfo ci) {
			if (InterfaceModules.ScreenEffects.hideTotem()) ci.cancel();
		}
	}
}
