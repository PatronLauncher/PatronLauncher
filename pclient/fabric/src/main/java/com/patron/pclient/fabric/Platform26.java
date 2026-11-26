package com.patron.pclient.fabric;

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
		// Gelen mesaj bildirimleri (MessageToasts çekirdeğe taşınana kadar burada bağlanır).
		Social.toastSink = MessageToasts::show;
	}
}
