package com.patron.pclient.lf.mixin;

import com.patron.pclient.platform.Hooks;
import net.minecraft.block.entity.BeaconBlockEntity;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.client.render.block.entity.BlockEntityRenderDispatcher;
import net.minecraft.util.math.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** FPS artırıcı: uzaktaki blok varlıkları (sandık, tabela...) çizilmez; işaret ışıkları her zaman çizilir. */
@Mixin(BlockEntityRenderDispatcher.class)
public abstract class BlockEntityRenderDispatcherMixin {
	@Inject(method = "renderEntity(Lnet/minecraft/block/entity/BlockEntity;FI)V", at = @At("HEAD"), cancellable = true)
	private void pclient$far(BlockEntity be, float tickDelta, int stage, CallbackInfo ci) {
		if (com.patron.pclient.lf.Cull189.hiddenBlock(be)) {
			ci.cancel();
			return;
		}
		if (!Hooks.fpsBoost()) return;
		BlockPos p = be.getPos();
		if (Hooks.skipBlockEntity(be instanceof BeaconBlockEntity, p.getX(), p.getY(), p.getZ())) ci.cancel();
	}
}
