package com.patron.pclient.mixin;

import com.mojang.blaze3d.platform.Window;
import com.patron.pclient.platform.WarmStart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * Hazır bekleyen oyun: pencere görünmez oluşturulur (launcher "Oyna" deyince gösterilir). 26.3 pencereyi SDL ile
 * açar; SDL_WINDOW_HIDDEN bayrağı eklenir. Gizli pencereye istenen tam ekran, pencere gösterilince uygulanır.
 */
@Mixin(Window.class)
public abstract class WindowMixin {
	/** SDL3 SDL_WINDOW_HIDDEN. */
	private static final long SDL_WINDOW_HIDDEN = 0x0000000000000008L;

	@ModifyArg(method = "createWindow", at = @At(value = "INVOKE", target = "Lcom/mojang/renderpearl/api/device/GpuBackend;createWindow(Ljava/lang/String;IIJ)J"), index = 3)
	private long pclient$hiddenWindow(long flags) {
		return WarmStart.hidden() ? flags | SDL_WINDOW_HIDDEN : flags;
	}
}
