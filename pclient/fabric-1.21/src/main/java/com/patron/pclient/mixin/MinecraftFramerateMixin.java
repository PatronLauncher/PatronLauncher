//#if MC < 1.21.2
//$ package com.patron.pclient.mixin;
//$
//$ import com.patron.pclient.config.PClientConfig;
//$ import com.patron.pclient.platform.Hooks;
//$ import com.patron.pclient.platform.WarmStart;
//$ import net.minecraft.client.Minecraft;
//$ import org.spongepowered.asm.mixin.Mixin;
//$ import org.spongepowered.asm.mixin.injection.At;
//$ import org.spongepowered.asm.mixin.injection.Inject;
//$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//$
//$ /** 1.21.2 öncesi kare hızı sınırı Minecraft.getFramerateLimit'te: FramerateLimitTrackerMixin ile aynı kurallar. */
//$ @Mixin(Minecraft.class)
//$ public abstract class MinecraftFramerateMixin {
//$ 	@Inject(method = "getFramerateLimit", at = @At("RETURN"), cancellable = true)
//$ 	private void pclient$limit(CallbackInfoReturnable<Integer> cir) {
//$ 		Minecraft mc = (Minecraft) (Object) this;
//$ 		if (mc.level == null && mc.screen != null)
//#if MC >= 1.19
//$ 			cir.setReturnValue(Hooks.menuFramerate(mc.options.framerateLimit().get(), mc.getWindow().getRefreshRate()));
//#elif MC >= 1.15
//$ 			cir.setReturnValue(Hooks.menuFramerate(mc.options.framerateLimit, mc.getWindow().getRefreshRate()));
//#else
//$ 			cir.setReturnValue(Hooks.menuFramerate(mc.options.framerateLimit, com.patron.pclient.fabric.Mc.refreshRate()));
//#endif
//$ 		if (WarmStart.hidden()) {
//$ 			cir.setReturnValue(WarmStart.HIDDEN_FPS);
//$ 			return;
//$ 		}
//$ 		PClientConfig c = PClientConfig.get();
//$ 		if (c.backgroundFpsLimit && !mc.isWindowActive()) cir.setReturnValue(Math.min(cir.getReturnValueI(), c.backgroundFps));
//$ 	}
//$ }
//#endif
