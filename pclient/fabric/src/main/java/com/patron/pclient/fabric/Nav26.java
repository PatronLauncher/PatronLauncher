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
import net.minecraft.client.gui.screens.options.OptionsScreen;

/** Nav kimliklerinin Minecraft 26.3 karşılıkları (henüz çekirdeğe taşınmamış ekranlar burada oluşturulur). */
final class Nav26 {
	private Nav26() {}

	static void register() {
		Nav.register("title", p -> Screens26.wrap(new PClientTitleScreen()));
		Nav.register("home", p -> Screens26.wrap(new PClientHomeScreen()));
		Nav.register("modules", p -> Screens26.wrap(new ModulesScreen(ModulesScreen.Tab.MODULES)));
		Nav.register("settings", p -> Screens26.wrap(new ModulesScreen(ModulesScreen.Tab.SETTINGS)));
		Nav.register("hud", p -> Screens26.wrap(new HudEditorScreen(Screens26.unwrap(p))));
		Nav.register("friends", p -> Screens26.wrap(new PClientFriendsScreen(Screens26.unwrap(p))));
		Nav.register("music", p -> Screens26.wrap(new PClientMusicScreen(Screens26.unwrap(p))));
		Nav.register("themes", PClientThemesScreen::new);
		Nav.register("mods", p -> Screens26.wrap(new PClientModsScreen(Screens26.unwrap(p))));
		Nav.register("modrinth", p -> Screens26.wrap(new PClientModrinthScreen(Screens26.unwrap(p))));
		Nav.register("schematics", p -> Screens26.wrap(new ComingSoonScreen((SoonModule) ModuleManager.byId("schematics"), Screens26.unwrap(p))));
		Nav.register("cosmetics", p -> Screens26.wrap(new ComingSoonScreen((SoonModule) ModuleManager.byId("cosmetics"), Screens26.unwrap(p))));
		Nav.register("minecraft", p -> Screens26.wrap(new OptionsScreen(Screens26.unwrap(p), Minecraft.getInstance().options)));
	}
}
