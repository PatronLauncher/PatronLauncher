package com.patron.pclient.lf.mixin;

import com.mojang.blaze3d.platform.GlStateManager;
import com.patron.pclient.gui.HudEditorScreen;
import com.patron.pclient.gui.MessageToasts;
import com.patron.pclient.lf.Gfx189;
import com.patron.pclient.lf.HostScreen189;
import com.patron.pclient.module.ModuleManager;
import com.patron.pclient.platform.Hooks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.hud.InGameHud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** PClient HUD modülleri ve mesaj bildirimleri oyunun HUD'ından sonra çizilir. */
@Mixin(InGameHud.class)
public abstract class InGameHudMixin {
	@Inject(method = "render", at = @At("TAIL"))
	private void pclient$hud(float delta, CallbackInfo ci) {
		MinecraftClient mc = MinecraftClient.getInstance();
		boolean editing = mc.currentScreen instanceof HostScreen189 && ((HostScreen189) mc.currentScreen).screen() instanceof HudEditorScreen;
		boolean hud = mc.player != null && !editing && !mc.options.hudHidden;
		Gfx189 gfx = Gfx189.INSTANCE;
		GlStateManager.enableBlend();
		gfx.drawFixed(() -> {
			if (hud) ModuleManager.renderHud(gfx);
			MessageToasts.render(gfx);
		});
		GlStateManager.color(1f, 1f, 1f, 1f);
	}

	/** Özel nişangah açıkken oyunun nişangahı çizilmez. */
	//#if MC >= 1.12
	//$ @Inject(method = "method_12164", at = @At("HEAD"), cancellable = true)
	//$ private void pclient$crosshair(float tickDelta, net.minecraft.client.util.Window window, org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
	//$ 	if (Hooks.customCrosshair()) ci.cancel();
	//$ }
	//#else
	@Inject(method = "showCrosshair", at = @At("HEAD"), cancellable = true)
	private void pclient$crosshair(CallbackInfoReturnable<Boolean> cir) {
		if (Hooks.customCrosshair()) cir.setReturnValue(false);
	}
	//#endif
}
