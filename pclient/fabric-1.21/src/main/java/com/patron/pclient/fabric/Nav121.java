package com.patron.pclient.fabric;

import com.patron.pclient.gui.ComingSoonScreen;
import com.patron.pclient.gui.HudEditorScreen;
import com.patron.pclient.gui.ModulesScreen;
import com.patron.pclient.gui.Nav;
import com.patron.pclient.gui.PClientFriendsScreen;
import com.patron.pclient.gui.PClientHomeScreen;
import com.patron.pclient.gui.PClientModrinthScreen;
import com.patron.pclient.gui.PClientModsScreen;
import com.patron.pclient.gui.PClientMusicScreen;
import com.patron.pclient.gui.PClientThemesScreen;
import com.patron.pclient.gui.PClientTitleScreen;
import com.patron.pclient.module.ModuleManager;
import com.patron.pclient.modules.SoonModule;
import net.minecraft.client.Minecraft;
//#if MC >= 1.20.5
import net.minecraft.client.gui.screens.options.OptionsScreen;
//#else
//$ import net.minecraft.client.gui.screens.OptionsScreen;
//#endif

/** Nav kimliklerinin Minecraft 1.21.11 karşılıkları (henüz çekirdeğe taşınmamış ekranlar burada oluşturulur). */
final class Nav121 {
	private Nav121() {}

	static void register() {
		Nav.register("title", p -> new PClientTitleScreen());
		Nav.register("home", p -> new PClientHomeScreen());
		Nav.register("modules", p -> new ModulesScreen(ModulesScreen.Tab.MODULES));
		Nav.register("settings", p -> new ModulesScreen(ModulesScreen.Tab.SETTINGS));
		Nav.register("hud", HudEditorScreen::new);
		Nav.register("friends", PClientFriendsScreen::new);
		Nav.register("music", PClientMusicScreen::new);
		Nav.register("themes", PClientThemesScreen::new);
		Nav.register("mods", PClientModsScreen::new);
		Nav.register("modrinth", p -> new PClientModrinthScreen(p));
		// "Yakında" sayfaları modül kimliğiyle açılır (alt çubuk ve modül kartları).
		for (String soon : new String[] { "schematics", "replay", "cosmetics" })
			Nav.register(soon, p -> new ComingSoonScreen((SoonModule) ModuleManager.byId(soon), p));
		Nav.register("minecraft", p -> Screens121.wrap(new OptionsScreen(Screens121.unwrap(p), Minecraft.getInstance().options)));
	}
}
