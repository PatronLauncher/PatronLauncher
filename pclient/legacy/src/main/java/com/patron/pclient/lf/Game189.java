package com.patron.pclient.lf;

import com.patron.pclient.platform.EffectInfo;
import com.patron.pclient.platform.Game;
import com.patron.pclient.platform.Gfx;
import com.patron.pclient.platform.ItemInfo;
import com.patron.pclient.platform.ModInfo;
import com.patron.pclient.platform.NewWorld;
import com.patron.pclient.platform.Pinger;
import com.patron.pclient.platform.PlayerModel;
import com.patron.pclient.platform.PlayerView;
import com.patron.pclient.platform.ScreenRef;
import com.patron.pclient.platform.ServerBook;
import com.patron.pclient.platform.ServerEntry;
import com.patron.pclient.platform.VideoSettings;
import com.patron.pclient.platform.WorldInfo;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.metadata.ModMetadata;
import net.fabricmc.loader.api.metadata.Person;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.gui.screen.ConnectScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.client.option.GameOptions;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.resource.language.I18n;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.level.storage.LevelStorageAccess;
import net.minecraft.world.level.storage.LevelSummary;
import org.lwjgl.input.Keyboard;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;

/** Minecraft 1.8.9 oyun bilgileri. */
public final class Game189 implements Game {
	private static MinecraftClient mc() { return MinecraftClient.getInstance(); }

	//#if MC >= 1.12
	//$ @Override public String minecraftVersion() { return "1.12.2"; }
	//#else
	@Override public String minecraftVersion() { return "1.8.9"; }
	//#endif
	@Override public Path gameDir() { return mc().runDirectory.toPath(); }
	@Override public String languageCode() { return mc().options.language.toLowerCase(Locale.ROOT); }
	@Override public String clipboard() { return Screen.getClipboard(); }
	@Override public void setClipboard(String s) { Screen.setClipboard(s); }
	@Override public boolean inWorld() { return mc().world != null; }
	@Override public boolean isLocalServer() { return mc().isIntegratedServerRunning(); }
	@Override public int fps() { return MinecraftClient.getCurrentFps(); }

	@Override public boolean isKeyDown(int key) {
		int lwjgl = LwjglKeys.fromSdl(key);
		return lwjgl > 0 && Keyboard.isKeyDown(lwjgl);
	}

	@Override public String keyName(int key) {
		String name = GameOptions.getFormattedNameForKeyCode(LwjglKeys.fromSdl(key));
		// LWJGL 2'nin eski adları (RETURN, BACK, PRIOR…) oyuncuya anlamsız gelir.
		switch (name) {
			case "RETURN": return "Enter";
			case "NUMPADENTER": return "Num Enter";
			case "BACK": return "Backspace";
			case "PRIOR": return "Page Up";
			case "NEXT": return "Page Down";
			default: return name.length() == 1 ? name.toUpperCase(Locale.ROOT) : name;
		}
	}

	@Override public void execute(Runnable task) {
		if (mc().isOnThread()) task.run();
		else mc().submit(task);
	}

	@Override public void openUri(String uri) { Desktop189.open(uri); }
	@Override public void openPath(Path path) { Desktop189.open(path.toUri().toString()); }
	@Override public boolean isModLoaded(String modId) { return FabricLoader.getInstance().isModLoaded(modId); }
	@Override public String modVersion() { return PClientLegacy.version; }

	/** Çekirdek paketleri "file/<ad>" diye anar; 1.8.9 ayarlarında yalnızca dosya adı tutulur. */
	private static String packFile(String id) { return id.startsWith("file/") ? id.substring(5) : id; }

	@Override public boolean resourcePackActive(String id) { return mc().options.resourcePacks.contains(packFile(id)); }

	@Override public void releaseResourcePack(String id) { ResourcePacks189.release(packFile(id)); }

	@Override public boolean toggleResourcePack(String id) {
		String file = packFile(id);
		GameOptions o = mc().options;
		if (o.resourcePacks.contains(file)) o.resourcePacks.remove(file);
		else if (Files.isRegularFile(gameDir().resolve("resourcepacks").resolve(file)) || Files.isDirectory(gameDir().resolve("resourcepacks").resolve(file)))
			o.resourcePacks.add(file);
		else return false;
		o.incompatibleResourcePacks.remove(file);
		o.save();
		ResourcePacks189.apply();
		return true;
	}

