package com.patron.pclient.lf;

import com.patron.pclient.platform.Hooks;
import com.patron.pclient.util.Occlusion;
import net.minecraft.block.entity.BeaconBlockEntity;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ExperienceOrbEntity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.boss.dragon.EnderDragonEntity;
import net.minecraft.entity.decoration.AbstractDecorationEntity;
import net.minecraft.entity.mob.GuardianEntity;
import net.minecraft.entity.vehicle.AbstractMinecartEntity;
import net.minecraft.entity.vehicle.BoatEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;

/** Duvar arkası eleme ({@link Occlusion}) için oyunun dünyası, kamerası ve varlık kutuları. */
public final class Cull189 {
	/** Varlık ve blok varlıklarına eklenen durum (karışım uygular). */
	public interface Holder {
		Occlusion.State pclient$cull();
	}

	private static final BlockPos.Mutable POS = new BlockPos.Mutable();
	private static final Occlusion.Blocks BLOCKS = Cull189::opaque;
	private static ClientWorld world;
	private static boolean drawing;
	private static double camX, camY, camZ;
	private static long now;
	/** Geliştirme ölçümü: atlanan çizim sayısı. */
	static int skipped;

	private Cull189() {}

	private static boolean opaque(int x, int y, int z) {
		if (y < 0 || y > 255) return false;
		POS.setPosition(x, y, z);
		//#if MC >= 1.12
		//$ net.minecraft.block.BlockState s = world.getBlockState(POS);
		//$ return s.getBlock().isFullBoundsCubeForCulling(s);
		//#else
		return world.getBlockState(POS).getBlock().hasTransparency();
		//#endif
	}

	/** Dünyadaki varlıkların çizimi başlıyor. Envanterdeki oyuncu modeli gibi arayüz çizimleri bunun dışında kalır. */
	public static void begin() {
		MinecraftClient mc = MinecraftClient.getInstance();
		drawing = false;
		if (!Hooks.wallCulling() || mc.world == null || mc.player == null || mc.player.isSpectator()) return;
		double[] c = World189.cameraPos();
		if (c == null) return;
		world = mc.world;
		camX = c[0];
		camY = c[1];
		camZ = c[2];
		now = System.nanoTime() / 1_000_000L;
		drawing = true;
	}

	public static void end() {
		drawing = false;
		world = null;
	}

	private static boolean hidden(Object holder, Box b) {
		boolean h = ((Holder) holder).pclient$cull().hidden(now, BLOCKS, camX, camY, camZ, b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ);
		if (h) skipped++;
		return h;
	}

	/** Canlı varlık: gövdesi çizilmez, isim etiketi yine çizilir (Minecraft isimleri duvar arkasından da gösterir). */
	public static boolean hiddenLiving(LivingEntity e) {
		if (!drawing || e == MinecraftClient.getInstance().getCameraEntity() || e == MinecraftClient.getInstance().player) return false;
		if (e instanceof GuardianEntity || e instanceof EnderDragonEntity) return false; // Işını ya da gövdesi kutusundan taşar.
		//#if MC >= 1.12
		//$ if (e.isGlowing()) return false;
		//#endif
		return hidden(e, e.getBoundingBox());
	}

	/** Diğer varlıklar: yalnızca görüntüsü kutusundan taşmayan türler. */
	public static boolean hiddenOther(Entity e) {
		if (!drawing || !(e instanceof AbstractDecorationEntity || e instanceof ItemEntity || e instanceof ExperienceOrbEntity
			|| e instanceof AbstractMinecartEntity || e instanceof BoatEntity)) return false;
		//#if MC >= 1.12
		//$ if (e.isGlowing()) return false;
		//#endif
		return hidden(e, e.getBoundingBox());
	}

	/** Blok varlığı (sandık, tabela, kafa...). İşaret ışığının hüzmesi her yerden görünür. */
	public static boolean hiddenBlock(BlockEntity be) {
		if (!drawing || be instanceof BeaconBlockEntity) return false;
		BlockPos p = be.getPos();
		boolean h = ((Holder) be).pclient$cull().hidden(now, BLOCKS, camX, camY, camZ, p.getX(), p.getY(), p.getZ(), p.getX() + 1, p.getY() + 1.5, p.getZ() + 1);
		if (h) skipped++;
		return h;
	}
}
