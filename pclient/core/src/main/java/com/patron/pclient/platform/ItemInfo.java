package com.patron.pclient.platform;

/** Bir eşya yığını: Gfx.item'a verilecek nesne ve HUD'un okuduğu bilgiler. */
public final class ItemInfo {
	public final Object stack;
	public final boolean empty, damageable;
	public final int maxDamage, damage, count;
	public final String name;

	public ItemInfo(Object stack, boolean empty, boolean damageable, int maxDamage, int damage, int count, String name) {
		this.stack = stack;
		this.empty = empty;
		this.damageable = damageable;
		this.maxDamage = maxDamage;
		this.damage = damage;
		this.count = count;
		this.name = name;
	}
}
