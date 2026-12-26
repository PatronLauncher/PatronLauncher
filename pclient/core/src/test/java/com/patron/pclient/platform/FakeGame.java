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
	/** worldKey() yanıtı; null ise dünyadayken "sp:test". */
	public String worldKey;
	/** Oyuncu (null: dünyada oyuncu yok). */
	public PlayerView player;
	public boolean sprintDown, toggleCrouch;
	/** false: hiçbir sunucu adresi geçerli sayılmaz. */
	public boolean addressesValid = true;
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
	public Path gameDir = Paths.get("build", "test-game");

	@Override public Path gameDir() { return gameDir; }
	@Override public String languageCode() { return language; }
	@Override public String clipboard() { return clipboard; }
	@Override public void setClipboard(String s) { clipboard = s; }
	@Override public boolean inWorld() { return inWorld; }
	/** Kendi dünyasında mı. */
	public boolean local;

	@Override public boolean isLocalServer() { return local; }

	@Override public int fps() { return 60; }
	@Override public boolean isKeyDown(int key) { return keysDown.contains(key); }
	@Override public String keyName(int key) { return Keys.name(key); }
	@Override public void execute(Runnable task) { task.run(); }
	@Override public void openUri(String uri) {}
	@Override public void openPath(Path path) {}
	/** isModLoaded() için yüklü sayılan mod kimlikleri. */
	public final Set<String> loadedMods = new HashSet<>();

	@Override public boolean isModLoaded(String modId) { return loadedMods.contains(modId); }
	@Override public String modVersion() { return "test"; }
	@Override public boolean resourcePackActive(String id) { return activePacks.contains(id); }
	public final Set<String> activePacks = new HashSet<>();
	@Override public boolean toggleResourcePack(String id) { return true; }
	@Override public String playerName() { return "Player"; }
	public java.util.UUID uuid = new java.util.UUID(0, 1), character;
	public String server;

	@Override public java.util.UUID playerUuid() { return uuid; }
	@Override public java.util.UUID characterUuid() { return character; }
	@Override public void textInput(boolean on) {}
	@Override public void switchSession(String name, String uuid, String token, String xuid, boolean local, Runnable done) { done.run(); }
	@Override public String worldKey() { return worldKey != null ? worldKey : inWorld ? "sp:test" : null; }
	@Override public String dimension() { return inWorld ? "minecraft:overworld" : ""; }
	@Override public double[] playerPos() { return inWorld ? new double[] { 0.5, 64, 0.5 } : null; }
	@Override public int[] playerBlockPos() { return inWorld ? new int[] { 0, 64, 0 } : null; }
	@Override public boolean isValidAddress(String address) { return addressesValid && address != null && !address.trim().isEmpty() && !address.contains(" "); }
	@Override public String currentServer() { return server; }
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

	/** Bellekte tutulan sunucu kaydı (ping'lenmez). */
	public static final class Server implements ServerEntry {
		private String name, address;

		Server(String name, String address) {
			this.name = name;
			this.address = address;
		}

		@Override public String name() { return name; }
		@Override public String address() { return address; }
		@Override public void set(String name, String address) { this.name = name; this.address = address; }
		@Override public State state() { return State.INITIAL; }
		@Override public void resetPing() {}
		@Override public long ping() { return -1; }
		@Override public boolean hasPlayers() { return false; }
		@Override public int online() { return 0; }
		@Override public int max() { return 0; }
		@Override public Object motd() { return null; }
		@Override public String motdText() { return ""; }
		@Override public String version() { return null; }
		@Override public byte[] icon() { return null; }
	}

	public final java.util.List<ServerEntry> savedServers = new java.util.ArrayList<>();

	@Override public ServerBook serverBook() {
		return new ServerBook() {
			@Override public void load() {}
			@Override public void save() { calls.add("save servers"); }
			@Override public int size() { return savedServers.size(); }
			@Override public ServerEntry get(int index) { return savedServers.get(index); }
			@Override public ServerEntry find(String address) {
				for (ServerEntry e : savedServers) if (e.address().equals(address)) return e;
				return null;
			}
			@Override public void add(ServerEntry entry) { savedServers.add(entry); }
			@Override public void remove(ServerEntry entry) { savedServers.remove(entry); }
		};
	}
	@Override public ServerEntry newServer(String name, String address) { return new Server(name, address); }
	@Override public Pinger newPinger() {
		return new Pinger() {
			@Override public void ping(ServerEntry entry) {}
			@Override public void tick() {}
			@Override public void stop() {}
		};
	}
	@Override public void join(ServerEntry server, ScreenRef parent) { calls.add("join " + server.address()); }
	@Override public java.util.List<ModInfo> mods() { return java.util.Collections.emptyList(); }
	@Override public byte[] modIcon(String id) throws java.io.IOException { throw new java.io.IOException("yok"); }
	@Override public PlayerModel playerModel() {
		return new PlayerModel() {
			@Override public void draw(Gfx g, int x, int y, int w, int h, int mouseX, int mouseY, float delta) {}
			@Override public boolean mouseClicked(double x, double y, int button) { return false; }
			@Override public boolean mouseDragged(double x, double y, int button, double dx, double dy) { return false; }
			@Override public boolean mouseReleased(double x, double y, int button) { return false; }
		};
	}
	@Override public void quit() { calls.add("quit"); }
	@Override public void showWindow() { calls.add("show"); }
	@Override public PlayerView player() { return player; }
	@Override public long dayTime() { return inWorld ? 6000 : -1; }
	@Override public Object levelToken() { return inWorld ? this : null; }
	@Override public String singleplayerWorldName() { return null; }
	@Override public int onlinePlayers() { return -1; }
	@Override public int ping() { return -1; }
	@Override public boolean keyDown(String key) { return false; }
	@Override public String keyLabel(String key) { return key.substring(0, 1).toUpperCase(); }
	@Override public boolean screenOpen() { return false; }
	@Override public boolean sendChat(String text) { calls.add("chat " + text); return true; }
	@Override public void setSprintDown(boolean down) { sprintDown = down; }
	@Override public boolean toggleCrouch() { return toggleCrouch; }
	@Override public void setToggleCrouch(boolean on) { toggleCrouch = on; }
	@Override public EffectInfo effect(String id, int amplifier, int durationTicks) { return new EffectInfo(id, id, amplifier, durationTicks, false); }
	/** Oyunda var olan eşyalar; diğerleri eski sürümlerdeki gibi bilinmez (null). */
	public final java.util.Map<String, ItemInfo> items = new java.util.HashMap<>();
	@Override public ItemInfo item(String id) { return items.get(id); }
	@Override public void trackTnt(double range) {}
	@Override public java.util.List<int[]> tntMarks(int screenWidth, int screenHeight) { return new java.util.ArrayList<>(); }
	public boolean smoothCamera;
	public String cameraView = "first";
	@Override public boolean smoothCamera() { return smoothCamera; }
	@Override public void setSmoothCamera(boolean on) { smoothCamera = on; }
	@Override public String cameraView() { return cameraView; }
	@Override public void setCameraView(String view) { cameraView = view; }
	@Override public double[] cameraPos() { return inWorld ? new double[] { 0, 65.6, 0 } : null; }
	@Override public int[] project(double x, double y, double z, int screenWidth, int screenHeight) { return null; }
	@Override public void actionBar(String text) { calls.add("actionbar " + text); }
	@Override public Object debugStatus(String entry) { return null; }
	@Override public void forceDebug(String entry) {}
	@Override public void setDebugStatus(String entry, Object status) {}
	@Override public void clearWeather() {}
	@Override public float attackStrength() { return 1f; }
	@Override public boolean chatScreenOpen() { return false; }
	/** true: oyun hâlâ yükleniyor. */
	public boolean loading;
	@Override public boolean loading() { return loading; }
	/** Son uygulanan video ayarları (null: hiç uygulanmadı). */
	public VideoSettings videoSettings;
	@Override public void applyVideoSettings(VideoSettings s) { videoSettings = s; calls.add("video"); }
}
