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
}
