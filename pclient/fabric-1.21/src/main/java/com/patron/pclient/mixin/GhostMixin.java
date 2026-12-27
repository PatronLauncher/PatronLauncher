package com.patron.pclient.mixin;

//#if MC >= 1.21.5
import com.patron.pclient.fabric.Ghost121;
//#else
//$ import com.patron.pclient.fabric.GhostGl;
//#endif
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Hayalet yapı (Yapı Atölyesi): katı bloklar ve varlıklardan sonra, yarı saydam arazi ve sudan önce çizilir. */
@Mixin(LevelRenderer.class)
public abstract class GhostMixin {
	//#if MC >= 1.21.11
	@org.spongepowered.asm.mixin.Shadow @org.spongepowered.asm.mixin.Final private net.minecraft.client.renderer.state.LevelRenderState levelRenderState;

	@Inject(method = "finalizeGizmoCollection", at = @At("HEAD"))
	private void pclient$ghost(CallbackInfo ci) { Ghost121.draw(levelRenderState.cameraRenderState.pos, levelRenderState.cameraRenderState.orientation); }
	//#elif MC >= 1.21.5
	//$ @Inject(method = "renderBlockDestroyAnimation", at = @At("TAIL"))
	//$ private void pclient$ghost(com.mojang.blaze3d.vertex.PoseStack pose, net.minecraft.client.Camera camera, net.minecraft.client.renderer.MultiBufferSource.BufferSource buffers, CallbackInfo ci) {
	//$ 	buffers.endBatch();
	//$ 	Ghost121.draw(camera.getPosition(), camera.rotation());
	//$ }
	//#elif MC >= 1.20.5
	//$ @Inject(method = "renderSectionLayer", at = @At("HEAD"))
	//$ private void pclient$ghost(net.minecraft.client.renderer.RenderType type, double x, double y, double z, org.joml.Matrix4f view, org.joml.Matrix4f projection, CallbackInfo ci) {
	//$ 	if (type == net.minecraft.client.renderer.RenderType.translucent()) GhostGl.draw(x, y, z, GhostGl.array(view), GhostGl.array(projection));
	//$ }
	//#elif MC >= 1.20.2
	//$ @Inject(method = "renderSectionLayer", at = @At("HEAD"))
	//$ private void pclient$ghost(net.minecraft.client.renderer.RenderType type, com.mojang.blaze3d.vertex.PoseStack pose, double x, double y, double z, org.joml.Matrix4f projection, CallbackInfo ci) {
	//$ 	if (type == net.minecraft.client.renderer.RenderType.translucent()) GhostGl.draw(x, y, z, GhostGl.array(pose.last().pose()), GhostGl.array(projection));
	//$ }
	//#elif MC >= 1.19.3
	//$ @Inject(method = "renderChunkLayer", at = @At("HEAD"))
	//$ private void pclient$ghost(net.minecraft.client.renderer.RenderType type, com.mojang.blaze3d.vertex.PoseStack pose, double x, double y, double z, org.joml.Matrix4f projection, CallbackInfo ci) {
	//$ 	if (type == net.minecraft.client.renderer.RenderType.translucent()) GhostGl.draw(x, y, z, GhostGl.array(pose.last().pose()), GhostGl.array(projection));
	//$ }
	//#elif MC >= 1.17
	//$ @Inject(method = "renderChunkLayer", at = @At("HEAD"))
	//$ private void pclient$ghost(net.minecraft.client.renderer.RenderType type, com.mojang.blaze3d.vertex.PoseStack pose, double x, double y, double z, com.mojang.math.Matrix4f projection, CallbackInfo ci) {
	//$ 	if (type == net.minecraft.client.renderer.RenderType.translucent()) GhostGl.draw(x, y, z, GhostGl.array(pose.last().pose()), GhostGl.array(projection));
	//$ }
	//#elif MC >= 1.15
	//$ @Inject(method = "renderChunkLayer", at = @At("HEAD"))
	//$ private void pclient$ghost(net.minecraft.client.renderer.RenderType type, com.mojang.blaze3d.vertex.PoseStack pose, double x, double y, double z, CallbackInfo ci) {
	//$ 	if (type == net.minecraft.client.renderer.RenderType.translucent()) GhostGl.draw(x, y, z, GhostGl.array(pose.last().pose()), GhostGl.matrix(org.lwjgl.opengl.GL11.GL_PROJECTION_MATRIX));
	//$ }
	//#else
	//$ @Inject(method = "render(Lnet/minecraft/world/level/BlockLayer;Lnet/minecraft/client/Camera;)I", at = @At("HEAD"))
	//$ private void pclient$ghost(net.minecraft.world.level.BlockLayer layer, net.minecraft.client.Camera camera, org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Integer> ci) {
	//$ 	if (layer != net.minecraft.world.level.BlockLayer.TRANSLUCENT) return;
	//$ 	GhostGl.draw(camera.getPosition().x, camera.getPosition().y, camera.getPosition().z, GhostGl.matrix(org.lwjgl.opengl.GL11.GL_MODELVIEW_MATRIX), GhostGl.matrix(org.lwjgl.opengl.GL11.GL_PROJECTION_MATRIX));
	//$ }
	//#endif
}
