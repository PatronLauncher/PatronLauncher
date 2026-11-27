package com.patron.pclient.platform;

import java.util.List;

/** Oyuncunun HUD modüllerinin okuduğu durumu (Game.player; oyuncu yokken null). Değerler her okumada günceldir. */
public interface PlayerView {
	double x();

	double y();

	double z();

	int blockX();

	int blockY();

	int blockZ();

	/** Oyunun ham yatay açısı (sarılmamış) ve dikey açısı. */
	float yaw();

	float pitch();

	/** Baktığı yön: "north" | "south" | "east" | "west" (ya da "up"/"down"). */
	String facing();

	/** Bulunduğu biyomun kimliği, ör. "minecraft:plains". */
	String biome();

	boolean sneaking();

	int hurtTime();

	float health();

	float maxHealth();

	boolean dead();

	int food();

	float saturation();

	int blockLight();

	int skyLight();

	ItemInfo mainHand();

	/** Zırh yuvası: "head" | "chest" | "legs" | "feet". */
	ItemInfo slot(String slot);

	/** Bütün ekipman yuvaları, oyunun sırasıyla. */
	List<ItemInfo> equipment();

	List<EffectInfo> effects();

	/** Bindiği varlık; yoksa null. */
	VehicleInfo vehicle();
}
