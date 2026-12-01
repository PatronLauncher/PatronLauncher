package com.patron.pclient.mixin;

import net.minecraft.client.KeyboardHandler;
//#if MC >= 1.21.9
import net.minecraft.client.input.KeyEvent;
//#endif
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** PClient menü tuşunu oyun içinde yakalar. */
@Mixin(KeyboardHandler.class)
public abstract class KeyboardHandlerMixin {
	@Inject(method = "keyPress", at = @At("HEAD"), cancellable = true)
	//#if MC >= 1.21.9
	private void pclient$keyPress(long window, int action, KeyEvent event, CallbackInfo ci) {
		int key = event.key();
	//#else
	//$ private void pclient$keyPress(long window, int key, int scancode, int action, int modifiers, CallbackInfo ci) {
	//#endif
		// Menü/müzik/arkadaş tuşları yalnızca oyundayken (ekran yok, oyuncu var) ve basışta çalışır.
		var mc = net.minecraft.client.Minecraft.getInstance();
		if (action == com.mojang.blaze3d.platform.InputConstants.PRESS && mc.screen == null && mc.player != null
			&& com.patron.pclient.platform.Hooks.onKey(com.patron.pclient.platform.KeyCodes.fromGlfw(key))) ci.cancel();
	}
}
