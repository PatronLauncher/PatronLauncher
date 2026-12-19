package com.patron.pclient.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
//#if MC >= 1.15 && MC < 1.21.2
//$ import com.llamalad7.mixinextras.sugar.Local;
//#endif
import com.patron.pclient.cosmetics.Pets;
import com.patron.pclient.fabric.Quads121;
import com.patron.pclient.fabric.Textures121;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LevelRenderer;
//#if MC >= 1.21.9
import net.minecraft.client.renderer.SubmitNodeCollector;
//#elif MC >= 1.15
//$ import net.minecraft.client.renderer.MultiBufferSource;
//#endif
//#if MC >= 1.21.11
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
//#elif MC >= 1.15
//$ import net.minecraft.client.renderer.RenderType;
//#endif
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Oyuncuların petleri varlıkların hemen ardından dünyaya çizilir: birinci kişide de görünürler ve oyuncunun duruşuna katılmazlar. */
@Mixin(LevelRenderer.class)
public abstract class PetMixin {
	//#if MC >= 1.21.9
	@Inject(method = "submitEntities", at = @At("TAIL"))
	private void pclient$pets(PoseStack pose, net.minecraft.client.renderer.state.LevelRenderState state, SubmitNodeCollector out, CallbackInfo ci) {
		pclient$draw(pose, out, state.cameraRenderState.pos, Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true));
	}
	//#elif MC >= 1.21.2
	//$ @Inject(method = "renderEntities", at = @At("TAIL"))
	//$ private void pclient$pets(PoseStack pose, MultiBufferSource.BufferSource out, net.minecraft.client.Camera camera, net.minecraft.client.DeltaTracker delta, java.util.List<?> entities, CallbackInfo ci) {
	//$ 	pclient$draw(pose, out, camera.getPosition(), delta.getGameTimeDeltaPartialTick(true));
	//$ }
	//#elif MC >= 1.21
	//$ /** Bu sürümde kameranın dönüşü çizim matrisindedir; poz boş başlar. */
	//$ @Inject(method = "renderLevel", at = @At(value = "CONSTANT", args = "stringValue=blockentities"))
	//$ private void pclient$pets(CallbackInfo ci, @Local(argsOnly = true) net.minecraft.client.DeltaTracker delta) {
	//$ 	pclient$draw(new PoseStack(), Minecraft.getInstance().renderBuffers().bufferSource(), Minecraft.getInstance().gameRenderer.getMainCamera().getPosition(), delta.getGameTimeDeltaPartialTick(true));
	//$ }
	//#elif MC >= 1.15
	//$ @Inject(method = "renderLevel", at = @At(value = "CONSTANT", args = "stringValue=blockentities"))
	//$ private void pclient$pets(CallbackInfo ci, @Local(argsOnly = true) PoseStack pose, @Local(argsOnly = true) float partial) {
	//$ 	pclient$draw(pose, Minecraft.getInstance().renderBuffers().bufferSource(), Minecraft.getInstance().gameRenderer.getMainCamera().getPosition(), partial);
	//$ }
	//#else
	//$ /** Işık haritası kapanmadan önce. */
	//$ @Inject(method = "renderEntities", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;turnOffLightLayer()V"))
	//$ private void pclient$pets(net.minecraft.client.Camera camera, net.minecraft.client.renderer.culling.Culler culler, float partial, CallbackInfo ci) { pclient$draw(camera.getPosition(), partial); }
	//#endif

	/** pose yalnızca kameranın dönüşünü taşır; camera: kameranın yeri; partial: son iki tik arasındaki yer (0–1). */
	//#if MC >= 1.21.9
	@Unique private static void pclient$draw(PoseStack pose, SubmitNodeCollector out, Vec3 camera, float partial) {
	//#elif MC >= 1.15
	//$ @Unique private static void pclient$draw(PoseStack pose, MultiBufferSource.BufferSource out, Vec3 camera, float partial) {
	//#else
	//$ @Unique private static void pclient$draw(Vec3 camera, float partial) {
	//#endif
		if (Minecraft.getInstance().level == null) return;
		Level level = Minecraft.getInstance().level;
		for (AbstractClientPlayer p : Minecraft.getInstance().level.players()) {
			if (p.isInvisible() || p.isSpectator() || !p.isAlive() || p.distanceToSqr(camera) > Pets.RANGE * Pets.RANGE) continue;
			//#if MC >= 1.15
			boolean sneaking = p.isCrouching();
			//#else
			//$ boolean sneaking = p.isVisuallySneaking();
			//#endif
			Pets.draw(p.getUUID(), Mth.lerp(partial, p.xOld, p.getX()), Mth.lerp(partial, p.yOld, p.getY()), Mth.lerp(partial, p.zOld, p.getZ()), Mth.rotLerp(partial, p.yBodyRotO, p.yBodyRot), sneaking,
				(x, y, z, fluid) -> pclient$top(level, new BlockPos(x, y, z), fluid), (x, y, z, texture, v, glow) -> {
					Identifier id = ((Textures121.Tex) texture).id();
					BlockPos at = new BlockPos(Mth.floor(x), Mth.floor(y + 0.4), Mth.floor(z));
					//#if MC >= 1.15
					int light = glow ? 0xF000F0 : LevelRenderer.getLightColor(level, at);
					pose.pushPose();
					pose.translate(x - camera.x, y - camera.y, z - camera.z);
					//#if MC >= 1.21.11
					RenderType type = RenderTypes.entityTranslucent(id);
					//#else
					//$ RenderType type = RenderType.entityTranslucent(id);
					//#endif
					//#if MC >= 1.21.9
					out.submitCustomGeometry(pose, type, (entry, buffer) -> Quads121.emit(entry, buffer, v, light));
					//#else
					//$ Quads121.emit(pose.last(), out.getBuffer(type), v, light);
					//$ out.endBatch(type);
					//#endif
					pose.popPose();
					//#else
					//$ PoseStack.GL.pushPose();
					//$ PoseStack.GL.translate(x - camera.x, y - camera.y, z - camera.z);
					//$ com.mojang.blaze3d.platform.GlStateManager.disableCull();
					//$ com.mojang.blaze3d.platform.GlStateManager.enableLighting();
					//$ Quads121.emit(id, v, glow ? 0xF000F0 : level.getLightColor(at, 0), glow);
					//$ com.mojang.blaze3d.platform.GlStateManager.enableCull();
					//$ PoseStack.GL.popPose();
					//#endif
				});
		}
	}

	@Unique
	private static double pclient$top(Level level, BlockPos at, boolean fluid) {
		if (fluid) {
			FluidState in = level.getFluidState(at);
			return in.isEmpty() ? Double.NaN : at.getY() + in.getHeight(level, at);
		}
		VoxelShape shape = level.getBlockState(at).getCollisionShape(level, at);
		return shape.isEmpty() ? Double.NaN : at.getY() + shape.max(Direction.Axis.Y);
	}
}
