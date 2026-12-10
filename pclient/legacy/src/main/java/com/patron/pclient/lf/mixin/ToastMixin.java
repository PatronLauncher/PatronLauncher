package com.patron.pclient.lf.mixin;

import com.patron.pclient.modules.InterfaceModules;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Bildirim gizleme. 1.12.2: bildirim yöneticisi (yarn adı class_3264) türüne göre süzer. 1.8.9: yalnızca
 * başarım bildirimi vardır; "başarım kazanıldı" ilerleme, "başarım bilgisi" eğitim ipucu sayılır.
 */
//#if MC >= 1.12
//$ @Mixin(net.minecraft.class_3264.class)
//#else
@Mixin(net.minecraft.client.gui.AchievementNotification.class)
//#endif
public abstract class ToastMixin {
	//#if MC >= 1.12
	//$ @Inject(method = "method_14491", at = @At("HEAD"), cancellable = true)
	//$ private void pclient$toast(net.minecraft.class_3262 toast, CallbackInfo ci) {
	//$ 	String kind = toast instanceof net.minecraft.class_3258 ? "advancement" : toast instanceof net.minecraft.class_3259 ? "recipe"
	//$ 		: toast instanceof net.minecraft.class_3266 ? "tutorial" : toast instanceof net.minecraft.class_3260 ? "system" : "";
	//$ 	if (InterfaceModules.HideToasts.blocks(kind)) ci.cancel();
	//$ }
	//#else
	@Inject(method = "display", at = @At("HEAD"), cancellable = true)
	private void pclient$achievement(net.minecraft.advancement.Achievement achievement, CallbackInfo ci) {
		if (InterfaceModules.HideToasts.blocks("advancement")) ci.cancel();
	}

	@Inject(method = "displayRaw", at = @At("HEAD"), cancellable = true)
	private void pclient$hint(net.minecraft.advancement.Achievement achievement, CallbackInfo ci) {
		if (InterfaceModules.HideToasts.blocks("tutorial")) ci.cancel();
	}
	//#endif
}
