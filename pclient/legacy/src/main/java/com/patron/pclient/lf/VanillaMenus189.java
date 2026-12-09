package com.patron.pclient.lf;

import com.patron.pclient.gui.PClientPauseScreen;
import com.patron.pclient.gui.PClientServersScreen;
import com.patron.pclient.gui.PClientTitleScreen;
import com.patron.pclient.gui.PClientWorldsScreen;
import com.patron.pclient.platform.ScreenRef;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.gui.screen.world.SelectWorldScreen;

/** Minecraft 1.8.9 menülerini PClient karşılıklarıyla değiştirir (ana menü, ESC menüsü, dünya seçimi, sunucu listesi). */
public final class VanillaMenus189 {
	private VanillaMenus189() {}

	/** MinecraftClient.setScreen başında çağrılır; gerekirse yerine PClient ekranı döner. */
	public static Screen replace(Screen screen) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (screen == null) return mc.world == null ? HostScreen189.of(new PClientTitleScreen()) : null;
		// Yalnızca tam vanilla sınıfları değiştirilir; başka modların alt sınıflarına dokunulmaz.
		Class<?> c = screen.getClass();
		if (c == TitleScreen.class) return HostScreen189.of(new PClientTitleScreen());
		if (c == GameMenuScreen.class) return HostScreen189.of(new PClientPauseScreen());
		ScreenRef home = mc.world == null ? new PClientTitleScreen() : null;
		if (c == SelectWorldScreen.class) return HostScreen189.of(new PClientWorldsScreen(home));
		if (c == MultiplayerScreen.class) return HostScreen189.of(new PClientServersScreen(home));
		return screen;
	}
}
