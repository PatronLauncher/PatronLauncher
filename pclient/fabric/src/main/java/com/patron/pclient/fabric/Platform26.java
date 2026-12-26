package com.patron.pclient.fabric;

import com.mojang.blaze3d.platform.InputConstants;
import com.patron.pclient.bridge.Social;
import com.patron.pclient.gui.MessageToasts;
import com.patron.pclient.platform.Log;
import com.patron.pclient.platform.Platform;
import net.fabricmc.loader.api.FabricLoader;

/** Çekirdeği Minecraft 26.3'e bağlar. */
public final class Platform26 {
	private Platform26() {}

	public static void install() {
		Platform.init(new Game26(), new Screens26(), new Textures26(), Fonts26.INSTANCE, FabricLoader.getInstance().getConfigDir());
		//#if MC >= 26.3
		Platform.setWorld(Ghost26.INSTANCE);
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

	/**
	 * 26.3 olayları çevrilmeden çekirdeğe gider: çekirdeğin Keys değerleri oyunun koduyla aynı olmalı. 26.3 öncesi GLFW
	 * kodları KeyCodes ile çevrilir; tablo doğru mu.
	 */
	private static void checkKeys() {
		int[][] pairs = {
			{ com.patron.pclient.platform.Keys.ESCAPE, key(InputConstants.KEY_ESCAPE) },
			{ com.patron.pclient.platform.Keys.ENTER, key(InputConstants.KEY_RETURN) },
			{ com.patron.pclient.platform.Keys.BACKSPACE, key(InputConstants.KEY_BACKSPACE) },
			{ com.patron.pclient.platform.Keys.LEFT, key(InputConstants.KEY_LEFT) },
			{ com.patron.pclient.platform.Keys.V, key(InputConstants.KEY_V) },
			{ com.patron.pclient.platform.Keys.RIGHT_SHIFT, key(InputConstants.KEY_RSHIFT) },
			{ com.patron.pclient.platform.Keys.MOUSE_LEFT, button(InputConstants.MOUSE_BUTTON_LEFT) },
			{ com.patron.pclient.platform.Keys.MOUSE_RIGHT, button(InputConstants.MOUSE_BUTTON_RIGHT) } };
		for (int[] p : pairs)
			if (p[0] != p[1]) PClientFabric.LOG.error("PClient tuş kodu uyuşmuyor: çekirdek {} ≠ oyun {}", p[0], p[1]);
	}

	private static int key(int code) {
		//#if MC >= 26.3
		return code;
		//#else
		//$ return com.patron.pclient.platform.KeyCodes.fromGlfw(code);
		//#endif
	}

	private static int button(int code) {
		//#if MC >= 26.3
		return code;
		//#else
		//$ return com.patron.pclient.platform.KeyCodes.mouseFromGlfw(code);
		//#endif
	}
}
