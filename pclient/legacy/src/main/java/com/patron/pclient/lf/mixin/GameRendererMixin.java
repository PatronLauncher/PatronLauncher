package com.patron.pclient.lf.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.patron.pclient.lf.World189;
import com.patron.pclient.platform.Hooks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Yakınlaştırma (FOV), hasar sarsıntısı, serbest bakış, fullbright ve iz düşüm için karenin ara değeri.
 * Redirect kullanılmaz: aynı yeri değiştiren başka bir mod (ör. AxolotlClient) varken oyun açılmıyordu.
 */
@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
	@Unique private float pclient$yaw, pclient$pitch, pclient$prevYaw, pclient$prevPitch;
	@Unique private Entity pclient$swapped;

	@Inject(method = "renderWorld(FJ)V", at = @At("HEAD"))
	private void pclient$frame(float tickDelta, long limit, CallbackInfo ci) { World189.tickDelta = tickDelta; }

	@Inject(method = "getFov", at = @At("RETURN"), cancellable = true)
	private void pclient$zoom(float tickDelta, boolean changingFov, CallbackInfoReturnable<Float> cir) {
		cir.setReturnValue(Hooks.zoomFov(cir.getReturnValueF()));
	}

	@Inject(method = "bobViewWhenHurt", at = @At("HEAD"), cancellable = true)
	private void pclient$hurt(float tickDelta, CallbackInfo ci) {
		if (!Hooks.cameraShake()) ci.cancel();
	}

	/** Serbest bakışta fare hareketi oyuncuyu döndürmez, kamerayı döndürür. */
	@WrapOperation(method = "render(FJ)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/player/ClientPlayerEntity;increaseTransforms(FF)V"), require = 2)
	private void pclient$turn(net.minecraft.entity.player.ClientPlayerEntity player, float dx, float dy, Operation<Void> original) {
		if (!Hooks.freelookTurn(dx, dy)) original.call(player, dx, dy);
	}

	/** Kamera yerleşirken varlığın bakışı geçici olarak serbest bakış açısı olur; sonra geri alınır. */
	@Inject(method = "transformCamera", at = @At("HEAD"))
	private void pclient$freelookStart(float tickDelta, CallbackInfo ci) {
		Entity e = MinecraftClient.getInstance().getCameraEntity();
		if (e == null || !Hooks.freelook()) return;
		pclient$swapped = e;
		pclient$yaw = e.yaw;
		pclient$pitch = e.pitch;
		pclient$prevYaw = e.prevYaw;
		pclient$prevPitch = e.prevPitch;
		e.yaw = e.prevYaw = Hooks.freelookYaw();
		e.pitch = e.prevPitch = Hooks.freelookPitch();
	}

	@Inject(method = "transformCamera", at = @At("RETURN"))
	private void pclient$freelookEnd(float tickDelta, CallbackInfo ci) {
		Entity e = pclient$swapped;
		if (e == null) return;
		pclient$swapped = null;
		e.yaw = pclient$yaw;
		e.pitch = pclient$pitch;
		e.prevYaw = pclient$prevYaw;
		e.prevPitch = pclient$prevPitch;
	}

	/** Fullbright: ışık haritası parlaklığı (gamma) yükseltilir. */
	@ModifyExpressionValue(method = "updateLightmap", at = @At(value = "FIELD", target = "Lnet/minecraft/client/option/GameOptions;gamma:F"))
	private float pclient$gamma(float gamma) {
		float boost = Hooks.fullbright();
		return boost > 0 ? Math.max(gamma, boost * 15f) : gamma;
	}

	/** Bulantı ve portal titreşimi (görüntünün eğilip dalgalanması) kapatılır; etki oyunda sürer. */
	@ModifyExpressionValue(method = "setupCamera", at = @At(value = "FIELD", target = "Lnet/minecraft/entity/player/ClientPlayerEntity;timeInPortal:F"))
	private float pclient$nausea(float time) {
		return com.patron.pclient.modules.InterfaceModules.ScreenEffects.hideNausea() ? 0f : time;
	}

	@ModifyExpressionValue(method = "setupCamera", at = @At(value = "FIELD", target = "Lnet/minecraft/entity/player/ClientPlayerEntity;lastTimeInPortal:F"))
	private float pclient$nauseaLast(float time) {
		return com.patron.pclient.modules.InterfaceModules.ScreenEffects.hideNausea() ? 0f : time;
	}
	//#if MC >= 1.12

	//$ /** Ölümsüzlük totemi canlandırması. */
	//$ @Inject(method = "method_13845", at = @At("HEAD"), cancellable = true)
	//$ private void pclient$totem(int x, int y, float tickDelta, CallbackInfo ci) {
	//$ 	if (com.patron.pclient.modules.InterfaceModules.ScreenEffects.hideTotem()) ci.cancel();
	//$ }
	//#endif

	/** Hayalet yapı (Yapı Atölyesi) ve chunk sınırları (1.8.9'da F3+G yok) varlıklardan sonra çizilir. */
	@Inject(method = "renderWorld(IFJ)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/WorldRenderer;renderEntities(Lnet/minecraft/entity/Entity;Lnet/minecraft/client/render/CameraView;F)V", shift = At.Shift.AFTER))
	private void pclient$chunkBorders(int pass, float tickDelta, long limit, CallbackInfo ci) {
		com.patron.pclient.lf.Ghost189.draw(tickDelta);
		//#if MC < 1.12
		World189.renderChunkBorders();
		//#endif
	}
}
