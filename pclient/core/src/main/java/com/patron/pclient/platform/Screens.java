package com.patron.pclient.platform;

/** Ekran yönetimi. */
public interface Screens {
	void open(ScreenRef screen);

	ScreenRef current();

	/** Geçerli ekranı kapatır (üst ekranına döner). */
	void close();

	/** Minecraft'ın kendi ekranı: "title", "options", "multiplayer", "singleplayer", "language". */
	ScreenRef vanilla(String which);

	void playClick();
}