	@Override public String playerName() { return mc().getSession().getUsername(); }
	@Override public java.util.UUID characterUuid() { return mc().player == null ? null : mc().player.getUuid(); }
	@Override public java.util.UUID playerUuid() { return mc().getSession().getProfile().getId(); }
	@Override public void textInput(boolean on) {}

	/**
	 * Oyun içinden hesap değiştirme (ve hazır bekleyen oyunun launcher'daki hesaba geçmesi). 1.8.9/1.12.2'de hesaba
	 * bağlı ayrı servis yoktur; sunucuya katılırken oturumun jetonu kullanılır. Dünyadayken oturum değişmez.
	 */
	@Override public void switchSession(String name, String uuid, String token, String xuid, boolean local, Runnable done) {
		execute(() -> {
			try {
				if (mc().world == null)
					((com.patron.pclient.lf.mixin.MinecraftSessionAccessor) mc()).pclient$setSession(
						new net.minecraft.client.util.Session(name, uuid.replace("-", ""), token, local ? "legacy" : "mojang"));
			} finally {
				done.run();
			}
		});
	}

	@Override public String worldKey() {
		MinecraftClient mc = mc();
		if (mc.world == null) return null;
		if (mc.getServer() != null) return "sp:" + mc.getServer().getLevelName();
		ServerInfo cur = mc.getCurrentServerEntry();
		return cur == null ? null : "mp:" + cur.address.toLowerCase(Locale.ROOT);
	}

	@Override public String dimension() {
		ClientWorld w = mc().world;
		if (w == null) return "";
		//#if MC >= 1.12
		//$ int type = w.dimension.getDimensionType().getId();
		//#else
		int type = w.dimension.getType();
		//#endif
		return type == -1 ? "minecraft:the_nether" : type == 1 ? "minecraft:the_end" : "minecraft:overworld";
	}

	@Override public double[] playerPos() {
		Entity p = mc().player;
		return p == null ? null : new double[] { p.x, p.y, p.z };
	}

	@Override public int[] playerBlockPos() {
		Entity p = mc().player;
		return p == null ? null : new int[] { MathHelper.floor(p.x), MathHelper.floor(p.y), MathHelper.floor(p.z) };
	}

	@Override public boolean isValidAddress(String address) {
		return address != null && address.matches("[A-Za-z0-9._-]{1,253}(:[0-9]{1,5})?");
	}

	@Override public String currentServer() {
		ServerInfo cur = mc().getCurrentServerEntry();
		return cur == null ? null : cur.address;
	}

	/** Duraklatma ekranındaki "Bağlantıyı kes" düğmesiyle aynı adımlar. */
	@Override public void disconnect() {
		MinecraftClient mc = mc();
		if (mc.world == null) return;
		boolean local = mc.isIntegratedServerRunning();
		mc.world.disconnect();
		mc.connect((ClientWorld) null);
		if (local) mc.setScreen(new TitleScreen());
		else mc.setScreen(new MultiplayerScreen(new TitleScreen()));
	}

	@Override public void connect(String address, ScreenRef parent) {
		Screen back = Screens189.unwrap(parent);
		ServerInfo data = new ServerInfo(address, address, false);
		mc().setCurrentServerEntry(data);
		mc().setScreen(new ConnectScreen(back != null ? back : mc().currentScreen, mc(), data));
	}

	@Override public void playChime(float pitch, float volume) {
		//#if MC >= 1.12
		//$ mc().getSoundManager().play(PositionedSoundInstance.method_12521(net.minecraft.sound.Sounds.BLOCK_NOTE_HARP, pitch));
		//#else
		mc().getSoundManager().play(PositionedSoundInstance.master(new Identifier("note.harp"), pitch));
		//#endif
	}

	@Override public void grabMouse() { mc().closeScreen(); }
	@Override public String translate(String key) {
		String biome = Player189.BIOME_NAMES.get(key);
		return biome != null ? biome : I18n.translate(key);
	}
	@Override public boolean hasTranslation(String key) { return !I18n.translate(key).equals(key); }

