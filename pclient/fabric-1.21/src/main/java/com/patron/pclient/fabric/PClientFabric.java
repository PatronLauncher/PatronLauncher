package com.patron.pclient.fabric;

import com.patron.pclient.PClientCore;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Fabric (Minecraft 1.21.11) giriş noktası: 1.21.11 katmanını kurar ve çekirdeği başlatır. */
public final class PClientFabric implements ClientModInitializer {
	public static final String ID = "pclient";
	/** Launcher oyun çıktısında "(PClient)" kaydedicisinin işaretlerini arar; ad değişmemeli. */
	public static final Logger LOG = LoggerFactory.getLogger("PClient");
	public static String version = "dev";

	@Override
	public void onInitializeClient() {
		// Çekirdek (dil, ayarlar, ekranlar) oyuna bu katman üzerinden ulaşır; her şeyden önce kurulur.
		Platform121.install();
		version = FabricLoader.getInstance().getModContainer(ID).map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("dev");
		PClientCore.init(Modules121.create());
		com.patron.pclient.platform.WarmStart.start(System.in);
	}
}
