package com.patron.pclient.lf.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.patron.pclient.lf.HostScreen189;
import com.patron.pclient.lf.VanillaMenus189;
import com.patron.pclient.module.ModuleManager;
import com.patron.pclient.platform.Hooks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.player.PlayerInventory;
import org.lwjgl.opengl.Display;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Modül tikleri, PClient menüleri, yakınlaştırırken tekerlek ve menü kare hızı. */
@Mixin(MinecraftClient.class)
public abstract class MinecraftClientMixin {
	@Shadow public ClientWorld world;

	@Inject(method = "tick", at = @At("TAIL"))
	private void pclient$tick(CallbackInfo ci) {
		ModuleManager.tick();
		Hooks.onTick();
		com.patron.pclient.lf.DevShots189.tick();
	}

	/**
	 * PClient ekranlarının girdisi her karede işlenir. Oyun bunu yalnızca tikte (saniyede 20) yapar; düğmeler geç
	 * tepki veriyor, sürüklenen öğeler ve oyuncu modeli takılarak dönüyordu.
	 */
	@Inject(method = "runGameLoop", at = @At("HEAD"))
	private void pclient$frameInput(CallbackInfo ci) { HostScreen189.frameInput(); }

	@ModifyVariable(method = "setScreen", at = @At("HEAD"), argsOnly = true)
	private Screen pclient$replace(Screen screen) { return VanillaMenus189.replace(screen); }

	/** Yakınlaştırırken tekerlek oranı değiştirir, eşya seçimi değişmez. */
	//#if MC >= 1.12
	//$ @WrapOperation(method = "tickMouse", at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/player/PlayerInventory;scrollInHotbar(I)V"))
	//#else
	@WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/player/PlayerInventory;scrollInHotbar(I)V"))
	//#endif
	private void pclient$scroll(PlayerInventory inventory, int amount, Operation<Void> original) {
		if (!Hooks.zoomScroll(Math.signum(amount))) original.call(inventory, amount);
	}

	/** 1.8.9 menülerde 30 FPS'e sabitler; PClient oyuncunun sınırını ekran yenileme hızına kadar kullanır. */
	@Inject(method = "getMaxFramerate", at = @At("RETURN"), cancellable = true)
	private void pclient$menuFps(CallbackInfoReturnable<Integer> cir) {
		if (com.patron.pclient.platform.WarmStart.hidden()) {
			cir.setReturnValue(com.patron.pclient.platform.WarmStart.HIDDEN_FPS);
			return;
		}
		if (world != null) return;
		int refresh = Display.getDesktopDisplayMode() == null ? 0 : Display.getDesktopDisplayMode().getFrequency();
		cir.setReturnValue(Hooks.menuFramerate(MinecraftClient.getInstance().options.maxFramerate, refresh));
	}

	/** Hazır bekleyen oyun: pencere görünmez bir çerçevenin içinde oluşturulur (Warm189). */
	@Inject(method = "setPixelFormat", at = @At("HEAD"))
	private void pclient$hiddenWindow(CallbackInfo ci) {
		com.patron.pclient.lf.Warm189.beforeCreate();
	}

	/** Gizliyken tam ekran ertelenir (uygulansa pencere görünürdü); gösterilince Warm189 uygular. */
	@Inject(method = "toggleFullscreen", at = @At("HEAD"), cancellable = true)
	private void pclient$fullscreenLater(CallbackInfo ci) {
		if (com.patron.pclient.platform.WarmStart.hidden()) ci.cancel();
	}
}
