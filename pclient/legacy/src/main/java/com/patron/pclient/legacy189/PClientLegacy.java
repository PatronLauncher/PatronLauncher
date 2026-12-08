package com.patron.pclient.legacy189;

import net.fabricmc.api.ClientModInitializer;

/** Legacy Fabric giriş noktası (keşif aşaması). */
public final class PClientLegacy implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		System.out.println("[PClient] Legacy Fabric yüklendi");
	}
}
