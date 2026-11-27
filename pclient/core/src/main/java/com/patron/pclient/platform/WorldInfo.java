package com.patron.pclient.platform;

import java.nio.file.Path;

/** Tek oyunculu dünya listesindeki bir dünya (sürüm katmanı oyunun kayıt özetinden doldurur). */
public final class WorldInfo {
	public final String id, name;
	public final long lastPlayed;
	public final boolean hardcore, cheats, locked, playable, deletable;
	/** Oyun modunun oyundaki adı, sürüm adı ve oyunun kısa bilgi satırı. */
	public final String gameModeName, versionName, info;
	/** Simge dosyası; yoksa null. */
	public final Path icon;

	public WorldInfo(String id, String name, long lastPlayed, boolean hardcore, boolean cheats, boolean locked, boolean playable,
		boolean deletable, String gameModeName, String versionName, String info, Path icon) {
		this.id = id;
		this.name = name;
		this.lastPlayed = lastPlayed;
		this.hardcore = hardcore;
		this.cheats = cheats;
		this.locked = locked;
		this.playable = playable;
		this.deletable = deletable;
		this.gameModeName = gameModeName;
		this.versionName = versionName;
		this.info = info;
		this.icon = icon;
	}
}
