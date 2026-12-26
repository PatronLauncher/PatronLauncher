package com.patron.pclient.lf.mixin;

import com.patron.pclient.lf.WorldBlocks189;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Yapı atölyesi blok koyarken ışık blok blok değil, sonda topluca hesaplanır (bkz. WorldBlocks189.relight). */
@Mixin(World.class)
public abstract class WorldMixin {
	@Redirect(method = "setBlockState(Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/block/BlockState;I)Z", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/World;method_8568(Lnet/minecraft/util/math/BlockPos;)Z"))
	private boolean pclient$quietLight(World world, BlockPos pos) { return !WorldBlocks189.quiet(world) && world.method_8568(pos); }
}
