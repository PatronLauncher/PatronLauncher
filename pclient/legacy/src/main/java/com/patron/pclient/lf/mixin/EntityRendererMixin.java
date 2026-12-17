package com.patron.pclient.lf.mixin;

import com.patron.pclient.modules.PClientBadge;
import com.patron.pclient.platform.Hooks;
import net.minecraft.client.render.CameraView;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.entity.Entity;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** FPS artırıcı (uzaktaki varlıklar çizilmez) ve isim etiketindeki PClient rozeti. */
@Mixin(EntityRenderer.class)
public abstract class EntityRendererMixin {
	@Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
	private void pclient$far(Entity entity, CameraView view, double x, double y, double z, CallbackInfoReturnable<Boolean> cir) {
		if (Hooks.fpsBoost() && Hooks.skipEntity(entity instanceof PlayerEntity, entity instanceof ArmorStandEntity, entity.squaredDistanceTo(x, y, z)))
			cir.setReturnValue(false);
		else if (com.patron.pclient.lf.Cull189.hiddenOther(entity)) cir.setReturnValue(false);
	}

	@ModifyVariable(method = "renderLabelIfPresent", at = @At("HEAD"), argsOnly = true, ordinal = 0)
	private String pclient$badge(String label, Entity entity) { return PClientBadge.nameTag(entity, label); }
}
