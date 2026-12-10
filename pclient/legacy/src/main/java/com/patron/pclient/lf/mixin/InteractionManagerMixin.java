package com.patron.pclient.lf.mixin;

import com.patron.pclient.modules.ExtraHudModules;
import com.patron.pclient.modules.InfoModules;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Vuruşları kombo, mesafe ve oturum göstergelerine bildirir (yalnızca okur, saldırıyı değiştirmez). */
@Mixin(ClientPlayerInteractionManager.class)
public abstract class InteractionManagerMixin {
	@Inject(method = "attackEntity", at = @At("HEAD"))
	private void pclient$attack(PlayerEntity player, Entity target, CallbackInfo ci) {
		PlayerEntity p = MinecraftClient.getInstance().player;
		if (p != null) {
			// Mesafe: gözden hedefin çarpışma kutusundaki en yakın noktaya.
			Vec3d eye = new Vec3d(p.x, p.y + p.getEyeHeight(), p.z);
			Box b = target.getBoundingBox();
			Vec3d near = new Vec3d(Math.max(b.minX, Math.min(b.maxX, eye.x)), Math.max(b.minY, Math.min(b.maxY, eye.y)), Math.max(b.minZ, Math.min(b.maxZ, eye.z)));
			InfoModules.Reach.onAttack(eye.distanceTo(near));
		}
		InfoModules.Combo.onAttack(target instanceof LivingEntity, target instanceof LivingEntity ? ((LivingEntity) target).hurtTime : 0);
		ExtraHudModules.Session.onAttack();
	}

	//#if MC >= 1.12
	//$ @Inject(method = "method_12233", at = @At("RETURN"))
	//$ private void pclient$blockBroken(net.minecraft.util.math.BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
	//#else
	@Inject(method = "breakBlock", at = @At("RETURN"))
	private void pclient$blockBroken(net.minecraft.util.math.BlockPos pos, net.minecraft.util.math.Direction side, CallbackInfoReturnable<Boolean> cir) {
	//#endif
		if (cir.getReturnValueZ()) ExtraHudModules.Session.onBlockBroken();
	}
}
