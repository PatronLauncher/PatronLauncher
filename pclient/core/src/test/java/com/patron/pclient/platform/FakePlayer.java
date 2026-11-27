package com.patron.pclient.platform;

import java.util.ArrayList;
import java.util.List;

/** Testlerde oyuncu: alanlar doğrudan ayarlanır. */
public final class FakePlayer implements PlayerView {
	public double x, y, z;
	public float yaw, pitch;
	public String facing = "north", biome = "minecraft:plains";
	public boolean sneaking, dead;
	public int hurtTime, food = 20, blockLight, skyLight = 15;
	public float health = 20, maxHealth = 20, saturation = 5;
	public final List<EffectInfo> effects = new ArrayList<>();
	public VehicleInfo vehicle;

	public FakePlayer(double x, double y, double z) {
		this.x = x;
		this.y = y;
		this.z = z;
	}

	private static final ItemInfo EMPTY = new ItemInfo(null, true, false, 0, 0, 0, "");

	@Override public double x() { return x; }
	@Override public double y() { return y; }
	@Override public double z() { return z; }
	@Override public int blockX() { return (int) Math.floor(x); }
	@Override public int blockY() { return (int) Math.floor(y); }
	@Override public int blockZ() { return (int) Math.floor(z); }
	@Override public float yaw() { return yaw; }
	@Override public float pitch() { return pitch; }
	@Override public String facing() { return facing; }
	@Override public String biome() { return biome; }
	@Override public boolean sneaking() { return sneaking; }
	@Override public int hurtTime() { return hurtTime; }
	@Override public float health() { return health; }
	@Override public float maxHealth() { return maxHealth; }
	@Override public boolean dead() { return dead; }
	@Override public int food() { return food; }
	@Override public float saturation() { return saturation; }
	@Override public int blockLight() { return blockLight; }
	@Override public int skyLight() { return skyLight; }
	@Override public ItemInfo mainHand() { return EMPTY; }
	@Override public ItemInfo slot(String slot) { return EMPTY; }
	@Override public List<ItemInfo> equipment() { return new ArrayList<>(); }
	@Override public List<EffectInfo> effects() { return effects; }
	@Override public VehicleInfo vehicle() { return vehicle; }
}
