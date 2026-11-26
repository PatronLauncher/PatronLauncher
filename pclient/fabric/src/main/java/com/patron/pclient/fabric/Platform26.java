package com.patron.pclient.fabric;

import com.patron.pclient.platform.Platform;
import net.fabricmc.loader.api.FabricLoader;

/** Çekirdeği Minecraft 26.3'e bağlar. */
public final class Platform26 {
	private Platform26() {}

	public static void install() {
		Platform.init(new Game26(), new Screens26(), new Textures26(), Fonts26.INSTANCE, FabricLoader.getInstance().getConfigDir());
	}
}
