package com.patron.pclient.gui;

import com.patron.pclient.module.ModuleManager;
import com.patron.pclient.modules.SoonModule;
import com.patron.pclient.platform.Platform;
import com.patron.pclient.platform.ScreenRef;
import java.util.HashMap;
import java.util.Map;

/**
 * Ekranlara kimlikle ulaşma: alt çubuk ve menüler başka ekranları sınıf adıyla değil kimlikle açar. Böylece çekirdek,
 * henüz sürüm katmanında duran ekranları da açabilir. Kimlikler: home, title, modules, settings, hud, friends, music,
 * themes, mods, modrinth, schematics, cosmetics, minecraft.
 */
public final class Nav {
	/** Üst ekranı (geri dönülecek ekran) alıp açılacak ekranı veren yapıcı. */
	public interface Factory {
		ScreenRef create(ScreenRef parent);
	}

	private static final Map<String, Factory> FACTORIES = new HashMap<>();

	private Nav() {}

	/**
	 * Çekirdek ekranlarının hepsini kaydeder. PClientCore açılışta bir kez çağırır; kayıt sürüm katmanına bırakılmaz,
	 * çünkü bir katman unutursa o sürümde alt çubuğun tüm düğmeleri sessizce ölür (1.8.9 ve 1.12.2'de oldu).
	 */
	public static void registerAll() {
		register("title", p -> new PClientTitleScreen());
		register("home", p -> new PClientHomeScreen());
		register("modules", p -> new ModulesScreen(ModulesScreen.Tab.MODULES));
		register("settings", p -> new ModulesScreen(ModulesScreen.Tab.SETTINGS));
		register("hud", HudEditorScreen::new);
		register("friends", PClientFriendsScreen::new);
		register("music", PClientMusicScreen::new);
		register("themes", PClientThemesScreen::new);
		register("mods", PClientModsScreen::new);
		register("modrinth", PClientModrinthScreen::new);
		// "Yakında" sayfaları modül kimliğiyle açılır (alt çubuk ve modül kartları).
		for (final String soon : new String[] { "schematics", "replay" })
			register(soon, p -> new ComingSoonScreen((SoonModule) ModuleManager.byId(soon), p));
		register("cosmetics", WardrobeScreen::new);
		register("minecraft", p -> Platform.screens().vanilla("options"));
	}

	public static void register(String id, Factory factory) { FACTORIES.put(id, factory); }

	/** Kayıtlı ekranı açar; kayıt yoksa günlüğe yazar (sessiz kalırsa ölü düğme fark edilmez). */
	public static void open(String id, ScreenRef parent) {
		Factory f = FACTORIES.get(id);
		if (f != null) Platform.screens().open(f.create(parent));
		else Platform.log().error("PClient ekranı kayıtlı değil: {}", id);
	}
}
