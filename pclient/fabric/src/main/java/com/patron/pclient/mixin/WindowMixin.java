package com.patron.pclient.mixin;

import com.mojang.blaze3d.platform.Window;
import com.patron.pclient.platform.WarmStart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * Hazır bekleyen oyun: pencere görünmez oluşturulur (launcher "Oyna" deyince gösterilir). 26.3 pencereyi SDL ile
 * açar; SDL_WINDOW_HIDDEN bayrağı eklenir (öncesi GLFW: görünmezlik ipucu). Gizli pencereye istenen tam ekran,
 * pencere gösterilince uygulanır.
 */
@Mixin(Window.class)
public abstract class WindowMixin {
	/** SDL3 SDL_WINDOW_HIDDEN. */
	private static final long SDL_WINDOW_HIDDEN = 0x0000000000000008L;

	//#if MC >= 26.3
	@ModifyArg(method = "createWindow", at = @At(value = "INVOKE", target = "Lcom/mojang/renderpearl/api/device/GpuBackend;createWindow(Ljava/lang/String;IIJ)J"), index = 3)
	private long pclient$hiddenWindow(long flags) {
		return WarmStart.hidden() ? flags | SDL_WINDOW_HIDDEN : flags;
	}
	//#else
	//$ // 26.3 öncesi GLFW (1.21.11 ile aynı yol): pencere görünmez ipucuyla ve pencereli açılır, tam ekran sonra uygulanır.
	//$ @org.spongepowered.asm.mixin.Shadow private boolean fullscreen;
	//$ @org.spongepowered.asm.mixin.Shadow private boolean actuallyFullscreen;
	//$ @org.spongepowered.asm.mixin.Unique private boolean pclient$fullscreenLater;
	//$
	//$ @ModifyArg(method = "createWindow", at = @At(value = "INVOKE",
	//$ 	target = "Lcom/mojang/blaze3d/platform/Window;createGlfwWindow(IILjava/lang/String;JLcom/mojang/blaze3d/systems/GpuBackend;)J"), index = 3)
	//$ private long pclient$windowedWhileHidden(long monitor) {
	//$ 	if (!WarmStart.hidden()) return monitor;
	//$ 	pclient$fullscreenLater = fullscreen;
	//$ 	fullscreen = false;
	//$ 	actuallyFullscreen = false;
	//$ 	return 0L;
	//$ }
	//$
	//$ /** Görünmezlik ipucu, diğer ipuçlarından sonra, pencere oluşturulmadan hemen önce verilir. */
	//$ @ModifyArg(method = "createGlfwWindow", at = @At(value = "INVOKE", target = "Lorg/lwjgl/glfw/GLFW;glfwCreateWindow(IILjava/lang/CharSequence;JJ)J", remap = false), index = 3)
	//$ private static long pclient$hiddenWindow(long monitor) {
	//$ 	if (WarmStart.hidden()) org.lwjgl.glfw.GLFW.glfwWindowHint(org.lwjgl.glfw.GLFW.GLFW_VISIBLE, org.lwjgl.glfw.GLFW.GLFW_FALSE);
	//$ 	return monitor;
	//$ }
	//$
	//$ /** Gizliyken tam ekran geçişi yalnızca not edilir; gösterilince Game26.showWindow uygular. */
	//$ @org.spongepowered.asm.mixin.injection.Inject(method = "toggleFullScreen", at = @At("HEAD"), cancellable = true)
	//$ private void pclient$fullscreenLaterWhileHidden(org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
	//$ 	if (!WarmStart.hidden()) return;
	//$ 	pclient$fullscreenLater = !pclient$fullscreenLater;
	//$ 	ci.cancel();
	//$ }
	//$
	//$ /** Gizliyken istenen tam ekran durumu bildirilir (Minecraft ayarı "kapalı" diye kaydetmesin). */
	//$ @org.spongepowered.asm.mixin.injection.Inject(method = "isFullscreen", at = @At("HEAD"), cancellable = true)
	//$ private void pclient$fullscreenWhileHidden(org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Boolean> cir) {
	//$ 	if (WarmStart.hidden()) cir.setReturnValue(pclient$fullscreenLater);
	//$ }
	//#endif
}
