package com.patron.pclient.lf;

import com.mojang.blaze3d.platform.GLX;
import com.mojang.blaze3d.platform.GlStateManager;
import com.patron.pclient.cosmetics.Cosmetics;
import com.patron.pclient.cosmetics.Pets;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.block.AbstractFluidBlock;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.world.World;

/** Oyuncuların petleri dünyaya çizilir: birinci kişide de görünürler ve oyuncunun duruşuna katılmazlar. */
public final class Pets189 {
	private Pets189() {}

	private static double lerp(float f, double a, double b) { return a + (b - a) * f; }

	/** Varlıklardan hemen sonra çağrılır; çizim, kamera varlığının ara konumuna göredir. */
	public static void draw(Entity camera, float tickDelta) {
		final World world = MinecraftClient.getInstance().world;
		if (world == null || camera == null) return;
		final double cx = lerp(tickDelta, camera.prevTickX, camera.x), cy = lerp(tickDelta, camera.prevTickY, camera.y), cz = lerp(tickDelta, camera.prevTickZ, camera.z);
		for (PlayerEntity p : new ArrayList<>(world.playerEntities)) {
			if (p.isInvisible() || p.isSpectator() || !p.isAlive() || p.squaredDistanceTo(cx, cy, cz) > Pets.RANGE * Pets.RANGE) continue;
			float yaw = p.prevBodyYaw + (float) Math.IEEEremainder(p.bodyYaw - p.prevBodyYaw, 360) * tickDelta;
			Pets.draw(p.getUuid(), lerp(tickDelta, p.prevTickX, p.x), lerp(tickDelta, p.prevTickY, p.y), lerp(tickDelta, p.prevTickZ, p.z), yaw, p.isSneaking(), (x, y, z, fluid) -> top(world, x, y, z, fluid), (x, y, z, texture, v, glow) -> {
				GlStateManager.pushMatrix();
				GlStateManager.translate((float) (x - cx), (float) (y - cy), (float) (z - cz));
				emit(((Textures189.Tex) texture).id(), v, glow ? 0xF000F0 : world.getLight(new BlockPos(x, y + 0.4, z), 0), glow);
				GlStateManager.popMatrix();
			});
		}
	}

	/** Işık haritası ve gölgelendirme açıkken çağrılır, aynı bırakılır. */
	private static void emit(Identifier id, float[] v, int light, boolean glow) {
		MinecraftClient.getInstance().getTextureManager().bindTexture(id);
		GlStateManager.color(1f, 1f, 1f, 1f);
		GlStateManager.enableBlend();
		GlStateManager.blendFunc(770, 771);
		GlStateManager.disableCull();
		if (glow) GlStateManager.disableLighting();
		else GlStateManager.enableLighting();
		GLX.gl13MultiTexCoord2f(GLX.lightmapTextureUnit, light % 65536, light / 65536);
		BufferBuilder out = Tessellator.getInstance().getBuffer();
		out.begin(7, VertexFormats.POSITION_TEXTURE_NORMAL);
		for (int i = 0; i < v.length; i += Cosmetics.STRIDE) {
			out.vertex(v[i], v[i + 1], v[i + 2]).texture(v[i + 3], v[i + 4]).normal(0f, 0f, 0f).next();
			// normal() değeri önce tam sayıya çevirir; putNormal doğru çevirir ve dörtgenin dört köşesine birden yazar.
			if ((i / Cosmetics.STRIDE & 3) == 3) out.putNormal(v[i + 5], v[i + 6], v[i + 7]);
		}
		Tessellator.getInstance().draw();
		GlStateManager.enableLighting();
		GlStateManager.enableCull();
		GlStateManager.disableBlend();
	}

	private static double top(World world, int x, int y, int z, boolean fluid) {
		BlockPos at = new BlockPos(x, y, z);
		BlockState state = world.getBlockState(at);
		if (fluid) return state.getBlock() instanceof AbstractFluidBlock ? y + 1 - AbstractFluidBlock.getHeightPercent(state.get(AbstractFluidBlock.LEVEL)) : Double.NaN;
		List<Box> boxes = new ArrayList<>();
		Box cell = new Box(x, y, z, x + 1, y + 2, z + 1);
		//#if MC >= 1.12
		//$ state.getBlock().appendCollisionBoxes(state, world, at, cell, boxes, null, false);
		//#else
		state.getBlock().appendCollisionBoxes(world, at, state, cell, boxes, null);
		//#endif
		double top = Double.NaN;
		for (Box b : boxes) if (!(top >= b.maxY)) top = b.maxY;
		return top;
	}
}
