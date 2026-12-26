package com.patron.pclient.lf.mixin;

import com.patron.pclient.lf.WorldBlocks189;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Yapı atölyesi blok koyarken eski sandık içini dökmez, yeni kum düşmez, meşale kopmaz; ışık sonda topluca hesaplanır. */
@Mixin(Chunk.class)
public abstract class ChunkMixin {
	private static final String SET = "getBlockState(Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/block/BlockState;)Lnet/minecraft/block/BlockState;";

	@Shadow @Final private World world;

	@Inject(method = { "lightBlock(III)V", "setColumnLightOutdated(II)V" }, at = @At("HEAD"), cancellable = true)
	private void pclient$quietLight(CallbackInfo ci) {
		if (WorldBlocks189.quiet(world)) ci.cancel();
	}

	@Redirect(method = SET, at = @At(value = "INVOKE", target = "Lnet/minecraft/block/Block;onBreaking(Lnet/minecraft/world/World;Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/block/BlockState;)V"))
	private void pclient$quietBreak(Block block, World world, BlockPos pos, BlockState state) {
		if (!WorldBlocks189.quiet(world)) block.onBreaking(world, pos, state);
	}

	@Redirect(method = SET, at = @At(value = "INVOKE", target = "Lnet/minecraft/block/Block;onCreation(Lnet/minecraft/world/World;Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/block/BlockState;)V"))
	private void pclient$quietPlace(Block block, World world, BlockPos pos, BlockState state) {
		if (!WorldBlocks189.quiet(world)) block.onCreation(world, pos, state);
	}
}
