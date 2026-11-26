package com.patron.pclient;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.patron.pclient.platform.Platform;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashMap;
import java.util.IllegalFormatException;
import java.util.Locale;
import java.util.Map;

/**
 * Çeviri kısayolu: anahtarlar assets/pclient/lang altındadır. Dosyalar çekirdekten okunur (her Minecraft sürümünde
 * aynı biçim); dil oyunun seçili dilidir, karşılığı yoksa İngilizce, o da yoksa anahtarın kendisi.
 */
public final class L {
	private static final String FALLBACK = "en_us";
	private static final Map<String, Map<String, String>> TABLES = new HashMap<>();

	private L() {}

	public static String t(String key, Object... args) {
		String full = "pclient." + key;
		String pattern = lookup(full);
		if (pattern == null) return full;
		if (args.length == 0) return pattern;
		try {
			return String.format(pattern, args);
		} catch (IllegalFormatException e) {
			return "Format error: " + pattern;
		}
	}

	/** Türkçe büyük harf kuralları ("i" → "İ") dil seçimine göre uygulanır. */
	public static String up(String key, Object... args) {
		return upper(t(key, args));
	}

	public static String upper(String s) {
		String lang = language();
		return s.toUpperCase(lang.startsWith("tr") ? Locale.forLanguageTag("tr") : Locale.ROOT);
	}

	private static String language() {
		String code = Platform.game() == null ? null : Platform.game().languageCode();
		return code == null ? FALLBACK : code.toLowerCase(Locale.ROOT);
	}

	private static String lookup(String key) {
		String value = table(language()).get(key);
		return value != null ? value : table(FALLBACK).get(key);
	}

	private static synchronized Map<String, String> table(String code) {
		Map<String, String> table = TABLES.get(code);
		if (table == null) {
			table = load(code);
			TABLES.put(code, table);
		}
		return table;
	}

	private static Map<String, String> load(String code) {
		InputStream in = L.class.getResourceAsStream("/assets/pclient/lang/" + code + ".json");
		if (in == null) return Collections.emptyMap();
		Map<String, String> out = new HashMap<>();
		try (InputStreamReader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
			JsonObject root = new JsonParser().parse(reader).getAsJsonObject();
			for (Map.Entry<String, JsonElement> e : root.entrySet())
				if (e.getValue().isJsonPrimitive()) out.put(e.getKey(), e.getValue().getAsString());
		} catch (Exception e) {
			return Collections.emptyMap();
		}
		return out;
	}
}
