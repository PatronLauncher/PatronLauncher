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
	/** Oyun durumunu değiştiren çağrılar, sırasıyla ("connect <adres>", "disconnect", …). */
	public final java.util.List<String> calls = new java.util.ArrayList<>();
	/** Son createWorld çağrısının formu. */
	public NewWorld createdWorld;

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
	@Override public void execute(Runnable task) { task.run(); }
	@Override public void openUri(String uri) {}
	@Override public void openPath(Path path) {}
	@Override public boolean isModLoaded(String modId) { return false; }
	@Override public String modVersion() { return "test"; }
	@Override public boolean resourcePackActive(String id) { return false; }
	@Override public boolean toggleResourcePack(String id) { return true; }
	@Override public String playerName() { return "Player"; }
	@Override public java.util.UUID playerUuid() { return new java.util.UUID(0, 1); }
	@Override public void textInput(boolean on) {}
	@Override public void switchSession(String name, String uuid, String token, String xuid, boolean local, Runnable done) { done.run(); }
	@Override public String worldKey() { return inWorld ? "sp:test" : null; }
	@Override public String dimension() { return inWorld ? "minecraft:overworld" : ""; }
	@Override public double[] playerPos() { return inWorld ? new double[] { 0.5, 64, 0.5 } : null; }
	@Override public int[] playerBlockPos() { return inWorld ? new int[] { 0, 64, 0 } : null; }
	@Override public boolean isValidAddress(String address) { return address != null && !address.trim().isEmpty() && !address.contains(" "); }
	@Override public String currentServer() { return null; }
	@Override public void disconnect() { calls.add("disconnect"); }
	@Override public void connect(String address, ScreenRef parent) { calls.add("connect " + address); }
	@Override public void playChime(float pitch, float volume) { calls.add("chime"); }
	@Override public void grabMouse() {}
	@Override public String translate(String key) { return key; }
	@Override public boolean hasTranslation(String key) { return false; }
	@Override public Object itemStack(String id) { return null; }
	@Override public String gameModeName(String mode) { return "Mode " + mode; }
	@Override public String difficultyName(String difficulty) { return "Difficulty " + difficulty; }
	@Override public java.util.concurrent.CompletableFuture<java.util.List<WorldInfo>> worlds() {
		return java.util.concurrent.CompletableFuture.completedFuture(java.util.Collections.<WorldInfo>emptyList());
	}
	@Override public void openWorld(String id, ScreenRef parent) { calls.add("open " + id); }
	@Override public boolean deleteWorld(String id) { calls.add("delete " + id); return true; }
	@Override public boolean createWorld(NewWorld world, ScreenRef parent) { createdWorld = world; return true; }
}
