package com.patron.pclient.fabric;

import com.mojang.blaze3d.platform.InputConstants;
import com.patron.pclient.PClient;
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
		Nav26.register();
		Platform.setDevShots(com.patron.pclient.DevShots.active());
		Platform.setLog(new Log() {
			@Override public void info(String message, Object... args) { PClient.LOG.info(message, args); }
			@Override public void warn(String message, Object... args) { PClient.LOG.warn(message, args); }
			@Override public void error(String message, Object... args) { PClient.LOG.error(message, args); }
			@Override public void debug(String message, Object... args) { PClient.LOG.debug(message, args); }
		});
		// Gelen mesaj bildirimleri çekirdekteki MessageToasts'a gider (bridge gui'ye bağımlı olmasın diye burada bağlanır).
		Social.toastSink = MessageToasts::show;
		checkKeys();
	}

	/** 26.3 olayları çevrilmeden çekirdeğe gider: çekirdeğin Keys değerleri oyunun koduyla aynı olmalı. */
	private static void checkKeys() {
		int[][] pairs = {
			{ com.patron.pclient.platform.Keys.ESCAPE, InputConstants.KEY_ESCAPE },
			{ com.patron.pclient.platform.Keys.ENTER, InputConstants.KEY_RETURN },
			{ com.patron.pclient.platform.Keys.BACKSPACE, InputConstants.KEY_BACKSPACE },
			{ com.patron.pclient.platform.Keys.LEFT, InputConstants.KEY_LEFT },
			{ com.patron.pclient.platform.Keys.V, InputConstants.KEY_V },
			{ com.patron.pclient.platform.Keys.RIGHT_SHIFT, InputConstants.KEY_RSHIFT },
			{ com.patron.pclient.platform.Keys.MOUSE_LEFT, InputConstants.MOUSE_BUTTON_LEFT },
			{ com.patron.pclient.platform.Keys.MOUSE_RIGHT, InputConstants.MOUSE_BUTTON_RIGHT } };
		for (int[] p : pairs)
			if (p[0] != p[1]) PClient.LOG.error("PClient tuş kodu uyuşmuyor: çekirdek {} ≠ oyun {}", p[0], p[1]);
	}
}
