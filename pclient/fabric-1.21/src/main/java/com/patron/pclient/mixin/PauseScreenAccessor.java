package com.patron.pclient.mixin;

import net.minecraft.client.gui.screens.PauseScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** F3+Esc ile açılan menüsüz duraklatma ekranını ayırt etmek için (showsPauseMenu() 1.20.2'de geldi; alan her sürümde var). */
@Mixin(PauseScreen.class)
public interface PauseScreenAccessor {
	@Accessor("showPauseMenu") boolean pclient$showPauseMenu();
}
