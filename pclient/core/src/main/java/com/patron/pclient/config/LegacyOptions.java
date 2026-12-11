package com.patron.pclient.config;

import com.patron.pclient.platform.GlfwKeyNames;
import com.patron.pclient.platform.Lwjgl2Keys;
import com.patron.pclient.platform.Platform;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * PClient'ın oyun klasörü bütün sürümlerde ortaktır. 1.8.9/1.12.2 ayarlarını eski biçimde yazar (sayısal tuş kodları,
 * "tr_TR"); options.txt'ye yazsalar modern sürümlerin ayarlarını bozarlar. Bu yüzden eski sürümler kendi dosyasını
 * ({@link #FILE}) kullanır; ortak ayarlar (tuşlar, FOV, ses, dil, görüş mesafesi…) iki dosya arasında çevrilerek eşitlenir.
 * Açılışta options.txt → eski dosya ({@link #pull}), eski sürüm her kaydettiğinde eski dosya → options.txt ({@link #push}).
 */
public final class LegacyOptions {
	public static final String FILE = "options-legacy.txt";
	private static final String MODERN = "options.txt", VERSION = "version";
	private static final String FANCY = "fancyGraphics", GRAPHICS = "graphicsMode";
	private static final Set<String> SHARED = new HashSet<>(Arrays.asList(
			"fov", "gamma", "mouseSensitivity", "invertYMouse", "renderDistance", "maxFps", "guiScale", "particles",
			"bobView", "fullscreen", "enableVsync", "entityShadows", "chatColors", "chatLinks", "chatLinksPrompt",
			"chatOpacity", "chatScale", "chatWidth", "chatHeightFocused", "chatHeightUnfocused", "chatVisibility",
			"advancedItemTooltips", "pauseOnLostFocus", "touchscreen", "reducedDebugInfo", "showSubtitles", "autoJump",
			"mipmapLevels", "lang"));
	private static final String[] SHARED_PREFIX = {"key_", "soundCategory_", "modelPart_"};

	private LegacyOptions() {}

	private static boolean shared(String key) {
		if (SHARED.contains(key)) return true;
		for (String prefix : SHARED_PREFIX) if (key.startsWith(prefix)) return true;
		return false;
	}

	/** Modern değer → eski sürüm değeri; paylaşılmayan ya da çevrilemeyen ayar null. */
	public static String toLegacy(String key, String value, boolean upperCaseCountry) {
		if (key.equals(GRAPHICS)) return value.equals("0") ? "false" : "true";
		if (!shared(key)) return null;
		if (key.equals("lang")) {
			int bar = value.indexOf('_');
			return upperCaseCountry && bar > 0 ? value.substring(0, bar + 1) + value.substring(bar + 1).toUpperCase(Locale.ROOT) : value;
		}
		if (!key.startsWith("key_")) return value;
		if (value.equals(GlfwKeyNames.UNKNOWN)) return "0";
		int button = GlfwKeyNames.mouseButton(value);
		if (button >= 0) return String.valueOf(button - 100);
		int glfw = GlfwKeyNames.keyCode(value);
		int lwjgl = glfw < 0 ? 0 : Lwjgl2Keys.fromGlfw(glfw);
		return lwjgl == 0 ? null : String.valueOf(lwjgl);
	}

	/** Eski sürüm değeri → modern değer; paylaşılmayan ya da çevrilemeyen ayar null. */
	public static String toModern(String key, String value) {
		if (key.equals(FANCY)) return value.equals("true") ? "1" : "0";
		if (!shared(key)) return null;
		if (key.equals("lang")) return value.toLowerCase(Locale.ROOT);
		if (!key.startsWith("key_")) return value;
		int code;
		try {
			code = Integer.parseInt(value);
		} catch (NumberFormatException e) {
			return null;
		}
		if (code == 0) return GlfwKeyNames.UNKNOWN;
		if (code < 0) return code >= -100 ? GlfwKeyNames.mouse(code + 100) : null;
		int glfw = Lwjgl2Keys.toGlfw(code);
		return glfw < 0 ? null : GlfwKeyNames.key(glfw);
	}

	/** Ayar dosyalarından biri var mı (yoksa ilk açılıştır). */
	public static boolean hasOptions(Path gameDir) {
		return Files.isRegularFile(gameDir.resolve(MODERN)) || Files.isRegularFile(gameDir.resolve(FILE));
	}

	/** Açılışta, Minecraft ayarları okumadan önce: options.txt'deki ortak ayarlar eski dosyaya çevrilir. */
	public static void pull(Path gameDir, boolean upperCaseCountry) {
		Path modern = gameDir.resolve(MODERN);
		if (!Files.isRegularFile(modern)) return;
		try {
			Map<String, String> values = new LinkedHashMap<>();
			for (String line : read(modern)) {
				String key = key(line);
				if (key == null) continue;
				String value = toLegacy(key, line.substring(key.length() + 1), upperCaseCountry);
				if (value != null) values.put(key.equals(GRAPHICS) ? FANCY : key, value);
			}
			Path legacy = gameDir.resolve(FILE);
			write(gameDir, legacy, merge(Files.isRegularFile(legacy) ? read(legacy) : new ArrayList<String>(), values));
		} catch (IOException e) {
			Platform.log().warn("Ortak ayarlar eski sürüme aktarılamadı: {}", e.toString());
		}
	}

	/** Eski sürüm ayarları kaydettikten sonra: ortak ayarlar options.txt'ye çevrilir; diğer ayarlarına dokunulmaz. */
	public static void push(Path gameDir) {
		Path legacy = gameDir.resolve(FILE);
		if (!Files.isRegularFile(legacy)) return;
		try {
			List<String> lines = read(legacy);
			Path modern = gameDir.resolve(MODERN);
			if (!Files.isRegularFile(modern)) {
				// Sürüm satırıyla eski biçimde: modern Minecraft açılışta kendisi dönüştürür (sayısal tuşlar dahil).
				List<String> copy = new ArrayList<>();
				for (String line : lines) {
					String key = key(line);
					if (key != null && (key.equals(VERSION) || shared(key))) copy.add(line);
				}
				write(gameDir, modern, copy);
				return;
			}
			List<String> current = read(modern);
			Map<String, String> values = new LinkedHashMap<>();
			for (String line : lines) {
				String key = key(line);
				if (key == null) continue;
				String value = toModern(key, line.substring(key.length() + 1));
				if (value == null) continue;
				if (key.equals(FANCY)) {
					// Süslü grafik açıksa modern "Muhteşem" seçimi korunur.
					String mode = valueOf(current, GRAPHICS);
					if (value.equals("1") && mode != null && !mode.equals("0")) continue;
					values.put(GRAPHICS, value);
				} else if (!key.startsWith("key_") || valueOf(current, key) != null) {
					// Tuşlar yalnızca modern sürümde de varsa (1.8.9'un yayın tuşları gibi eskiler eklenmez).
					values.put(key, value);
				}
			}
			write(gameDir, modern, merge(current, values));
		} catch (IOException e) {
			Platform.log().warn("Ortak ayarlar modern sürümlere aktarılamadı: {}", e.toString());
		}
	}

	private static String key(String line) {
		int colon = line.indexOf(':');
		return colon <= 0 ? null : line.substring(0, colon);
	}

	private static String valueOf(List<String> lines, String key) {
		for (String line : lines) if (key.equals(key(line))) return line.substring(key.length() + 1);
		return null;
	}

	/** Var olan satırın değeri değişir, olmayan sona eklenir; sıra korunur. */
	private static List<String> merge(List<String> lines, Map<String, String> values) {
		List<String> out = new ArrayList<>(lines);
		for (Map.Entry<String, String> e : values.entrySet()) {
			String line = e.getKey() + ":" + e.getValue();
			int at = -1;
			for (int i = 0; i < out.size(); i++) if (e.getKey().equals(key(out.get(i)))) at = i;
			if (at >= 0) out.set(at, line);
			else out.add(line);
		}
		return out;
	}

	private static List<String> read(Path file) throws IOException {
		return Files.readAllLines(file, StandardCharsets.UTF_8);
	}

	private static void write(Path dir, Path file, List<String> lines) throws IOException {
		StringBuilder text = new StringBuilder();
		for (String line : lines) text.append(line).append('\n');
		Path temp = dir.resolve(file.getFileName() + ".tmp");
		Files.write(temp, text.toString().getBytes(StandardCharsets.UTF_8));
		Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
	}
}
