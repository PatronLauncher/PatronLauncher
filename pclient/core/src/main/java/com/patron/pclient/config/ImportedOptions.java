package com.patron.pclient.config;

import com.patron.pclient.platform.Platform;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;

/**
 * Launcher'ın başka bir launcher'dan içe aktardığı ayarlar (tuşlar, ses, FOV…). Minecraft yüklenmeden önce, önerilen
 * ayarların "ilk açılış" kararından sonra options.txt'ye birleştirilir: aynı anahtar değişir, yenisi eklenir.
 * Sürüm satırı yalnızca options.txt yoksa yazılır (Minecraft eski sürüm ayarlarını kendisi dönüştürür).
 */
public final class ImportedOptions {
	/** Launcher'ın yazdığı dosya (`import.rs` PCLIENT_IMPORT_OPTIONS ile aynı). */
	public static final String FILE = "patron-import-options.txt";
	private static final String VERSION = "version";

	private ImportedOptions() {}

	private static String key(String line) {
		int colon = line.indexOf(':');
		return colon < 0 ? null : line.substring(0, colon);
	}

	/** İçe aktarma dosyası varsa birleştirir ve siler; yoksa ya da okunamazsa false. */
	public static boolean merge(Path gameDir) {
		Path imported = gameDir.resolve(FILE);
		if (!Files.isRegularFile(imported)) return false;
		try {
			List<String> incoming = Files.readAllLines(imported, StandardCharsets.UTF_8);
			Path options = gameDir.resolve("options.txt");
			List<String> lines = new ArrayList<>();
			if (Files.isRegularFile(options)) {
				lines.addAll(Files.readAllLines(options, StandardCharsets.UTF_8));
				for (String line : incoming) {
					String key = key(line);
					if (key == null || key.equals(VERSION)) continue;
					int at = -1;
					for (int i = 0; i < lines.size(); i++) if (key.equals(key(lines.get(i)))) at = i;
					if (at >= 0) lines.set(at, line);
					else lines.add(line);
				}
			} else {
				for (String line : incoming) if (key(line) != null) lines.add(line);
			}
			StringBuilder text = new StringBuilder();
			for (String line : lines) text.append(line).append('\n');
			Path temp = gameDir.resolve(FILE + ".tmp");
			Files.write(temp, text.toString().getBytes(StandardCharsets.UTF_8));
			Files.move(temp, options, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
			Files.delete(imported);
			Platform.log().info("İçe aktarılan {} ayar options.txt'ye birleştirildi", incoming.size());
			return true;
		} catch (IOException e) {
			Platform.log().warn("İçe aktarılan ayarlar birleştirilemedi: {}", e.toString());
			return false;
		}
	}
}
