package com.patron.pclient.lf;

import com.patron.pclient.platform.NewWorld;
import net.minecraft.client.MinecraftClient;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.LevelGeneratorType;
import net.minecraft.world.level.LevelInfo;
import net.minecraft.world.level.storage.LevelStorageAccess;

import java.util.Locale;
import java.util.Random;

/** 1.8.9'da yeni dünya: dünya oluşturma ekranının yaptığı gibi klasör adı, LevelInfo ve tümleşik sunucu. */
final class Worlds189 {
	private Worlds189() {}

	/** Vanilla gibi: yasak karakterler "_", aynı ad varsa sonuna "-" eklenir. */
	static String folder(LevelStorageAccess save, String name) {
		String id = name.replaceAll("[./\"<>|?*:]", "_").trim();
		if (id.isEmpty()) id = "World";
		for (String bad : new String[] { "CON", "COM", "PRN", "AUX", "CLOCK$", "NUL", "COM1", "COM2", "COM3", "COM4", "COM5", "COM6",
			"COM7", "COM8", "COM9", "LPT1", "LPT2", "LPT3", "LPT4", "LPT5", "LPT6", "LPT7", "LPT8", "LPT9" })
			if (id.equalsIgnoreCase(bad)) id = "_" + id + "_";
		while (save.getLevelProperties(id) != null) id = id + "-";
		return id;
	}

	private static long seed(String text) {
		if (text == null || text.trim().isEmpty()) return new Random().nextLong();
		try {
			long n = Long.parseLong(text.trim());
			return n != 0 ? n : text.hashCode();
		} catch (NumberFormatException e) {
			return text.hashCode();
		}
	}

	private static LevelGeneratorType type(String type) {
		switch (type == null ? "" : type) {
			case "flat": return LevelGeneratorType.FLAT;
			case "large": return LevelGeneratorType.LARGE_BIOMES;
			case "amplified": return LevelGeneratorType.AMPLIFIED;
			default: return LevelGeneratorType.DEFAULT;
		}
	}

	static boolean create(NewWorld w) {
		MinecraftClient mc = MinecraftClient.getInstance();
		LevelStorageAccess save = mc.getCurrentSave();
		String id;
		try {
			id = folder(save, w.name);
		} catch (Exception e) {
			return false;
		}
		boolean hardcore = "hardcore".equals(w.mode);
		//#if MC >= 1.12
		//$ net.minecraft.world.GameMode mode = net.minecraft.world.GameMode.setGameModeWithString("creative".equals(w.mode) ? "creative" : "survival");
		//#else
		LevelInfo.GameMode mode = LevelInfo.GameMode.byName("creative".equals(w.mode) ? "creative" : "survival");
		//#endif
		LevelInfo info = new LevelInfo(seed(w.seed), mode, w.structures, hardcore, type(w.type));
		if (w.cheats && !hardcore) info.enableCommands();
		if (w.bonusChest && !hardcore) info.setBonusChest();
		// 1.8.9'da zorluk oyun ayarıdır; yeni dünya bunu kullanır.
		if (w.difficulty != null) mc.options.difficulty = Difficulty.valueOf(w.difficulty.toUpperCase(Locale.ROOT));
		mc.startIntegratedServer(id, w.name, info);
		return true;
	}

	/** Bu sürümün dünya veri sürümü (1.8.9'da level.dat'ta yoktur; 1.9 ile eklendi). */
	//#if MC >= 1.12
	//$ private static final int DATA_VERSION = 1343;
	//#else
	private static final int DATA_VERSION = 0;
	//#endif

	/**
	 * Dünyanın son oynandığı sürüm {ad, uyarı}: uyarı null değilse dünya bu sürümden yenidir ve açılmamalıdır.
	 * Sürüm bilgisi 1.9'dan önce kaydedilmezdi; o dünyalar "≤ 1.8.9" görünür.
	 */
	static String[] version(java.nio.file.Path world) {
		try (java.io.InputStream in = java.nio.file.Files.newInputStream(world.resolve("level.dat"))) {
			net.minecraft.nbt.NbtCompound data = net.minecraft.nbt.NbtIo.readCompressed(in).getCompound("Data");
			if (!data.contains("DataVersion")) return new String[] { "\u2264 1.8.9", null };
			int dataVersion = data.getInt("DataVersion");
			String name = data.contains("Version") ? data.getCompound("Version").getString("Name") : "";
			boolean newer = dataVersion > DATA_VERSION;
			return new String[] { name, newer ? com.patron.pclient.L.t("worlds.tooNew") : null };
		} catch (Exception e) {
			return new String[] { "", null };
		}
	}
}
