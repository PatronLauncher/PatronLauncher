package com.patron.pclient.lf.mixin;

//#if MC < 1.12
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
//#endif
import com.patron.pclient.modules.InterfaceModules;
import net.minecraft.client.render.WorldRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

/** Baktığın bloğun çerçevesi: renk ve kalınlık (Minecraft siyah, %40 saydam, 2 piksel çizer). */
@Mixin(WorldRenderer.class)
public abstract class WorldRendererMixin {
	@org.spongepowered.asm.mixin.injection.Inject(method = "renderEntities", at = @At("HEAD"))
	private void pclient$cullStart(net.minecraft.entity.Entity camera, net.minecraft.client.render.CameraView view, float tickDelta, org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
		com.patron.pclient.lf.Cull189.begin();
	}

	@org.spongepowered.asm.mixin.injection.Inject(method = "renderEntities", at = @At("RETURN"))
	private void pclient$cullEnd(net.minecraft.entity.Entity camera, net.minecraft.client.render.CameraView view, float tickDelta, org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
		com.patron.pclient.lf.Cull189.end();
	}

	/** Oyuncuların petleri: ışık haritası kapanmadan önce. */
	@org.spongepowered.asm.mixin.injection.Inject(method = "renderEntities", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/GameRenderer;disableLightmap()V"))
	private void pclient$pets(net.minecraft.entity.Entity camera, net.minecraft.client.render.CameraView view, float tickDelta, org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
		com.patron.pclient.lf.Pets189.draw(camera, tickDelta);
	}

	//#if MC >= 1.12
	//$ @ModifyArg(method = "drawBlockOutline", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/platform/GlStateManager;method_12304(F)V"))
	//$ private float pclient$width(float width) {
	//$ 	return InterfaceModules.BlockOutline.active() ? InterfaceModules.BlockOutline.width() : width;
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
	@ModifyArg(method = "drawBlockOutline", at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/GL11;glLineWidth(F)V", remap = false))
	private float pclient$width(float width) {
		return InterfaceModules.BlockOutline.active() ? InterfaceModules.BlockOutline.width() : width;
	}

	@WrapOperation(method = "drawBlockOutline", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/platform/GlStateManager;color(FFFF)V"))
	private void pclient$color(float r, float g, float b, float a, Operation<Void> original) {
		if (!InterfaceModules.BlockOutline.active()) {
			original.call(r, g, b, a);
			return;
		}
		int c = InterfaceModules.BlockOutline.color();
		original.call((c >> 16 & 255) / 255f, (c >> 8 & 255) / 255f, (c & 255) / 255f, (c >>> 24) / 255f);
	}
	//#endif
}
