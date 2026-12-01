package com.patron.pclient.mixin;

import com.patron.pclient.modules.ExtraHudModules;
import com.patron.pclient.modules.InfoModules;
import net.minecraft.core.BlockPos;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Vuruşları kombo ve mesafe göstergelerine bildirir (yalnızca okur, saldırıyı değiştirmez). */
@Mixin(MultiPlayerGameMode.class)
public abstract class MultiPlayerGameModeMixin {
	@Inject(method = "attack", at = @At("HEAD"))
	private void pclient$attack(Player player, Entity target, CallbackInfo ci) {
		// Mesafe: gözden hedefin çarpışma kutusundaki en yakın noktaya.
		var p = net.minecraft.client.Minecraft.getInstance().player;
		if (p != null) {
			var eye = p.getEyePosition();
			var b = target.getBoundingBox();
			var near = new net.minecraft.world.phys.Vec3(Math.max(b.minX, Math.min(b.maxX, eye.x)), Math.max(b.minY, Math.min(b.maxY, eye.y)), Math.max(b.minZ, Math.min(b.maxZ, eye.z)));
			InfoModules.Reach.onAttack(eye.distanceTo(near));
		}
		InfoModules.Combo.onAttack(target instanceof LivingEntity, target instanceof LivingEntity living ? living.hurtTime : 0);
		ExtraHudModules.Session.onAttack();
	}

	@Inject(method = "destroyBlock", at = @At("RETURN"))
	private void pclient$blockBroken(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
		if (cir.getReturnValueZ()) ExtraHudModules.Session.onBlockBroken();
	}
}
