package com.patron.pclient.lf.mixin;

import com.patron.pclient.modules.InterfaceModules;
import com.patron.pclient.modules.PClientBadge;
import com.patron.pclient.platform.Hooks;
import com.patron.pclient.lf.Text189;
import net.minecraft.client.gui.hud.ChatHud;
import net.minecraft.text.LiteralText;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Sohbet: zaman damgası, PClient rozeti, tekrar birleştirme, anılma vurgusu ve uzun geçmiş. */
@Mixin(ChatHud.class)
public abstract class ChatHudMixin {
	@ModifyVariable(method = "addMessage(Lnet/minecraft/text/Text;IIZ)V", at = @At("HEAD"), argsOnly = true, ordinal = 0)
	private Text pclient$message(Text message, Text same, int id, int ticks, boolean refresh) {
		// Pencere yeniden boyutlanınca satırlar yeniden eklenir; o zaman yeniden süslenmez.
		if (refresh) return message;
		int repeat = InterfaceModules.ChatPlus.repeatOf(message);
		Text decorated = InterfaceModules.ChatPlus.decorate(PClientBadge.chat(message), repeat);
		String time = Hooks.chatTimePrefix();
		if (time == null || decorated == null) return decorated;
		return new LiteralText(time).setStyle(new Style().setFormatting(Text189.nearest(Hooks.chatTimeColor()))).append(decorated.copy());
	}

	@ModifyConstant(method = "addMessage(Lnet/minecraft/text/Text;IIZ)V", constant = @Constant(intValue = 100))
	private int pclient$history(int vanilla) { return InterfaceModules.ChatPlus.historyLimit(); }
}
