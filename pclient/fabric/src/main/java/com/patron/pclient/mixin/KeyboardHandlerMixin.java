package com.patron.pclient.mixin;

import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.input.KeyEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** PClient menü tuşunu oyun içinde yakalar. */
@Mixin(KeyboardHandler.class)
public abstract class KeyboardHandlerMixin {
	@Inject(method = "keyPress", at = @At("HEAD"), cancellable = true)
	private void pclient$keyPress(long window, int action, KeyEvent event, CallbackInfo ci) {
		// Menü/müzik/arkadaş tuşları yalnızca oyundayken (ekran yok, oyuncu var) ve basışta çalışır.
		var mc = net.minecraft.client.Minecraft.getInstance();
		if (action == com.mojang.blaze3d.platform.InputConstants.PRESS && mc.gui.screen() == null && mc.player != null
			//#if MC >= 26.3
			&& com.patron.pclient.platform.Hooks.onKey(event.key())) ci.cancel();
			//#else
			//$ && com.patron.pclient.platform.Hooks.onKey(com.patron.pclient.platform.KeyCodes.fromGlfw(event.key()))) ci.cancel();
			//#endif
	}
}