	@Override public Object itemStack(String id) {
		if (mc().world == null) return null;
		Item item = Item.REGISTRY.get(new Identifier(id));
		return item == null ? null : new ItemStack(item);
	}

	@Override public String gameModeName(String mode) { return I18n.translate("gameMode." + mode); }
	@Override public String difficultyName(String difficulty) { return I18n.translate("options.difficulty." + difficulty); }

	@Override public CompletableFuture<List<WorldInfo>> worlds() {
		return CompletableFuture.supplyAsync(() -> {
			try {
				List<LevelSummary> list = new ArrayList<>(mc().getCurrentSave().getLevelList());
				Collections.sort(list);
				List<WorldInfo> out = new ArrayList<>();
				Path saves = gameDir().resolve("saves");
				for (LevelSummary w : list) {
					Path icon = saves.resolve(w.getFileName()).resolve("icon.png");
					//#if MC >= 1.12
					//$ String mode = w.method_261() == null ? "survival" : w.method_261().getGameModeName();
					//#else
					String mode = w.getGameMode() == null ? "survival" : w.getGameMode().getName();
					//#endif
					String[] version = Worlds189.version(saves.resolve(w.getFileName()));
					boolean tooNew = version[1] != null;
					out.add(new WorldInfo(w.getFileName(), w.getDisplayName(), w.getLastPlayed(), w.isHardcore(), w.cheatsEnabled(), false,
						!tooNew, true, gameModeName(mode), version[0], tooNew ? version[1] : "", Files.isRegularFile(icon) ? icon : null));
				}
				return out;
			} catch (Exception e) {
				throw new RuntimeException(e);
			}
		});
	}

	@Override public void openWorld(String id, ScreenRef parent) {
		// Daha yeni sürümün dünyası 1.8.9/1.12.2'de açılırsa parçaları yeniden üretilip üzerine yazılır: açılmaz.
		if (Worlds189.version(gameDir().resolve("saves").resolve(id))[1] != null) {
			mc().setScreen(Screens189.unwrap(parent));
			return;
		}
		LevelStorageAccess save = mc().getCurrentSave();
		net.minecraft.world.level.LevelProperties props = save.getLevelProperties(id);
		mc().startIntegratedServer(id, props == null ? id : props.getLevelName(), null);
	}

	@Override public boolean deleteWorld(String id) {
		LevelStorageAccess save = mc().getCurrentSave();
		save.clearAll();
		boolean deleted = save.deleteLevel(id);
		if (!deleted) PClientLegacy.LOG.warn("Dünya silinemedi: " + id);
		return deleted;
	}

	@Override public boolean createWorld(NewWorld w, ScreenRef parent) { return Worlds189.create(w); }
	@Override public ServerBook serverBook() { return new Servers189.Book(); }
	@Override public ServerEntry newServer(String name, String address) { return Servers189.wrap(new ServerInfo(name, address, false)); }
	@Override public Pinger newPinger() { return new Servers189.Ping(); }

	@Override public void join(ServerEntry server, ScreenRef parent) {
		Screen back = Screens189.unwrap(parent);
		ServerInfo data = Servers189.data(server);
		mc().setCurrentServerEntry(data);
		mc().setScreen(new ConnectScreen(back != null ? back : mc().currentScreen, mc(), data));
	}

	@Override public List<ModInfo> mods() {
		List<ModInfo> out = new ArrayList<>();
		for (ModContainer c : FabricLoader.getInstance().getAllMods()) {
			ModMetadata m = c.getMetadata();
			if (m.getId().equals("java")) continue;
			boolean nested = c.getContainingMod().isPresent(), game = m.getId().equals("minecraft");
			boolean library = nested || m.getId().equals("fabricloader") || (m.containsCustomValue("modmenu") && m.getCustomValue("modmenu").toString().contains("library"));
			Map<String, String> links = new LinkedHashMap<>();
			for (String key : Arrays.asList("homepage", "sources", "issues")) m.getContact().get(key).ifPresent(url -> links.put(key, url));
			String authors = m.getAuthors().stream().map(Person::getName).collect(Collectors.joining(", "));
			out.add(new ModInfo(m.getId(), m.getName(), m.getVersion().getFriendlyString(), m.getDescription(),
				game ? "game" : library ? "library" : "mod", authors, String.join(", ", m.getLicense()), links, m.getIconPath(64).isPresent()));
		}
		return out;
	}

