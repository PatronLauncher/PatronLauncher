package com.patron.pclient.lf;

import com.patron.pclient.PClientCore;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/** Legacy Fabric (Minecraft 1.8.9) giriş noktası: 1.8.9 katmanını kurar ve çekirdeği başlatır. */
public final class PClientLegacy implements ClientModInitializer {
	public static final String ID = "pclient";
	/** Launcher oyun çıktısında PClient işaretlerini arar. */
	public static final Logger LOG = LogManager.getLogger("PClient");
	public static String version = "dev";

	@Override
	public void onInitializeClient() {
		LegacyPlatform.install();
		version = FabricLoader.getInstance().getModContainer(ID).map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("dev");
		PClientCore.init(Modules189.create());
		// Geliştirmede Gradle girdiyi hemen kapatır; gizli oyun "launcher gitti" sanıp kapanmasın (DevShots189 SHOW gönderir).
		if (System.getProperty("pclient.devshots") == null) com.patron.pclient.platform.WarmStart.start(System.in);
	}
}
