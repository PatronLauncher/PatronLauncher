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
import com.patron.pclient.modules.InterfaceModules;
import org.spongepowered.asm.mixin.Unique;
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
		com.patron.pclient.lf.DevBench189.frame();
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

	@Unique private boolean pclient$scoreboardScaled, pclient$bossScaled;

	@Inject(method = "renderScoreboardObjective", at = @At("HEAD"), cancellable = true)
	private void pclient$scoreboard(net.minecraft.scoreboard.ScoreboardObjective objective, net.minecraft.client.util.Window window, CallbackInfo ci) {
		if (InterfaceModules.Scoreboard.hidden()) ci.cancel();
		else pclient$scoreboardScaled = InterfaceModules.Scoreboard.begin();
	}

	@Inject(method = "renderScoreboardObjective", at = @At("RETURN"))
	private void pclient$scoreboardEnd(net.minecraft.scoreboard.ScoreboardObjective objective, net.minecraft.client.util.Window window, CallbackInfo ci) {
		if (pclient$scoreboardScaled) GlStateManager.popMatrix();
		pclient$scoreboardScaled = false;
	}

	//#if MC >= 1.12
	//$ /** 1.12.2'de boss çubukları ayrı bir sınıfta çizilir; HUD çizimindeki çağrısı sarılır. */
	//$ @org.spongepowered.asm.mixin.injection.Redirect(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/hud/BossBarHud;render()V"))
	//$ private void pclient$boss(net.minecraft.client.gui.hud.BossBarHud bars) {
	//$ 	if (InterfaceModules.BossBar.hidden()) return;
	//$ 	boolean scaled = InterfaceModules.BossBar.begin();
	//$ 	bars.render();
	//$ 	if (scaled) GlStateManager.popMatrix();
	//$ }
	//#else
	@Inject(method = "renderBossBar", at = @At("HEAD"), cancellable = true)
	private void pclient$boss(CallbackInfo ci) {
		if (InterfaceModules.BossBar.hidden()) ci.cancel();
		else pclient$bossScaled = InterfaceModules.BossBar.begin();
	}

	@Inject(method = "renderBossBar", at = @At("RETURN"))
	private void pclient$bossEnd(CallbackInfo ci) {
		if (pclient$bossScaled) GlStateManager.popMatrix();
		pclient$bossScaled = false;
	}
	//#endif

	@Inject(method = "renderVignetteOverlay", at = @At("HEAD"), cancellable = true)
	private void pclient$vignette(float brightness, net.minecraft.client.util.Window window, CallbackInfo ci) {
		if (InterfaceModules.ScreenEffects.hideVignette()) ci.cancel();
	}

	/** Portal katmanı (yarn adı "renderNausea", Minecraft'ın portal dokusunu çizer). */
	@Inject(method = "renderNausea", at = @At("HEAD"), cancellable = true)
	private void pclient$portal(float strength, net.minecraft.client.util.Window window, CallbackInfo ci) {
		if (InterfaceModules.ScreenEffects.hidePortal()) ci.cancel();
	}
}
