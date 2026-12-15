package com.patron.pclient.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.patron.pclient.modules.InterfaceModules;
import java.util.List;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.GuiMessage;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Sohbet süslemeleri: saat, tekrarları birleştirme, adın geçince vurgu ve uzun geçmiş. */
@Mixin(ChatComponent.class)
public abstract class ChatComponentMixin {
	@Shadow @Final private List<GuiMessage> allMessages;

	//#if MC >= 1.20.5
	@Shadow private void refreshTrimmedMessages() {}
	//#elif MC >= 1.19
	//$ @Shadow private void refreshTrimmedMessage() {}
	//$
	//$ private void refreshTrimmedMessages() { refreshTrimmedMessage(); }
	//#else
	//$ @Shadow public abstract void rescaleChat();
	//$
	//$ private void refreshTrimmedMessages() { rescaleChat(); }
	//#endif

	//#if MC >= 1.19
	@ModifyVariable(
		method = "addMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;Lnet/minecraft/client/GuiMessageTag;)V",
		at = @At("HEAD"), argsOnly = true, ordinal = 0)
	//#else
	//$ // 1.19 öncesi: her yeni ileti (kimlikli olanlar dahil) bu özel addMessage'dan geçer; yeniden ölçekleme geçmez.
	//$ @ModifyVariable(method = "addMessage(Lnet/minecraft/network/chat/Component;I)V", at = @At("HEAD"), argsOnly = true, ordinal = 0)
	//#endif
	private Component pclient$timestamp(Component message) {
		int repeat = InterfaceModules.ChatPlus.repeatOf(message);
		if (repeat > 1 && !allMessages.isEmpty()) {
			allMessages.remove(0);
			refreshTrimmedMessages();
		}
		// Rozet önce eklenir; saat damgasındaki ":" gönderen kısmını şaşırtmasın.
		Component badged = com.patron.pclient.modules.PClientBadge.chat(message);
		Component decorated = InterfaceModules.ChatPlus.decorate(badged, repeat);
		String time = com.patron.pclient.platform.Hooks.chatTimePrefix();
		return time == null || decorated == null ? decorated : Component.literal(time).withStyle(s -> s.withColor(com.patron.pclient.fabric.Mc.rgb(com.patron.pclient.platform.Hooks.chatTimeColor()))).append(decorated.copy());
	}

	//#if MC >= 1.20.5
	@ModifyExpressionValue(method = {"addMessageToDisplayQueue", "addMessageToQueue"}, at = @At(value = "CONSTANT", args = "intValue=100"))
	//#elif MC >= 1.19
	//$ // 1.20.5 öncesi iki sınır da tek özel addMessage içinde.
	//$ @ModifyExpressionValue(method = "addMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;ILnet/minecraft/client/GuiMessageTag;Z)V",
	//$ 	at = @At(value = "CONSTANT", args = "intValue=100"))
	//#else
	//$ @ModifyExpressionValue(method = "addMessage(Lnet/minecraft/network/chat/Component;IIZ)V", at = @At(value = "CONSTANT", args = "intValue=100"))
	//#endif
	private int pclient$history(int vanilla) { return InterfaceModules.ChatPlus.historyLimit(); }
}
