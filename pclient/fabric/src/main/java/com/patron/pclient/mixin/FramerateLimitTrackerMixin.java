package com.patron.pclient.mixin;

import com.mojang.blaze3d.platform.FramerateLimitTracker;
import com.patron.pclient.config.PClientConfig;
import com.patron.pclient.platform.Hooks;
import com.patron.pclient.platform.WarmStart;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Performans: menülerde Minecraft'ın sabit 60 sınırı yerine oyuncunun sınırı (ekran yenileme hızını geçmeden);
 * oyun penceresi arka plandayken kare hızı sınırlanır (pil ve ısı için).
 */
@Mixin(FramerateLimitTracker.class)
public abstract class FramerateLimitTrackerMixin {
	@Shadow private int framerateLimit;

	@Shadow public abstract FramerateLimitTracker.FramerateThrottleReason getThrottleReason();

	@Inject(method = "getFramerateLimit", at = @At("RETURN"), cancellable = true)
	private void pclient$backgroundLimit(CallbackInfoReturnable<Integer> cir) {
		if (getThrottleReason() == FramerateLimitTracker.FramerateThrottleReason.OUT_OF_LEVEL_MENU)
			cir.setReturnValue(Hooks.menuFramerate(framerateLimit, pclient$refreshRate()));
		PClientConfig c = PClientConfig.get();
		if (WarmStart.hidden()) {
			cir.setReturnValue(WarmStart.HIDDEN_FPS);
			return;
		}
		if (c.backgroundFpsLimit && !Minecraft.getInstance().isWindowActive())
			cir.setReturnValue(Math.min(cir.getReturnValueI(), c.backgroundFps));
	}

	/** Etkin ekran kipinin yenileme hızı (bilinmiyorsa 0). */
	private static int pclient$refreshRate() {
		//#if MC >= 26.3
		var mode = Minecraft.getInstance().getWindow().getActiveVideoMode();
		return mode == null ? 0 : Math.round(mode.getRefreshRate());
		//#else
		//$ return Minecraft.getInstance().getWindow().getRefreshRate();
		//#endif
	}
}
