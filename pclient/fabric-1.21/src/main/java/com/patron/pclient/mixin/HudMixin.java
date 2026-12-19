package com.patron.pclient.mixin;

import com.patron.pclient.module.ModuleManager;
import com.patron.pclient.modules.InterfaceModules;
//#if MC >= 1.21
import net.minecraft.client.DeltaTracker;
//#endif
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.Gui;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.scores.Objective;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** PClient HUD öğeleri sohbetin altına, oyun HUD'unun üstüne çizilir. F1 ile gizlenir. */
@Mixin(Gui.class)
public abstract class HudMixin {
	//#if MC >= 1.21.6
	@Inject(
		method = "render",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/Gui;renderChat(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/DeltaTracker;)V")
	)
	//#elif MC >= 1.21
	//$ // 1.21.6 öncesi HUD katmanlı çizilir (LayeredDraw); sohbet katmanının başı aynı noktadır.
	//$ @Inject(method = "renderChat", at = @At("HEAD"))
	//#elif MC >= 1.20
	//$ // 1.21 öncesi sohbet Gui.render içinde doğrudan çizilir; aynı nokta sohbet çağrısının hemen öncesi.
	//$ @Inject(method = "render", at = @At(value = "INVOKE",
	//$ 	target = "Lnet/minecraft/client/gui/components/ChatComponent;render(Lnet/minecraft/client/gui/GuiGraphics;III)V"))
	//#elif MC >= 1.19
	//$ @Inject(method = "render", at = @At(value = "INVOKE",
	//$ 	target = "Lnet/minecraft/client/gui/components/ChatComponent;render(Lcom/mojang/blaze3d/vertex/PoseStack;III)V"))
	//#elif MC >= 1.16
	//$ @Inject(method = "render", at = @At(value = "INVOKE",
	//$ 	target = "Lnet/minecraft/client/gui/components/ChatComponent;render(Lcom/mojang/blaze3d/vertex/PoseStack;I)V"))
	//#else
	//$ @Inject(method = "render", at = @At(value = "INVOKE",
	//$ 	target = "Lnet/minecraft/client/gui/components/ChatComponent;render(I)V"))
	//#endif
	//#if MC >= 1.21
	private void pclient$hud(GuiGraphics graphics, DeltaTracker delta, CallbackInfo ci) {
	//#elif MC >= 1.20
	//$ private void pclient$hud(GuiGraphics graphics, float delta, CallbackInfo ci) {
	//#elif MC >= 1.19
	//$ private void pclient$hud(com.mojang.blaze3d.vertex.PoseStack pose, float delta, CallbackInfo ci) {
	//$ 	GuiGraphics graphics = GuiGraphics.of(pose);
	//#elif MC >= 1.16
	//$ private void pclient$hud(com.mojang.blaze3d.vertex.PoseStack pose, float delta, CallbackInfo ci) {
	//$ 	// 1.19 öncesi bu noktada yığın sohbet için ekranın altına kaydırılmıştır; HUD kendi temiz yığınıyla çizilir (1.17 öncesi GL yığını aşağıda).
	//$ 	GuiGraphics graphics = GuiGraphics.of(new com.mojang.blaze3d.vertex.PoseStack());
	//#else
	//$ private void pclient$hud(float delta, CallbackInfo ci) {
	//$ 	// 1.16 öncesi dönüşüm GL yığınındadır.
	//$ 	GuiGraphics graphics = GuiGraphics.of(com.patron.pclient.legacy.PoseStack.GL);
	//#endif
		// Oyuncu yokken ya da HUD düzenleyicisi açıkken (öğeleri düzenleyici çizer) HUD çizilmez.
		net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
		// HUD, PClient ekranları gibi sabit ölçekte çizilir: arayüz ölçeği büyüyünce öğeler birbirine binmez.
		com.patron.pclient.fabric.Gfx121 gfx = com.patron.pclient.fabric.Gfx121.of(graphics);
		boolean hud = mc.player != null && !(mc.screen instanceof com.patron.pclient.fabric.HostScreen h && h.screen() instanceof com.patron.pclient.gui.HudEditorScreen);
		// 1.17 öncesi Minecraft sohbet için GL yığınını ekranın altına (yükseklik - 48) kaydırmıştır; HUD için geri alınır.
		//#if MC >= 1.15 && MC < 1.17
		//$ com.mojang.blaze3d.systems.RenderSystem.pushMatrix();
		//$ com.mojang.blaze3d.systems.RenderSystem.translatef(0, 48 - mc.getWindow().getGuiScaledHeight(), 0);
		//#elif MC < 1.15
		//$ com.mojang.blaze3d.platform.GlStateManager.pushMatrix();
		//$ com.mojang.blaze3d.platform.GlStateManager.translatef(0, 48 - mc.window.getGuiScaledHeight(), 0);
		//#endif
		gfx.drawFixed(() -> {
			if (hud) ModuleManager.renderHud(gfx);
			com.patron.pclient.gui.MessageToasts.render(gfx);
		});
		//#if MC >= 1.15 && MC < 1.17
		//$ com.mojang.blaze3d.systems.RenderSystem.popMatrix();
		//#elif MC < 1.15
		//$ com.mojang.blaze3d.platform.GlStateManager.popMatrix();
		//#endif
	}