	@Override public byte[] modIcon(String id) throws java.io.IOException {
		ModContainer c = FabricLoader.getInstance().getModContainer(id).orElseThrow(() -> new java.io.IOException("mod yok: " + id));
		String path = c.getMetadata().getIconPath(64).orElseThrow(() -> new java.io.IOException("simge yok: " + id));
		return Files.readAllBytes(c.findPath(path).orElseThrow(() -> new java.io.IOException("simge dosyası yok: " + path)));
	}

	@Override public PlayerModel playerModel() { return new PlayerModel189(); }
	@Override public void quit() { mc().scheduleStop(); }

	@Override public PlayerView player() { return mc().player == null ? null : new Player189(mc().player); }
	@Override public long dayTime() { return mc().world == null ? -1 : mc().world.getTimeOfDay(); }
	@Override public Object levelToken() { return mc().world; }

	@Override public String singleplayerWorldName() {
		if (mc().getServer() == null || mc().world == null) return null;
		return mc().getServer().getWorld(0).getLevelProperties().getLevelName();
	}

	@Override public int onlinePlayers() {
		return mc().getNetworkHandler() == null ? -1 : mc().getNetworkHandler().getPlayerList().size();
	}

	@Override public int ping() {
		if (mc().getNetworkHandler() == null || mc().player == null || mc().isIntegratedServerRunning()) return -1;
		PlayerListEntry e = mc().getNetworkHandler().getPlayerListEntry(mc().player.getUuid());
		return e == null ? -1 : e.getLatency();
	}

	private static KeyBinding binding(String key) {
		GameOptions o = mc().options;
		switch (key) {
			case "forward": return o.forwardKey;
			case "left": return o.leftKey;
			case "back": return o.backKey;
			case "right": return o.rightKey;
			case "attack": return o.attackKey;
			case "use": return o.useKey;
			case "jump": return o.jumpKey;
			case "sneak": return o.sneakKey;
			case "sprint": return o.sprintKey;
			default: return null;
		}
	}

	@Override public boolean keyDown(String key) {
		KeyBinding b = binding(key);
		return b != null && b.isPressed();
	}

	@Override public String keyLabel(String key) {
		KeyBinding b = binding(key);
		if (b == null) return "";
		String name = GameOptions.getFormattedNameForKeyCode(b.getCode());
		return name.length() == 1 ? name.toUpperCase(Locale.ROOT) : name;
	}

	@Override public boolean screenOpen() { return mc().currentScreen != null; }

	@Override public boolean sendChat(String text) {
		if (mc().player == null) return false;
		mc().player.sendChatMessage(text);
		return true;
	}

	/** Modüller oyun ayarları okunmadan önce yüklenir; o sırada bırakılacak tuş da yoktur. */
	@Override public void setSprintDown(boolean down) { if (mc().options != null) KeyBinding.setKeyPressed(mc().options.sprintKey.getCode(), down); }

	/** 1.8.9/1.12.2'de oyunun "eğilme: aç/kapat" ayarı yok; PClient aynı davranışı kendisi sağlar. */
	@Override public boolean toggleCrouch() { return Crouch189.toggle; }
	@Override public void setToggleCrouch(boolean on) { Crouch189.set(on); }

	@Override public EffectInfo effect(String id, int amplifier, int durationTicks) {
		StatusEffect e = Effects189.byId(id);
		String name = e == null ? id : I18n.translate(e.getTranslationKey());
		return new EffectInfo(id, name, amplifier, durationTicks, false);
	}

	@Override public ItemInfo item(String id) {
		if (mc().world == null) return null;
		// Bloklar yeni adlarıyla da sorulur (oak_stairs, white_wool).
		Object stack = WorldBlocks189.item(id);
		if (stack == null) stack = itemStack(id);
		return stack == null ? null : Player189.item((ItemStack) stack);
	}

