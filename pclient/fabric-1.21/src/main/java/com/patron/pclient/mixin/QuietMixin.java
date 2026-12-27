package com.patron.pclient.mixin;

//#if MC < 1.21.5
//$ import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
//$ import com.patron.pclient.fabric.WorldBlocks;
//$ import net.minecraft.core.BlockPos;
//$ import net.minecraft.world.level.Level;
//$ import net.minecraft.world.level.block.state.BlockState;
//$ import net.minecraft.world.level.chunk.LevelChunk;
//$ import org.spongepowered.asm.mixin.Mixin;
//$ import org.spongepowered.asm.mixin.injection.At;
//$
//$ /** Yapı Atölyesi blok koyarken blokların koyulma/kaldırılma tepkileri çalışmaz (1.21.5'ten beri oyunun kendi bayrağı var). */
//$ @Mixin(LevelChunk.class)
//$ public abstract class QuietMixin {
//$ 	@WrapWithCondition(method = "setBlockState", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;onRemove(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Z)V"))
//$ 	private boolean pclient$quietRemove(BlockState state, Level level, BlockPos at, BlockState other, boolean moved) { return !WorldBlocks.quiet; }
//$
//$ 	@WrapWithCondition(method = "setBlockState", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;onPlace(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Z)V"))
//$ 	private boolean pclient$quietPlace(BlockState state, Level level, BlockPos at, BlockState other, boolean moved) { return !WorldBlocks.quiet; }
//$ }
//#endif
