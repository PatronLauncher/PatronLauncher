package com.patron.pclient.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.patron.pclient.cosmetics.Cosmetics;
import com.patron.pclient.cosmetics.Pets;
import com.patron.pclient.fabric.Textures26;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Oyuncuların petleri varlıklarla birlikte dünyaya çizilir: birinci kişide de görünürler ve oyuncunun duruşuna katılmazlar. */
@Mixin(LevelRenderer.class)
public abstract class PetMixin {
	/** pose yalnızca kameranın dönüşünü taşır. */
	@Inject(method = "submitEntities", at = @At("TAIL"))
	private void pclient$pets(PoseStack pose, LevelRenderState state, SubmitNodeCollector out, CallbackInfo ci) {
		ClientLevel level = Minecraft.getInstance().level;
		if (level == null) return;
		Vec3 camera = state.cameraRenderState.pos;
		float partial = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true);
		for (AbstractClientPlayer p : level.players()) {
			if (p.isInvisible() || p.isSpectator() || !p.isAlive() || p.distanceToSqr(camera) > Pets.RANGE * Pets.RANGE) continue;
			Pets.draw(p.getUUID(), Mth.lerp(partial, p.xOld, p.getX()), Mth.lerp(partial, p.yOld, p.getY()), Mth.lerp(partial, p.zOld, p.getZ()), Mth.rotLerp(partial, p.yBodyRotO, p.yBodyRot), p.isCrouching(),
				(x, y, z, fluid) -> pclient$top(level, new BlockPos(x, y, z), fluid), (x, y, z, texture, v, glow) -> {
					int light = glow ? 0xF000F0 : pclient$light(level, BlockPos.containing(x, y + 0.4, z));
					pose.pushPose();
					pose.translate(x - camera.x, y - camera.y, z - camera.z);
					out.submitCustomGeometry(pose, RenderTypes.entityTranslucent(((Textures26.Tex) texture).id()), (entry, buffer) -> {
						for (int i = 0; i < v.length; i += Cosmetics.STRIDE)
							buffer.addVertex(entry, v[i], v[i + 1], v[i + 2]).setColor(255, 255, 255, 255).setUv(v[i + 3], v[i + 4]).setOverlay(OverlayTexture.NO_OVERLAY)
								.setLight(light).setNormal(entry, v[i + 5], v[i + 6], v[i + 7]);
					});
					pose.popPose();
				});
		}
	}

	@Unique
	private static int pclient$light(ClientLevel level, BlockPos at) {
		//#if MC >= 26.2
		return net.minecraft.util.LightCoordsUtil.getLightCoords(level, at);
		//#else
		//$ return LevelRenderer.getLightCoords(level, at);
		//#endif
	}

	@Unique
	private static double pclient$top(ClientLevel level, BlockPos at, boolean fluid) {
		if (fluid) {
			FluidState in = level.getFluidState(at);
			return in.isEmpty() ? Double.NaN : at.getY() + in.getHeight(level, at);
		}
		VoxelShape shape = level.getBlockState(at).getCollisionShape(level, at);
		return shape.isEmpty() ? Double.NaN : at.getY() + shape.max(Direction.Axis.Y);
	}
}
