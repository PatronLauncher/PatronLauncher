package com.patron.pclient.mixin;

import com.patron.pclient.gui.VanillaMenus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Ana menü ve ESC menüsü açılırken PClient ekranlarını devreye sokar (1.21.11: ekranı Minecraft.setScreen açar). */
@Mixin(Minecraft.class)
public abstract class GuiMixin {
	@ModifyVariable(method = "setScreen", at = @At("HEAD"), argsOnly = true)
	private Screen pclient$replaceMenus(Screen screen) {
		return VanillaMenus.replace(screen);
	}
}
