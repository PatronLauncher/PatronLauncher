package com.patron.pclient.lf.mixin;

import com.patron.pclient.modules.InterfaceModules;
import com.patron.pclient.modules.PClientBadge;
import net.minecraft.client.gui.hud.PlayerListHud;
import net.minecraft.client.network.PlayerListEntry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** TAB listesi: gecikme sayısı ve PClient rozeti. */
@Mixin(PlayerListHud.class)
public abstract class PlayerListHudMixin {
	@Inject(method = "renderLatencyIcon", at = @At("HEAD"), cancellable = true)
	private void pclient$ping(int width, int x, int y, PlayerListEntry info, CallbackInfo ci) {
		if (InterfaceModules.TabPing.draw(width, x, y, info)) ci.cancel();
	}

	@Inject(method = "getPlayerName", at = @At("RETURN"), cancellable = true)
	private void pclient$badge(PlayerListEntry info, CallbackInfoReturnable<String> cir) {
		cir.setReturnValue(PClientBadge.tab(info, cir.getReturnValue()));
	}
}
