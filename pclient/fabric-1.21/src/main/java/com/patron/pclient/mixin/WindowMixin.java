package com.patron.pclient.mixin;

import com.mojang.blaze3d.platform.Window;
import com.patron.pclient.platform.WarmStart;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Hazır bekleyen oyun: pencere görünmez oluşturulur (launcher "Oyna" deyince gösterilir). Tam ekran pencereler
 * görünmezlik ayarını yok saydığı için pencere önce pencereli açılır; tam ekran gösterilirken uygulanır.
 */
@Mixin(Window.class)
public abstract class WindowMixin {
	@Shadow private boolean fullscreen;
	@Shadow private boolean actuallyFullscreen;

	/** Gizliyken ertelenen tam ekran isteği. */
	@Unique private boolean pclient$fullscreenLater;

	@ModifyArg(method = "<init>", at = @At(value = "INVOKE", target = "Lorg/lwjgl/glfw/GLFW;glfwCreateWindow(IILjava/lang/CharSequence;JJ)J", remap = false), index = 3)
	private long pclient$hiddenWindow(long monitor) {
		if (!WarmStart.hidden()) return monitor;
		GLFW.glfwWindowHint(GLFW.GLFW_VISIBLE, GLFW.GLFW_FALSE);
		pclient$fullscreenLater = fullscreen;
		fullscreen = false;
		actuallyFullscreen = false;
		return 0L;
	}

	/**
	 * Gizliyken tam ekran geçişi yalnızca not edilir: Minecraft açılışta ayardaki tam ekranı uygulamak için geçiş
	 * ister; uygulansaydı pencere görünürdü. Gösterilince {@code showWindow} isteği uygular.
	 */
	@Inject(method = "toggleFullScreen", at = @At("HEAD"), cancellable = true)
	private void pclient$fullscreenLaterWhileHidden(CallbackInfo ci) {
		if (!WarmStart.hidden()) return;
		pclient$fullscreenLater = !pclient$fullscreenLater;
		ci.cancel();
	}

	/** Gizliyken istenen tam ekran durumu bildirilir (Minecraft ayarı "kapalı" diye kaydetmesin). */
	@Inject(method = "isFullscreen", at = @At("HEAD"), cancellable = true)
	private void pclient$fullscreenWhileHidden(CallbackInfoReturnable<Boolean> cir) {
		if (WarmStart.hidden()) cir.setReturnValue(pclient$fullscreenLater);
	}
}