	@Override public void trackTnt(double range) { World189.trackTnt(range); }
	@Override public List<int[]> tntMarks(int screenWidth, int screenHeight) { return World189.tntMarks(screenWidth, screenHeight); }

	@Override public boolean smoothCamera() { return mc().options.smoothCameraEnabled; }
	@Override public void setSmoothCamera(boolean on) { mc().options.smoothCameraEnabled = on; }

	@Override public String cameraView() {
		int p = mc().options.perspective;
		return p == 1 ? "back" : p == 2 ? "front" : "first";
	}

	@Override public void setCameraView(String view) { mc().options.perspective = "back".equals(view) ? 1 : "front".equals(view) ? 2 : 0; }

	@Override public double[] cameraPos() { return World189.cameraPos(); }

	@Override public int[] project(double x, double y, double z, int screenWidth, int screenHeight) {
		return World189.project(x, y, z, screenWidth, screenHeight);
	}

	@Override public void actionBar(String text) { mc().inGameHud.setOverlayMessage(text, false); }

	@Override public Object debugStatus(String entry) {
		if ("entity_hitboxes".equals(entry)) return mc().getEntityRenderManager().getRenderHitboxes();
		if ("chunk_borders".equals(entry)) return chunkBorders();
		return null;
	}

	/** 1.12.2: F3+G görüntüsü (durum alanı gizli; değiştirip geri alınarak okunur). 1.8.9: PClient'ın kendi çizimi. */
	private boolean chunkBorders() {
		//#if MC >= 1.12
		//$ boolean flipped = mc().debugRenderer.toggleChunkBorders();
		//$ mc().debugRenderer.toggleChunkBorders();
		//$ return !flipped;
		//#else
		return World189.chunkBorders;
		//#endif
	}

	@Override public void forceDebug(String entry) { setDebugStatus(entry, Boolean.TRUE); }

	@Override public void setDebugStatus(String entry, Object status) {
		if (!(status instanceof Boolean)) return;
		boolean on = (Boolean) status;
		if ("entity_hitboxes".equals(entry)) mc().getEntityRenderManager().setRenderHitboxes(on);
		if ("chunk_borders".equals(entry)) {
			//#if MC >= 1.12
			//$ if (chunkBorders() != on) mc().debugRenderer.toggleChunkBorders();
			//#else
			World189.chunkBorders = on;
			//#endif
		}
	}

	@Override public void clearWeather() {
		if (mc().world == null) return;
		mc().world.setRainGradient(0f);
		mc().world.setThunderGradient(0f);
	}

	/** 1.8.9'da saldırı bekleme süresi yok (her vuruş tam güçtür). */
	@Override public float attackStrength() {
		//#if MC >= 1.12
		//$ return mc().player == null ? 1f : mc().player.method_13275(0f);
		//#else
		return 1f;
		//#endif
	}
	@Override public boolean chatScreenOpen() { return mc().currentScreen instanceof ChatScreen; }
	@Override public boolean loading() { return false; }

	@Override public void applyVideoSettings(VideoSettings s) {
		GameOptions o = mc().options;
		o.viewDistance = Math.min(16, s.renderDistance());
		o.maxFramerate = s.maxFps();
		o.vsync = s.vsync();
		o.fancyGraphics = s.fancyGraphics();
		o.cloudMode = s.fastClouds() ? 1 : 2;
		o.particle = s.reducedParticles() ? 1 : 0;
		o.entityShadows = s.entityShadows();
		o.save();
	}

	@Override public byte[] resource(String path) {
		try (java.io.InputStream in = mc().getResourceManager().getResource(new Identifier(path)).getInputStream()) {
			java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
			byte[] buf = new byte[8192];
			for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
			return out.toByteArray();
		} catch (java.io.IOException | RuntimeException e) {
			return null;
		}
	}

	/** Kaynak paketleri değişince önizleme dokuları dünyanın blok modelleriyle birlikte yenilenir (BlockTextures). */
	@Override public Object resources() { return mc().getResourceManager(); }

	/** Eski sürümler hazır bekletilmez. */
	@Override public void showWindow() { Warm189.show(); }

	/** Gfx'i kullanmayan derleyici uyarısı olmasın diye. */
	static Gfx gfx() { return Gfx189.INSTANCE; }
}
