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
		if (mc.currentScreen == null && mc.options != null && code == mc.options.sneakKey.getCode()) com.patron.pclient.lf.Crouch189.pressed();
		if (code < 0) {
			int button = code + 100;
			if (button == 0 || button == 1) com.patron.pclient.modules.CpsModule.click(LwjglKeys.mouse(button));
			if (button >= 0 && button < 8 && (taken & 1 << button) != 0) ci.cancel();
			return;
		}
		if (mc.currentScreen == null && mc.player != null && Hooks.onKey(LwjglKeys.toSdl(code))) {
			// 1.8.9 aynı tuş olayını hemen ardından açılan ekrana da verir; ekran onunla kapanmasın.
			com.patron.pclient.lf.HostScreen189.ignoreCurrentKey();
			ci.cancel();
		}
	}

	/** Yapı atölyesinin aldığı fare düğmeleri (bit başına bir düğme); bırakılana dek oyun onları basılı saymaz. */
	private static int taken;

	/** 1.8.9 fare düğmesini önce basılı işaretler, sonra tıklama sayar; karar burada verilir, ikisi de atlanır. */
	@Inject(method = "setKeyPressed", at = @At("HEAD"), cancellable = true)
	private static void pclient$button(int code, boolean pressed, CallbackInfo ci) {
		int button = code + 100;
		if (code >= 0 || button < 0 || button >= 8) return;
		if (!pressed) {
			taken &= ~(1 << button);
			Hooks.onRelease(LwjglKeys.mouse(button));
			return;
		}
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.currentScreen == null && mc.player != null && Hooks.onClick(LwjglKeys.mouse(button))) {
			taken |= 1 << button;
			ci.cancel();
		}
	}

	/** Eğilme aç/kapat: eğilme tuşu basılı sayılır mı (oyun hareketi bu değeri okur). */
	@Inject(method = "isPressed", at = @At("HEAD"), cancellable = true)
	private void pclient$toggleCrouch(org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Boolean> cir) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.options != null && (Object) this == mc.options.sneakKey && com.patron.pclient.lf.Crouch189.toggle) cir.setReturnValue(com.patron.pclient.lf.Crouch189.down());
	}
}
