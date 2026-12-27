package com.patron.pclient.fabric;

import com.mojang.blaze3d.platform.InputConstants;
import com.patron.pclient.bridge.Social;
import com.patron.pclient.gui.MessageToasts;
import com.patron.pclient.platform.Log;
import com.patron.pclient.platform.Platform;
import net.fabricmc.loader.api.FabricLoader;

/** Çekirdeği Minecraft 1.21.11'e bağlar. */
public final class Platform121 {
	private Platform121() {}

	public static void install() {
		Platform.init(new Game121(), new Screens121(), new Textures121(), Fonts121.INSTANCE, FabricLoader.getInstance().getConfigDir());
		//#if MC >= 1.21.5
		Platform.setWorld(Ghost121.INSTANCE);
		//#else
		//$ Platform.setWorld(GhostGl.INSTANCE);
		//#endif
		Platform.setDevShots(DevShots.active());
		Platform.setLog(new Log() {
			@Override public void info(String message, Object... args) { PClientFabric.LOG.info(message, args); }
			@Override public void warn(String message, Object... args) { PClientFabric.LOG.warn(message, args); }
			@Override public void error(String message, Object... args) { PClientFabric.LOG.error(message, args); }
			@Override public void debug(String message, Object... args) { PClientFabric.LOG.debug(message, args); }
		});
		// Gelen mesaj bildirimleri çekirdekteki MessageToasts'a gider (bridge gui'ye bağımlı olmasın diye burada bağlanır).
		Social.toastSink = MessageToasts::show;
		checkKeys();
	}

	/** 1.21.11 GLFW kodları KeyCodes ile çekirdeğin (SDL) Keys değerlerine çevrilir; tablo doğru mu. */
	private static void checkKeys() {
		int[][] pairs = {
			{ com.patron.pclient.platform.Keys.ESCAPE, com.patron.pclient.platform.KeyCodes.fromGlfw(InputConstants.KEY_ESCAPE) },
			{ com.patron.pclient.platform.Keys.ENTER, com.patron.pclient.platform.KeyCodes.fromGlfw(InputConstants.KEY_RETURN) },
			{ com.patron.pclient.platform.Keys.BACKSPACE, com.patron.pclient.platform.KeyCodes.fromGlfw(InputConstants.KEY_BACKSPACE) },
			{ com.patron.pclient.platform.Keys.LEFT, com.patron.pclient.platform.KeyCodes.fromGlfw(InputConstants.KEY_LEFT) },
			{ com.patron.pclient.platform.Keys.V, com.patron.pclient.platform.KeyCodes.fromGlfw(InputConstants.KEY_V) },
			{ com.patron.pclient.platform.Keys.RIGHT_SHIFT, com.patron.pclient.platform.KeyCodes.fromGlfw(InputConstants.KEY_RSHIFT) },
			{ com.patron.pclient.platform.Keys.MOUSE_LEFT, com.patron.pclient.platform.KeyCodes.mouseFromGlfw(InputConstants.MOUSE_BUTTON_LEFT) },
			{ com.patron.pclient.platform.Keys.MOUSE_RIGHT, com.patron.pclient.platform.KeyCodes.mouseFromGlfw(InputConstants.MOUSE_BUTTON_RIGHT) } };
		for (int[] p : pairs)
			if (p[0] != p[1]) PClientFabric.LOG.error("PClient tuş kodu uyuşmuyor: çekirdek {} ≠ oyun {}", p[0], p[1]);
	}
}
