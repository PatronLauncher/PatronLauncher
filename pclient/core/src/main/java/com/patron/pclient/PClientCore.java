package com.patron.pclient;

import com.patron.pclient.bridge.Social;
import com.patron.pclient.config.PClientConfig;
import com.patron.pclient.gui.Nav;
import com.patron.pclient.module.Module;
import com.patron.pclient.module.ModuleManager;
import com.patron.pclient.platform.Platform;
import java.util.List;

/** PClient'ın sürümden bağımsız açılışı: sürüm katmanı Platform'u kurduktan sonra modüllerini verip bunu çağırır. */
public final class PClientCore {
	private PClientCore() {}

	public static void init(List<Module> modules) {
		long started = System.nanoTime();
		ModuleManager.init(modules);
		Nav.registerAll();
		PClientConfig.load();
		com.patron.pclient.bridge.Modrinth.sweep();
		PClientConfig.installPresets();
		// Arkadaş mesajları ve durumları: launcher açıksa anlık olaylar dinlenir (değilse sessizce bekler).
		Social.start();
		Platform.log().info("PClient {} hazır ({} modül, {} ms)", Platform.game().modVersion(), ModuleManager.all().size(),
			(System.nanoTime() - started) / 1_000_000);
	}
}
