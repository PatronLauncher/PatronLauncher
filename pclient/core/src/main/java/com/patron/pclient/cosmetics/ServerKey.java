package com.patron.pclient.cosmetics;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Locale;

/**
 * Sunucuyu siteye adresini yazmadan anlatan özetler. Yerel adların UUID'si addan türetildiği için aynı adı başka sunucuda
 * başka biri kullanabilir; site iki oyuncunun aynı sunucuda olduğunu bu özetlerle anlar.
 */
final class ServerKey {
	private static final int PORT = 25565;

	private ServerKey() {}

	/**
	 * Adresin ve çözülen IP'nin özetleri (aynı sunucuya farklı adla girenler IP'den eşleşir), virgülle. Boş: kendi dünyası ya da
	 * yerel ağ; orada adres oyuncudan oyuncuya değişir. DNS beklediği için arka planda çağrılır.
	 */
	static String of(String address) {
		String host = address == null ? "" : address.trim().toLowerCase(Locale.ROOT);
		int port = PORT, colon = host.lastIndexOf(':');
		// "[::1]:25565" ayrılır; köşeli ayraçsız IPv6'da son parça port değildir.
		if (colon >= 0 && (host.indexOf(':') == colon || host.charAt(colon - 1) == ']') && host.substring(colon + 1).matches("\\d{1,5}")) {
			port = Integer.parseInt(host.substring(colon + 1));
			host = host.substring(0, colon);
		}
		if (host.endsWith(".")) host = host.substring(0, host.length() - 1);
		if (host.isEmpty()) return "";
		String name = hash(host + ":" + port);
		try {
			InetAddress ip = InetAddress.getByName(host);
			if (ip.isSiteLocalAddress() || ip.isLoopbackAddress() || ip.isLinkLocalAddress() || ip.isAnyLocalAddress()) return "";
			String byIp = hash(ip.getHostAddress() + ":" + port);
			return byIp.equals(name) ? name : name + "," + byIp;
		} catch (UnknownHostException e) {
			// Yalnızca SRV kaydı olan adlar çözülmez; ad yine eşleşir.
			return name;
		}
	}

	private static String hash(String text) {
		try {
			byte[] h = MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
			StringBuilder hex = new StringBuilder();
			for (int i = 0; i < 8; i++) hex.append(String.format("%02x", h[i]));
			return hex.toString();
		} catch (GeneralSecurityException e) {
			throw new IllegalStateException(e);
		}
	}
}
