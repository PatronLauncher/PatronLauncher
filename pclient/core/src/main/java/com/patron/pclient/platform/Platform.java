package com.patron.pclient.platform;

import java.nio.file.Path;

/** Sürüm katmanının açılışta bir kez kurduğu bağlantı noktası. */
public final class Platform {
	private static Game game;
	private static Screens screens;
	private static Textures textures;
	private static Fonts fonts;
	private static Path configDir;
	private static WorldPort world;
	private static Log log = Log.STDERR;

	private Platform() {}

	public static void init(Game game, Screens screens, Textures textures, Fonts fonts, Path configDir) {
		Platform.game = game;
		Platform.screens = screens;
		Platform.textures = textures;
		Platform.fonts = fonts;
		Platform.configDir = configDir;
	}

	public static Game game() { return game; }

	public static Screens screens() { return screens; }

	public static Textures textures() { return textures; }

	public static Fonts fonts() { return fonts; }

	public static Path configDir() { return configDir; }

	/** Dünyayla bağ (yapı atölyesi); bu sürüme henüz bağlanmadıysa null. */
	public static WorldPort world() { return world; }

	public static void setWorld(WorldPort port) { world = port; }

	public static Log log() { return log; }

	public static void setLog(Log log) { Platform.log = log; }

	private static boolean devShots;

	/** Ekran görüntüsü modu (-Dpclient.devshots): animasyon saatleri sabit, imleç ekran dışında sayılır. */
	public static boolean devShots() { return devShots; }

	public static void setDevShots(boolean on) { devShots = on; }
}
