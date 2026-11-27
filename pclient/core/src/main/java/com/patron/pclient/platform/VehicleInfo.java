package com.patron.pclient.platform;

/** Oyuncunun bindiği varlık. identity aynı varlık için aynıdır (hız hesabı için). */
public final class VehicleInfo {
	public final Object identity;
	public final String name;
	public final double x, z;
	public final boolean living;
	public final float health, maxHealth;

	public VehicleInfo(Object identity, String name, double x, double z, boolean living, float health, float maxHealth) {
		this.identity = identity;
		this.name = name;
		this.x = x;
		this.z = z;
		this.living = living;
		this.health = health;
		this.maxHealth = maxHealth;
	}
}