	/** Özel nişangah açıkken Minecraft'ın nişangahı çizilmez. */
	@Inject(method = "renderCrosshair", at = @At("HEAD"), cancellable = true)
	//#if MC >= 1.21
	private void pclient$crosshair(GuiGraphics graphics, DeltaTracker delta, CallbackInfo ci) {
	//#elif MC >= 1.20
	//$ private void pclient$crosshair(GuiGraphics graphics, CallbackInfo ci) {
	//#elif MC >= 1.16
	//$ private void pclient$crosshair(com.mojang.blaze3d.vertex.PoseStack pose, CallbackInfo ci) {
	//#else
	//$ private void pclient$crosshair(CallbackInfo ci) {
	//#endif
		if (com.patron.pclient.platform.Hooks.customCrosshair()) ci.cancel();
	}

	@Unique private boolean pclient$scoreboardScaled, pclient$bossScaled;

	@Inject(method = "displayScoreboardSidebar", at = @At("HEAD"), cancellable = true)
	//#if MC >= 1.20
	private void pclient$scoreboardStart(GuiGraphics graphics, Objective objective, CallbackInfo ci) {
	//#elif MC >= 1.16
	//$ private void pclient$scoreboardStart(com.mojang.blaze3d.vertex.PoseStack pose, Objective objective, CallbackInfo ci) {
	//$ 	GuiGraphics graphics = GuiGraphics.of(pose);
	//#else
	//$ private void pclient$scoreboardStart(Objective objective, CallbackInfo ci) {
	//$ 	GuiGraphics graphics = GuiGraphics.of(com.patron.pclient.legacy.PoseStack.GL);
	//#endif
		if (InterfaceModules.Scoreboard.hidden()) ci.cancel();
		else pclient$scoreboardScaled = InterfaceModules.Scoreboard.begin(graphics);
	}

	@Inject(method = "displayScoreboardSidebar", at = @At("RETURN"))
	//#if MC >= 1.20
	private void pclient$scoreboardEnd(GuiGraphics graphics, Objective objective, CallbackInfo ci) {
	//#elif MC >= 1.16
	//$ private void pclient$scoreboardEnd(com.mojang.blaze3d.vertex.PoseStack pose, Objective objective, CallbackInfo ci) {
	//$ 	GuiGraphics graphics = GuiGraphics.of(pose);
	//#else
	//$ private void pclient$scoreboardEnd(Objective objective, CallbackInfo ci) {
	//$ 	GuiGraphics graphics = GuiGraphics.of(com.patron.pclient.legacy.PoseStack.GL);
	//#endif
		if (pclient$scoreboardScaled) com.patron.pclient.fabric.Pose2D.pop(graphics);
		pclient$scoreboardScaled = false;
	}

	// Boss çubuğu 1.21.6'dan önce Gui'de ayrı yöntem değil; eski sürümlerde BossOverlayMixin.
	//#if MC >= 1.21.6
	@Inject(method = "renderBossOverlay", at = @At("HEAD"), cancellable = true)
	private void pclient$bossStart(GuiGraphics graphics, DeltaTracker delta, CallbackInfo ci) {
		if (InterfaceModules.BossBar.hidden()) ci.cancel();
		else pclient$bossScaled = InterfaceModules.BossBar.begin(graphics);
	}

	@Inject(method = "renderBossOverlay", at = @At("RETURN"))
	private void pclient$bossEnd(GuiGraphics graphics, DeltaTracker delta, CallbackInfo ci) {
		if (pclient$bossScaled) com.patron.pclient.fabric.Pose2D.pop(graphics);
		pclient$bossScaled = false;
	}
	//#endif

	@Inject(method = "renderVignette", at = @At("HEAD"), cancellable = true)
	//#if MC >= 1.20
	private void pclient$vignette(GuiGraphics graphics, Entity camera, CallbackInfo ci) {
	//#elif MC >= 1.19
	//$ private void pclient$vignette(com.mojang.blaze3d.vertex.PoseStack pose, Entity camera, CallbackInfo ci) {
	//#else
	//$ private void pclient$vignette(Entity camera, CallbackInfo ci) {
	//#endif
		if (!InterfaceModules.ScreenEffects.hideVignette()) return;
		ci.cancel();
		//#if MC < 1.15
		//$ // Vinyet çizimi biterken derinlik testini geri açar; açılmazsa envanterdeki oyuncu modeli iç içe çizilir.
		//$ com.patron.pclient.legacy.RenderSystem.enableDepthTest();
		//$ com.patron.pclient.legacy.RenderSystem.defaultBlendFunc();
		//#endif
	}

	@Inject(method = "renderPortalOverlay", at = @At("HEAD"), cancellable = true)
	//#if MC >= 1.20
	private void pclient$portal(GuiGraphics graphics, float alpha, CallbackInfo ci) {
	//#elif MC >= 1.19
	//$ private void pclient$portal(com.mojang.blaze3d.vertex.PoseStack pose, float alpha, CallbackInfo ci) {
	//#else
	//$ private void pclient$portal(float alpha, CallbackInfo ci) {
	//#endif
		if (InterfaceModules.ScreenEffects.hidePortal()) ci.cancel();
	}

	// Bulantının yeşil katmanı 1.21.2 öncesinde GameRenderer'dadır; bükülmeyi de GameRendererMixin gizler.
	//#if MC >= 1.21.2
	@Inject(method = "renderConfusionOverlay", at = @At("HEAD"), cancellable = true)
	private void pclient$nausea(GuiGraphics graphics, float strength, CallbackInfo ci) {
		if (InterfaceModules.ScreenEffects.hideNausea()) ci.cancel();
	}
	//#endif
}
