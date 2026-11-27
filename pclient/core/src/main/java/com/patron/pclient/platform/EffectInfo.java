package com.patron.pclient.platform;

/** Etkin bir iksir etkisi. id ör. "minecraft:speed"; name oyunun dilinde (seviyesiz). */
public final class EffectInfo {
	public final String id, name;
	public final int amplifier, durationTicks;
	public final boolean infinite;

	public EffectInfo(String id, String name, int amplifier, int durationTicks, boolean infinite) {
		this.id = id;
		this.name = name;
		this.amplifier = amplifier;
		this.durationTicks = durationTicks;
		this.infinite = infinite;
	}
}
