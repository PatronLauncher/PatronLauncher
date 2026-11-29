package com.patron.pclient.bridge;

import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Modrinth'teki bir modun PClient'ta zaten karşılığı var mı: bir PClient modülü (ör. Zoomify → Zoom)
 * ya da launcher'ın kurduğu performans paketi. Eşleşme Modrinth proje kısa adıyla (slug) yapılır.
 */
public final class ModDuplicates {
	private static final Map<String, String> MODULES = new HashMap<>();
	private static final Set<String> PERFORMANCE = new HashSet<>(Arrays.asList(
		"sodium", "lithium", "ferrite-core", "immediatelyfast", "krypton", "badoptimizations", "iris"));

	static {
		module("zoom", "zoomify", "ok-zoomer", "logical-zoom", "wi-zoom", "simple-zoom", "zoom-mod");
		module("keystrokes", "keystrokes", "keystrokes-mod", "cps-keystrokes");
		module("sprint", "toggle-sprint", "togglesprint", "toggle-sprint-display");
		module("fullbright", "fullbright", "gamma-utils", "fullbright-toggle");
	}

	private ModDuplicates() {}

	private static void module(String id, String... slugs) {
		for (String slug : slugs) MODULES.put(slug, id);
	}

	/** Bu modla aynı işi yapan PClient modülünün kimliği; yoksa null. */
	public static String moduleFor(String slug) { return slug == null ? null : MODULES.get(slug); }

	/** Bu mod launcher'ın performans paketiyle (Sodium, Iris, …) zaten kuruluyor mu. */
	public static boolean performancePack(String slug) { return slug != null && PERFORMANCE.contains(slug); }
}
