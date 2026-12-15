package com.patron.pclient.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.platform.InputConstants;
import com.patron.pclient.modules.CpsModule;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tıklama sayacı (CPS), yakınlaştırırken tekerlekle oran ayarı ve serbest bakışta fare hareketi. */
@Mixin(MouseHandler.class)
public abstract class MouseHandlerMixin {
	@Inject(method = "onButton", at = @At("HEAD"))
	private void pclient$onButton(long window, MouseButtonInfo info, int action, CallbackInfo ci) {
		// 26.3 düğme numaraları zaten çekirdeğin (SDL) değerleri; eşleme açık kalsın diye yazılır.
		int b = info.button();
		if (action == InputConstants.PRESS) CpsModule.click(b == InputConstants.MOUSE_BUTTON_LEFT ? com.patron.pclient.platform.Keys.MOUSE_LEFT
			: b == InputConstants.MOUSE_BUTTON_RIGHT ? com.patron.pclient.platform.Keys.MOUSE_RIGHT : -1);
	}

	@Inject(method = "onScroll", at = @At("HEAD"), cancellable = true)
	private void pclient$onScroll(long window, double xOffset, double yOffset, CallbackInfo ci) {
		if (com.patron.pclient.platform.Hooks.zoomScroll(yOffset)) ci.cancel();
	}

	@WrapOperation(method = "turnPlayer", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;turn(DD)V"))
	private void pclient$freelook(LocalPlayer player, double dx, double dy, Operation<Void> original) {
		if (!com.patron.pclient.platform.Hooks.freelookTurn(dx, dy)) original.call(player, dx, dy);
	}
}
