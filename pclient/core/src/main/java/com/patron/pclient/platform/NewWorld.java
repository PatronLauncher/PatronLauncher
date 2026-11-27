package com.patron.pclient.platform;

/**
 * Yeni dünya formunun değerleri. mode: "survival" | "hardcore" | "creative"; difficulty: "peaceful" | "easy" |
 * "normal" | "hard"; type: "normal" | "flat" | "large" | "amplified". Tohum boşsa rastgele seçilir.
 */
public final class NewWorld {
	public final String name, seed, mode, difficulty, type;
	public final boolean cheats, structures, bonusChest;

	public NewWorld(String name, String seed, String mode, String difficulty, String type, boolean cheats, boolean structures, boolean bonusChest) {
		this.name = name;
		this.seed = seed;
		this.mode = mode;
		this.difficulty = difficulty;
		this.type = type;
		this.cheats = cheats;
		this.structures = structures;
		this.bonusChest = bonusChest;
	}
}
