package com.patron.pclient.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.platform.InputConstants;
import com.patron.pclient.modules.CpsModule;
import net.minecraft.client.MouseHandler;
//#if MC >= 1.21.9
import net.minecraft.client.input.MouseButtonInfo;
//#endif
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tıklama sayacı (CPS), yakınlaştırırken tekerlekle oran ayarı ve serbest bakışta fare hareketi. */
@Mixin(MouseHandler.class)
public abstract class MouseHandlerMixin {
	//#if MC >= 1.21.9
	@Inject(method = "onButton", at = @At("HEAD"), cancellable = true)
	private void pclient$onButton(long window, MouseButtonInfo info, int action, CallbackInfo ci) {
		int b = info.button();
	//#else
	//$ @Inject(method = "onPress", at = @At("HEAD"), cancellable = true)
	//$ private void pclient$onButton(long window, int b, int action, int modifiers, CallbackInfo ci) {
	//#endif
		// GLFW düğme numaraları çekirdeğin Keys değerlerine çevrilir.
		int button = b == InputConstants.MOUSE_BUTTON_LEFT ? com.patron.pclient.platform.Keys.MOUSE_LEFT : b == InputConstants.MOUSE_BUTTON_RIGHT ? com.patron.pclient.platform.Keys.MOUSE_RIGHT
			: b == InputConstants.MOUSE_BUTTON_MIDDLE ? com.patron.pclient.platform.Keys.MOUSE_MIDDLE : -1;
		if (action == org.lwjgl.glfw.GLFW.GLFW_RELEASE) com.patron.pclient.platform.Hooks.onRelease(button);
		if (action != InputConstants.PRESS) return;
		CpsModule.click(button);
		// Oyundayken yapı atölyesi tıklamayı kullanabilir (yapıyı bırakmak, kolay yerleştirme).
		var mc = net.minecraft.client.Minecraft.getInstance();
		if (button > 0 && mc.screen == null && mc.player != null && com.patron.pclient.platform.Hooks.onClick(button)) ci.cancel();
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
