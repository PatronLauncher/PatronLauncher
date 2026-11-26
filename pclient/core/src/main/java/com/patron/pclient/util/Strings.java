package com.patron.pclient.util;

/** Java 11'deki String.strip/stripTrailing/isBlank'in Java 8 karşılıkları (aynı kural: Character.isWhitespace). */
public final class Strings {
	private Strings() {}

	public static String strip(String s) {
		int start = 0, end = s.length();
		while (start < end && Character.isWhitespace(s.codePointAt(start))) start += Character.charCount(s.codePointAt(start));
		while (end > start && Character.isWhitespace(s.codePointBefore(end))) end -= Character.charCount(s.codePointBefore(end));
		return s.substring(start, end);
	}

	public static String stripTrailing(String s) {
		int end = s.length();
		while (end > 0 && Character.isWhitespace(s.codePointBefore(end))) end -= Character.charCount(s.codePointBefore(end));
		return s.substring(0, end);
	}

	public static boolean isBlank(String s) { return strip(s).isEmpty(); }

	/** HexFormat.of().formatHex (Java 17) karşılığı: küçük harfli onaltılık. */
	public static String hex(byte[] bytes) {
		StringBuilder b = new StringBuilder(bytes.length * 2);
		for (byte x : bytes) b.append(Character.forDigit(x >> 4 & 0xF, 16)).append(Character.forDigit(x & 0xF, 16));
		return b.toString();
	}

	/** URLEncoder.encode(s, UTF_8) (Java 10) karşılığı. */
	public static String urlEncode(String s) {
		try {
			return java.net.URLEncoder.encode(s, "UTF-8");
		} catch (java.io.UnsupportedEncodingException e) {
			throw new IllegalStateException(e);
		}
	}
}
