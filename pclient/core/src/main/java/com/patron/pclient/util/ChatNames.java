package com.patron.pclient.util;

import java.util.Locale;

/**
 * Sohbet satırında gönderen kısmı ("[VIP] Ad »", "<Ad>") ve oyuncu adının geçtiği yer. Rozet ve "adın geçince
 * vurgu" aynı kuralı kullanır; sunucuların biçimleri farklı olduğundan ilk ayraca kadarki kısım gönderen sayılır.
 */
public final class ChatNames {
	private static final int MAX_HEAD = 64;

	private ChatNames() {}

	/** Gönderen kısmı: ilk ayraca (":" saat değilse, "»", ">", "➤", "➥", "▶") kadar; ayraç yoksa boş. */
	public static String head(String text) {
		int limit = Math.min(text.length(), MAX_HEAD);
		for (int i = 0; i < limit; i++) {
			char c = text.charAt(i);
			boolean clock = c == ':' && i + 1 < text.length() && Character.isDigit(text.charAt(i + 1));
			if (!clock && (c == ':' || c == '»' || c == '>' || c == '➤' || c == '➥' || c == '▶')) return text.substring(0, i + 1);
		}
		return "";
	}

	/** Adın tam sözcük olarak geçtiği yer (Dev_1, Dev_12'nin parçası sayılmaz) ya da -1. */
	public static int nameIndex(String text, String name) {
		for (int i = text.indexOf(name); i >= 0; i = text.indexOf(name, i + 1)) {
			int end = i + name.length();
			if ((i == 0 || !nameChar(text.charAt(i - 1))) && (end == text.length() || !nameChar(text.charAt(end)))) return i;
		}
		return -1;
	}

	/**
	 * Başka biri oyuncunun adını andı mı. Oyuncunun kendi mesajı (adı gönderen kısmında) hiçbir zaman anılma
	 * sayılmaz; büyük/küçük harf fark etmez.
	 */
	public static boolean mentions(String text, String me) {
		if (me == null || me.isEmpty() || text == null) return false;
		String lower = text.toLowerCase(Locale.ROOT), name = me.toLowerCase(Locale.ROOT);
		String head = head(lower);
		if (nameIndex(head, name) >= 0) return false;
		return nameIndex(lower, name) >= 0;
	}

	private static boolean nameChar(char c) { return c == '_' || Character.isLetterOrDigit(c); }
}
