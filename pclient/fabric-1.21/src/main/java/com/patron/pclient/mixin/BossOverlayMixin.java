//#if MC < 1.21.6
//$ package com.patron.pclient.mixin;
//$
//$ import com.patron.pclient.modules.InterfaceModules;
//$ import net.minecraft.client.gui.GuiGraphics;
//$ import net.minecraft.client.gui.components.BossHealthOverlay;
//$ import org.spongepowered.asm.mixin.Mixin;
//$ import org.spongepowered.asm.mixin.Unique;
//$ import org.spongepowered.asm.mixin.injection.At;
//$ import org.spongepowered.asm.mixin.injection.Inject;
//$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//$
//$ /** Boss çubuğu modülü (gizle / ölçekle) 1.21.6 öncesinde: çubuk BossHealthOverlay.render içinde çizilir. */
//$ @Mixin(BossHealthOverlay.class)
//$ public abstract class BossOverlayMixin {
//$ 	@Unique private boolean pclient$scaled;
//$
//$ 	@Inject(method = "render", at = @At("HEAD"), cancellable = true)
//#if MC >= 1.20
//$ 	private void pclient$start(GuiGraphics graphics, CallbackInfo ci) {
//#elif MC >= 1.16
//$ 	private void pclient$start(com.mojang.blaze3d.vertex.PoseStack pose, CallbackInfo ci) {
//$ 		GuiGraphics graphics = GuiGraphics.of(pose);
//#else
//$ 	private void pclient$start(CallbackInfo ci) {
//$ 		GuiGraphics graphics = GuiGraphics.of(com.patron.pclient.legacy.PoseStack.GL);
//#endif
//$ 		if (InterfaceModules.BossBar.hidden()) ci.cancel();
//$ 		else pclient$scaled = InterfaceModules.BossBar.begin(graphics);
//$ 	}
//$
//$ 	@Inject(method = "render", at = @At("RETURN"))
//#if MC >= 1.20
//$ 	private void pclient$end(GuiGraphics graphics, CallbackInfo ci) {
//#elif MC >= 1.16
//$ 	private void pclient$end(com.mojang.blaze3d.vertex.PoseStack pose, CallbackInfo ci) {
//$ 		GuiGraphics graphics = GuiGraphics.of(pose);
//#else
//$ 	private void pclient$end(CallbackInfo ci) {
//$ 		GuiGraphics graphics = GuiGraphics.of(com.patron.pclient.legacy.PoseStack.GL);
//#endif
//$ 		if (pclient$scaled) com.patron.pclient.fabric.Pose2D.pop(graphics);
//$ 		pclient$scaled = false;
//$ 	}
//$ }
//#endif
