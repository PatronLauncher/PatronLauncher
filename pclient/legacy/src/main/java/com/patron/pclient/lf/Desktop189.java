package com.patron.pclient.lf;

/** Bağlantı ve klasör açma: LWJGL 2'nin tarayıcı çağrısı (Windows'ta varsayılan uygulama). */
final class Desktop189 {
	private Desktop189() {}

	static void open(String uri) {
		try {
			if (!org.lwjgl.Sys.openURL(uri)) java.awt.Desktop.getDesktop().browse(java.net.URI.create(uri));
		} catch (Exception e) {
			PClientLegacy.LOG.warn("Açılamadı: " + uri, e);
		}
	}
}
