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
		//#elif MC >= 1.15
		//$ @Inject(method = "render", at = @At("HEAD"), cancellable = true)
		//$ private void pclient$limit(BlockEntity blockEntity, float partialTick, PoseStack pose, net.minecraft.client.renderer.MultiBufferSource buffers, CallbackInfo ci) {
		//$ 	if (skip(blockEntity)) ci.cancel();
		//$ }
		//#else
		//$ // 1.15 öncesi giriş noktası render(varlık, kısmi kare, kırılma aşaması).
		//$ @Inject(method = "render(Lnet/minecraft/world/level/block/entity/BlockEntity;FI)V", at = @At("HEAD"), cancellable = true)
		//$ private void pclient$limit(BlockEntity blockEntity, float partialTick, int destroyStage, CallbackInfo ci) {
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
		//#elif MC >= 1.16
		//$ private void pclient$ping(com.mojang.blaze3d.vertex.PoseStack pose, int width, int x, int y, PlayerInfo info, CallbackInfo ci) {
		//$ 	GuiGraphics g = GuiGraphics.of(pose);
		//#else
		//$ private void pclient$ping(int width, int x, int y, PlayerInfo info, CallbackInfo ci) {
		//$ 	GuiGraphics g = GuiGraphics.of(com.patron.pclient.legacy.PoseStack.GL);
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
		//#elif MC >= 1.16
		//$ // 1.21.2 öncesi etiket metni doğrudan renderNameTag'e verilir.
		//$ @ModifyVariable(method = "renderNameTag", at = @At("HEAD"), argsOnly = true, ordinal = 0)
		//$ private net.minecraft.network.chat.Component pclient$badge(net.minecraft.network.chat.Component name, Entity entity) {
		//$ 	return com.patron.pclient.modules.PClientBadge.nameTag(entity, name);
		//$ }
		//#else
		//$ // 1.16 öncesi etiket metni renk kodlu düz metindir.
		//$ @ModifyVariable(method = "renderNameTag", at = @At("HEAD"), argsOnly = true, ordinal = 0)
		//$ private String pclient$badge(String name, Entity entity) {
		//$ 	return com.patron.pclient.modules.PClientBadge.nameTag(entity, new net.minecraft.network.chat.TextComponent(name)).getColoredString();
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
		// Kenar rengi parametresi 1.21.2'de geldi; öncesinde çizgi renderShape'e sabit siyah verilir.
		//#if MC >= 1.21.2
		@ModifyVariable(method = "renderHitOutline", at = @At("HEAD"), argsOnly = true, ordinal = 0)
		private int pclient$color(int color) { return InterfaceModules.BlockOutline.color(color); }
		//#else
		//#if MC >= 1.15
		//$ @org.spongepowered.asm.mixin.injection.ModifyArgs(method = "renderHitOutline", at = @At(value = "INVOKE",
		//$ 	target = "Lnet/minecraft/client/renderer/LevelRenderer;renderShape(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;Lnet/minecraft/world/phys/shapes/VoxelShape;DDDFFFF)V"))
		//$ private void pclient$color(org.spongepowered.asm.mixin.injection.invoke.arg.Args args) {
		//$ 	int first = 6;
		//#else
		//$ @org.spongepowered.asm.mixin.injection.ModifyArgs(method = "renderHitOutline", at = @At(value = "INVOKE",
		//$ 	target = "Lnet/minecraft/client/renderer/LevelRenderer;renderShape(Lnet/minecraft/world/phys/shapes/VoxelShape;DDDFFFF)V"))
		//$ private void pclient$color(org.spongepowered.asm.mixin.injection.invoke.arg.Args args) {
		//$ 	int first = 4;
		//#endif
		//$ 	if (!InterfaceModules.BlockOutline.active()) return;
		//$ 	int c = InterfaceModules.BlockOutline.color(0);
		//$ 	args.set(first, (c >> 16 & 255) / 255f);
		//$ 	args.set(first + 1, (c >> 8 & 255) / 255f);
		//$ 	args.set(first + 2, (c & 255) / 255f);
		//$ 	args.set(first + 3, (c >>> 24) / 255f);
		//$ }
		//#endif

		// Çizgi kalınlığı parametresi 1.21.9'da geldi. Öncesinde kalınlık bütün çizgilerde ortak: çerçeve tek başına bir
		// partide çizilir, kalınlık yalnızca o parti boyunca değişir (LineWidth); hitbox gibi diğer çizgiler etkilenmez.
		//#if MC >= 1.21.9
		@ModifyVariable(method = "renderHitOutline", at = @At("HEAD"), argsOnly = true, ordinal = 0)
		private float pclient$width(float width) { return InterfaceModules.BlockOutline.width(width); }
		//#elif MC >= 1.15
		//$ @ModifyVariable(method = "renderHitOutline", at = @At("HEAD"), argsOnly = true, ordinal = 0)
		//$ private com.mojang.blaze3d.vertex.VertexConsumer pclient$ownBatch(com.mojang.blaze3d.vertex.VertexConsumer lines) {
		//$ 	if (!InterfaceModules.BlockOutline.active()) return lines;
		//$ 	var buffers = net.minecraft.client.Minecraft.getInstance().renderBuffers().bufferSource();
		//$ 	buffers.endBatch(net.minecraft.client.renderer.RenderType.lines());
		//$ 	return buffers.getBuffer(net.minecraft.client.renderer.RenderType.lines());
		//$ }
		//$
		//$ @Inject(method = "renderHitOutline", at = @At("RETURN"))
		//$ private void pclient$drawOwnBatch(CallbackInfo ci) {
		//$ 	if (!InterfaceModules.BlockOutline.active()) return;
		//$ 	InterfaceModules.BlockOutline.drawing = true;
		//$ 	try {
		//$ 		net.minecraft.client.Minecraft.getInstance().renderBuffers().bufferSource().endBatch(net.minecraft.client.renderer.RenderType.lines());
		//$ 	} finally {
		//$ 		InterfaceModules.BlockOutline.drawing = false;
		//$ 	}
		//$ }
		//#else
		//$ @org.spongepowered.asm.mixin.injection.ModifyArg(method = "renderHitOutline", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/platform/GlStateManager;lineWidth(F)V"))
		//$ private float pclient$width(float width) { return InterfaceModules.BlockOutline.width(width); }
		//#endif
	}

	//#if MC >= 1.15 && MC < 1.21.9
	//$ /** Blok çerçevesi çizilirken çizgi kalınlığı. */
	//$ @Mixin(com.mojang.blaze3d.systems.RenderSystem.class)
	//$ public abstract static class LineWidth {
	//$ 	@ModifyVariable(method = "lineWidth", at = @At("HEAD"), argsOnly = true, ordinal = 0)
	//$ 	private static float pclient$width(float width) {
	//$ 		return InterfaceModules.BlockOutline.drawing ? InterfaceModules.BlockOutline.width(width) : width;
	//$ 	}
	//$ }
	//#endif

	//#if MC < 1.15
	//$ /** 1.15 öncesi hasar rengi GL tamponuna kırmızı, yeşil, mavi, saydamlık sırasıyla yazılır (ilk dört put). */
	//$ @Mixin(LivingEntityRenderer.class)
	//$ public abstract static class HitTint {
	//$ 	@org.spongepowered.asm.mixin.injection.ModifyArg(method = "setupOverlayColor(Lnet/minecraft/world/entity/LivingEntity;FZ)Z",
	//$ 		at = @At(value = "INVOKE", target = "Ljava/nio/FloatBuffer;put(F)Ljava/nio/FloatBuffer;", ordinal = 0, remap = false))
	//$ 	private float pclient$red(float v) { return InterfaceModules.HitColor.channel(v, 16); }
	//$
	//$ 	@org.spongepowered.asm.mixin.injection.ModifyArg(method = "setupOverlayColor(Lnet/minecraft/world/entity/LivingEntity;FZ)Z",
	//$ 		at = @At(value = "INVOKE", target = "Ljava/nio/FloatBuffer;put(F)Ljava/nio/FloatBuffer;", ordinal = 1, remap = false))
	//$ 	private float pclient$green(float v) { return InterfaceModules.HitColor.channel(v, 8); }
	//$
	//$ 	@org.spongepowered.asm.mixin.injection.ModifyArg(method = "setupOverlayColor(Lnet/minecraft/world/entity/LivingEntity;FZ)Z",
	//$ 		at = @At(value = "INVOKE", target = "Ljava/nio/FloatBuffer;put(F)Ljava/nio/FloatBuffer;", ordinal = 2, remap = false))
	//$ 	private float pclient$blue(float v) { return InterfaceModules.HitColor.channel(v, 0); }
	//$ }
	//#endif

	@Mixin(ItemInHandRenderer.class)
	public abstract static class Hands {
		@Unique private boolean pclient$pushed;

		//#if MC >= 1.21.9
		@Inject(method = "renderHandsWithItems", at = @At("HEAD"))
		private void pclient$begin(float partialTick, PoseStack pose, SubmitNodeCollector collector, LocalPlayer player, int light, CallbackInfo ci) {
		//#elif MC >= 1.15
		//$ @Inject(method = "renderHandsWithItems", at = @At("HEAD"))
		//$ private void pclient$begin(float partialTick, PoseStack pose, net.minecraft.client.renderer.MultiBufferSource.BufferSource buffers, LocalPlayer player, int light, CallbackInfo ci) {
		//#else
		//$ // 1.15 öncesi el çizimi render(kısmi kare) içinde, dönüşüm GL yığınında.
		//$ @Inject(method = "render(F)V", at = @At("HEAD"))
		//$ private void pclient$begin(float partialTick, CallbackInfo ci) {
		//$ 	PoseStack pose = PoseStack.GL;
		//#endif
			pclient$pushed = InterfaceModules.HandView.begin(pose);
		}

		//#if MC >= 1.21.9
		@Inject(method = "renderHandsWithItems", at = @At("RETURN"))
		private void pclient$end(float partialTick, PoseStack pose, SubmitNodeCollector collector, LocalPlayer player, int light, CallbackInfo ci) {
		//#elif MC >= 1.15
		//$ @Inject(method = "renderHandsWithItems", at = @At("RETURN"))
		//$ private void pclient$end(float partialTick, PoseStack pose, net.minecraft.client.renderer.MultiBufferSource.BufferSource buffers, LocalPlayer player, int light, CallbackInfo ci) {
		//#else
		//$ @Inject(method = "render(F)V", at = @At("RETURN"))
		//$ private void pclient$end(float partialTick, CallbackInfo ci) {
		//$ 	PoseStack pose = PoseStack.GL;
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
