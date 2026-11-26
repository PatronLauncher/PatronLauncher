package com.patron.pclient.platform;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.HashSet;
import java.util.Set;

/** Testler için oyun: dil, pano ve basılı tuşlar ayarlanabilir. */
public class FakeGame implements Game {
	public String language = "en_us";
	public String clipboard = "";
	public boolean inWorld;
	public final Set<Integer> keysDown = new HashSet<>();

	/** Platform'u bu oyunla ve kayıt tutan sahte çizim yüzeyinin yazı tipiyle kurar. */
	public static FakeGame install() {
		FakeGame game = new FakeGame();
		Platform.init(game, null, null, RecordingGfx.FONTS, Paths.get("build", "test-config"));
		return game;
	}

	@Override public String minecraftVersion() { return "26.3"; }
	@Override public Path gameDir() { return Paths.get("build", "test-game"); }
	@Override public String languageCode() { return language; }
	@Override public String clipboard() { return clipboard; }
	@Override public void setClipboard(String s) { clipboard = s; }
	@Override public boolean inWorld() { return inWorld; }
	@Override public boolean isLocalServer() { return false; }
	@Override public int fps() { return 60; }
	@Override public boolean isKeyDown(int key) { return keysDown.contains(key); }
	@Override public String keyName(int key) { return Keys.name(key); }
}
