package com.patron.pclient.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.patron.pclient.modules.InterfaceModules;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastManager;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.player.LocalPlayer;
//#if MC >= 26.3
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
//#else
//$ import net.minecraft.client.renderer.ItemInHandRenderer;
//#endif
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.state.level.BlockOutlineRenderState;
//#if MC >= 26.3
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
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
		//#if MC >= 26.3
		private void pclient$limit(Entity entity, Frustum frustum, double camX, double camY, double camZ, float partialTick, CallbackInfoReturnable<Boolean> cir) {
		//#else
		//$ private void pclient$limit(Entity entity, Frustum frustum, double camX, double camY, double camZ, CallbackInfoReturnable<Boolean> cir) {
		//#endif
			if (com.patron.pclient.platform.Hooks.fpsBoost() && com.patron.pclient.platform.Hooks.skipEntity(entity instanceof net.minecraft.world.entity.player.Player,
				entity instanceof net.minecraft.world.entity.decoration.ArmorStand, entity.distanceToSqr(camX, camY, camZ))) cir.setReturnValue(false);
		}
	}

	@Mixin(BlockEntityRenderDispatcher.class)
	public abstract static class BlockEntities {
		@Inject(method = "tryExtractRenderState", at = @At("HEAD"), cancellable = true)
		//#if MC >= 26.2
		private void pclient$limit(BlockEntity blockEntity, float partialTick, ModelFeatureRenderer.CrumblingOverlay overlay, boolean flag, CallbackInfoReturnable<Object> cir) {
		//#else
		//$ private void pclient$limit(BlockEntity blockEntity, float partialTick, ModelFeatureRenderer.CrumblingOverlay overlay, CallbackInfoReturnable<Object> cir) {
		//#endif
			if (com.patron.pclient.platform.Hooks.fpsBoost() && com.patron.pclient.platform.Hooks.skipBlockEntity(blockEntity instanceof net.minecraft.world.level.block.entity.BeaconBlockEntity,
				blockEntity.getBlockPos().getX(), blockEntity.getBlockPos().getY(), blockEntity.getBlockPos().getZ())) cir.setReturnValue(null);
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
		@Inject(method = "extractPingIcon", at = @At("HEAD"), cancellable = true)
		private void pclient$ping(GuiGraphicsExtractor g, int width, int x, int y, PlayerInfo info, CallbackInfo ci) {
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
		@Inject(method = "getNameTag(Lnet/minecraft/world/entity/Entity;)Lnet/minecraft/network/chat/Component;", at = @At("RETURN"), cancellable = true)
		private void pclient$badge(Entity entity, CallbackInfoReturnable<net.minecraft.network.chat.Component> cir) {
			cir.setReturnValue(com.patron.pclient.modules.PClientBadge.nameTag(entity, cir.getReturnValue()));
		}
	}

	@Mixin(LivingEntityRenderer.class)
	public abstract static class Names {
		@Inject(method = "shouldShowName(Lnet/minecraft/world/entity/LivingEntity;D)Z", at = @At("HEAD"), cancellable = true)
		private void pclient$ownName(LivingEntity entity, double distanceSq, CallbackInfoReturnable<Boolean> cir) {
			if (InterfaceModules.OwnName.shows(entity)) cir.setReturnValue(true);
		}
	}

	@Mixin(LevelRenderer.class)
	public abstract static class Outline {
		//#if MC >= 26.2
		@ModifyVariable(method = "submitHitOutline", at = @At("HEAD"), argsOnly = true, ordinal = 0)
		//#else
		//$ @ModifyVariable(method = "renderHitOutline", at = @At("HEAD"), argsOnly = true, ordinal = 0)
		//#endif
		private int pclient$color(int color) { return InterfaceModules.BlockOutline.color(color); }

		//#if MC >= 26.2
		@ModifyVariable(method = "submitHitOutline", at = @At("HEAD"), argsOnly = true, ordinal = 0)
		//#else
		//$ @ModifyVariable(method = "renderHitOutline", at = @At("HEAD"), argsOnly = true, ordinal = 0)
		//#endif
		private float pclient$width(float width) { return InterfaceModules.BlockOutline.width(width); }
	}

	//#if MC >= 26.3
	@Mixin(FirstPersonHandsAndItemsRenderer.class)
	//#else
	//$ @Mixin(ItemInHandRenderer.class)
	//#endif
	public abstract static class Hands {
		@Unique private boolean pclient$pushed;

		//#if MC >= 26.2
		@Inject(method = "submitHandsWithItems", at = @At("HEAD"))
		//#else
		//$ @Inject(method = "renderHandsWithItems", at = @At("HEAD"))
		//#endif
		//#if MC >= 26.3
		private void pclient$begin(float partialTick, PoseStack pose, SubmitNodeCollector collector, PlayerRenderState player, FirstPersonHandsAndItemsRenderState state, CallbackInfo ci) {
		//#else
		//$ private void pclient$begin(float partialTick, PoseStack pose, SubmitNodeCollector collector, LocalPlayer player, int light, CallbackInfo ci) {
		//#endif
			pclient$pushed = InterfaceModules.HandView.begin(pose);
		}

		//#if MC >= 26.2
		@Inject(method = "submitHandsWithItems", at = @At("RETURN"))
		//#else
		//$ @Inject(method = "renderHandsWithItems", at = @At("RETURN"))
		//#endif
		//#if MC >= 26.3
		private void pclient$end(float partialTick, PoseStack pose, SubmitNodeCollector collector, PlayerRenderState player, FirstPersonHandsAndItemsRenderState state, CallbackInfo ci) {
		//#else
		//$ private void pclient$end(float partialTick, PoseStack pose, SubmitNodeCollector collector, LocalPlayer player, int light, CallbackInfo ci) {
		//#endif
			if (pclient$pushed) pose.popPose();
			pclient$pushed = false;
		}
	}

	//#if MC >= 26.3
	@Mixin(LocalPlayer.class)
	//#else
	//$ @Mixin(net.minecraft.client.renderer.GameRenderer.class)
	//#endif
	public abstract static class Totem {
		@Inject(method = "displayItemActivation", at = @At("HEAD"), cancellable = true)
		private void pclient$hide(ItemStack item, CallbackInfo ci) {
			if (InterfaceModules.ScreenEffects.hideTotem()) ci.cancel();
		}
	}
}
