package com.patron.pclient.lf.mixin;

import com.patron.pclient.lf.LwjglKeys;
import com.patron.pclient.platform.Hooks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Oyundayken basılan tuş: PClient menüsü, arkadaşlar ve müzik kısayolları; fare tıklamaları CPS sayacına. */
@Mixin(KeyBinding.class)
public abstract class KeyBindingMixin {
	@Inject(method = "onKeyPressed", at = @At("HEAD"), cancellable = true)
	private static void pclient$key(int code, CallbackInfo ci) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (code < 0) {
			int button = code + 100;
			if (button == 0 || button == 1) com.patron.pclient.modules.CpsModule.click(LwjglKeys.mouse(button));
			return;
		}
		if (mc.currentScreen == null && mc.player != null && Hooks.onKey(LwjglKeys.toSdl(code))) ci.cancel();
	}
}
