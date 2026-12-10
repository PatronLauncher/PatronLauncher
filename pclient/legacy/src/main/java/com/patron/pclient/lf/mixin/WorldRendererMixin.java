package com.patron.pclient.lf.mixin;

import com.mojang.blaze3d.platform.GlStateManager;
import com.patron.pclient.modules.InterfaceModules;
import net.minecraft.client.render.WorldRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

/** Baktığın bloğun çerçevesi: renk ve kalınlık (Minecraft siyah, %40 saydam, 2 piksel çizer). */
@Mixin(WorldRenderer.class)
public abstract class WorldRendererMixin {
	//#if MC >= 1.12
	//$ @Redirect(method = "drawBlockOutline", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/platform/GlStateManager;method_12304(F)V"))
	//$ private void pclient$width(float width) {
	//$ 	GlStateManager.method_12304(InterfaceModules.BlockOutline.active() ? InterfaceModules.BlockOutline.width() : width);
	//$ }
	//$
	//$ @ModifyArgs(method = "drawBlockOutline", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/WorldRenderer;drawBox(Lnet/minecraft/util/math/Box;FFFF)V"))
	//$ private void pclient$color(Args args) {
	//$ 	if (!InterfaceModules.BlockOutline.active()) return;
	//$ 	int c = InterfaceModules.BlockOutline.color();
	//$ 	args.set(1, (c >> 16 & 255) / 255f);
	//$ 	args.set(2, (c >> 8 & 255) / 255f);
	//$ 	args.set(3, (c & 255) / 255f);
	//$ 	args.set(4, (c >>> 24) / 255f);
	//$ }
	//#else
	@Redirect(method = "drawBlockOutline", at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/GL11;glLineWidth(F)V", remap = false))
	private void pclient$width(float width) {
		org.lwjgl.opengl.GL11.glLineWidth(InterfaceModules.BlockOutline.active() ? InterfaceModules.BlockOutline.width() : width);
	}

	@Redirect(method = "drawBlockOutline", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/platform/GlStateManager;color(FFFF)V"))
	private void pclient$color(float r, float g, float b, float a) {
		if (!InterfaceModules.BlockOutline.active()) {
			GlStateManager.color(r, g, b, a);
			return;
		}
		int c = InterfaceModules.BlockOutline.color();
		GlStateManager.color((c >> 16 & 255) / 255f, (c >> 8 & 255) / 255f, (c & 255) / 255f, (c >>> 24) / 255f);
	}
	//#endif
}
