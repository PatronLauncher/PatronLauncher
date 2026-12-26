package com.patron.pclient.fabric;

//#if MC >= 26.3
import com.mojang.blaze3d.Blaze3D;
//#endif
import com.patron.pclient.platform.Game;
import com.patron.pclient.platform.EffectInfo;
import com.patron.pclient.platform.ItemInfo;
import com.patron.pclient.platform.PlayerView;
import com.patron.pclient.platform.ModInfo;
import com.patron.pclient.platform.Pinger;
import com.patron.pclient.platform.PlayerModel;
import com.patron.pclient.platform.ServerBook;
import com.patron.pclient.platform.ServerEntry;
import java.util.stream.Collectors;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.metadata.ModMetadata;
import net.fabricmc.loader.api.metadata.Person;
import com.patron.pclient.platform.NewWorld;
import com.patron.pclient.platform.ScreenRef;
import com.patron.pclient.platform.WorldInfo;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.locale.Language;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FileUtil;
import net.minecraft.world.Difficulty;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPreset;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.level.storage.LevelSummary;
import java.net.URI;
import net.fabricmc.loader.api.FabricLoader;
import java.nio.file.Path;
import java.util.Locale;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.storage.LevelResource;

/** Minecraft 26.3 oyun bilgileri. */
public final class Game26 implements Game {
	private static Minecraft mc() { return Minecraft.getInstance(); }

	@Override public String minecraftVersion() { return SharedConstants.getCurrentVersion().name(); }
	@Override public Path gameDir() { return mc().gameDirectory.toPath(); }
	@Override public String languageCode() { return mc().options.languageCode; }
	@Override public String clipboard() { return mc().keyboardHandler.getClipboard(); }
	@Override public void setClipboard(String s) { mc().keyboardHandler.setClipboard(s); }
	@Override public boolean inWorld() { return mc().level != null; }
	@Override public boolean isLocalServer() { return mc().isLocalServer(); }
	@Override public int fps() { return mc().getFps(); }
	//#if MC >= 26.3
	@Override public boolean isKeyDown(int key) { return key != InputConstants.UNKNOWN.getValue() && InputConstants.isKeyDown(key); }
	@Override public String keyName(int key) { return InputConstants.Type.KEYBOARD.getOrCreate(key).getDisplayName().getString(); }
	//#else
	//$ // 26.3 öncesi GLFW: çekirdeğin (SDL) tuş kodları GLFW'ye çevrilir.
	//$ @Override public boolean isKeyDown(int key) {
	//$ 	int glfw = com.patron.pclient.platform.KeyCodes.toGlfw(key);
	//$ 	return glfw >= 0 && InputConstants.isKeyDown(mc().getWindow(), glfw);
	//$ }
	//$ @Override public String keyName(int key) {
	//$ 	String name = InputConstants.Type.KEYSYM.getOrCreate(com.patron.pclient.platform.KeyCodes.toGlfw(key)).getDisplayName().getString();
	//$ 	return name.length() == 1 ? name.toUpperCase(Locale.ROOT) : name;
	//$ }
	//#endif
	@Override public void execute(Runnable task) { mc().execute(task); }
	//#if MC >= 26.3
	@Override public void openUri(String uri) { Blaze3D.openUri(URI.create(uri)); }
	@Override public void openPath(Path path) { Blaze3D.openPath(path); }
	//#else
	//$ @Override public void openUri(String uri) { net.minecraft.util.Util.getPlatform().openUri(URI.create(uri)); }
	//$ @Override public void openPath(Path path) { net.minecraft.util.Util.getPlatform().openPath(path); }
	//#endif
	@Override public boolean isModLoaded(String modId) { return FabricLoader.getInstance().isModLoaded(modId); }
	@Override public String modVersion() { return PClientFabric.version; }
	@Override public boolean resourcePackActive(String id) { return mc().getResourcePackRepository().getSelectedIds().contains(id); }

	@Override public boolean toggleResourcePack(String id) {
		var repository = mc().getResourcePackRepository();
		repository.reload();
		if (repository.getSelectedIds().contains(id)) repository.removePack(id);
		else if (!repository.addPack(id)) return false;
		mc().options.updateResourcePacks(repository);
		return true;
	}

	@Override public String playerName() { return mc().getUser().getName(); }
	@Override public java.util.UUID characterUuid() { return mc().player == null ? null : mc().player.getUUID(); }
	@Override public java.util.UUID playerUuid() { return mc().getUser().getProfileId(); }
	/** 26.3 (SDL): karakter olayları için metin girişi açıkça başlatılmalıdır. */
	@Override public void textInput(boolean on) { if (mc().gui.screen() != null) mc().onTextInputFocusChange(mc().gui.screen(), on); }
	@Override public void switchSession(String name, String uuid, String token, String xuid, boolean local, Runnable done) {
		SessionSwap.run(name, uuid, token, xuid, local, done);
	}

	@Override public String worldKey() {
		Minecraft mc = mc();
		if (mc.level == null) return null;
		if (mc.getSingleplayerServer() != null) {
			Path root = mc.getSingleplayerServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
			return "sp:" + (root.getFileName() == null ? "world" : root.getFileName().toString());
		}
		if (mc.getCurrentServer() != null) return "mp:" + mc.getCurrentServer().ip.toLowerCase(Locale.ROOT);
		return null;
	}

	@Override public String dimension() {
		var level = mc().level;
		return level == null ? "" : level.dimension().identifier().toString();
	}

	@Override public double[] playerPos() {
		var p = mc().player;
		return p == null ? null : new double[] { p.getX(), p.getY(), p.getZ() };
	}

	@Override public int[] playerBlockPos() {
		var p = mc().player;
		if (p == null) return null;
		var pos = p.blockPosition();
		return new int[] { pos.getX(), pos.getY(), pos.getZ() };
	}

	@Override public boolean isValidAddress(String address) {
		return net.minecraft.client.multiplayer.resolver.ServerAddress.isValidAddress(address);
	}

	@Override public String currentServer() {
		var cur = mc().getCurrentServer();
		return cur == null ? null : cur.ip;
	}

	@Override public void disconnect() {
		if (mc().level != null) mc().disconnectFromWorld(net.minecraft.client.multiplayer.ClientLevel.DEFAULT_QUIT_MESSAGE);
	}

	@Override public void connect(String address, ScreenRef parent) {
		// Ebeveyn verilmezse (hazır oyuna "sunucuya katıl") geri dönüş o anki ekrana olur.
		var back = Screens26.unwrap(parent);
		ConnectScreen.startConnecting(back != null ? back : mc().gui.screen(), mc(), ServerAddress.parseString(address),
			new ServerData(address, address, ServerData.Type.OTHER), false, null);
	}

	@Override public void playChime(float pitch, float volume) {
		mc().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.AMETHYST_BLOCK_CHIME, pitch, volume));
	}

	@Override public void grabMouse() { mc().mouseHandler.grabMouse(); }

	@Override public String translate(String key) { return I18n.get(key); }

	@Override public boolean hasTranslation(String key) { return Language.getInstance().has(key); }

	/** Dünya yokken eşya bileşenleri hazır değildir; çağıran simgeye düşer. */
	@Override public Object itemStack(String id) {
		if (mc().level == null) return null;
		return new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(id)));
	}

	@Override public String gameModeName(String mode) { return GameType.byName(mode).getLongDisplayName().getString(); }

	@Override public String difficultyName(String difficulty) { return Difficulty.byName(difficulty).getDisplayName().getString(); }

	@Override public CompletableFuture<List<WorldInfo>> worlds() {
		try {
			var source = mc().getLevelSource();
			return source.loadLevelSummaries(source.findLevelCandidates()).thenApply(summaries -> {
				List<LevelSummary> sorted = new ArrayList<>(summaries);
				sorted.sort(null);
				List<WorldInfo> out = new ArrayList<>();
				for (LevelSummary w : sorted) {
					var icon = w.getIcon();
					out.add(new WorldInfo(w.getLevelId(), w.getLevelName(), w.getLastPlayed(), w.isHardcore(), w.hasCommands(), w.isLocked(),
						w.primaryActionActive() && !w.isLocked(), w.canDelete(), w.getGameMode().getLongDisplayName().getString(),
						w.getWorldVersionName().getString(), w.getInfo().getString(), icon != null && Files.isRegularFile(icon) ? icon : null));
				}
				return out;
			});
		} catch (Exception e) {
			CompletableFuture<List<WorldInfo>> failed = new CompletableFuture<>();
			failed.completeExceptionally(e);
			return failed;
		}
	}

	@Override public void openWorld(String id, ScreenRef parent) {
		mc().createWorldOpenFlows().openWorld(id, () -> mc().gui.setScreen(Screens26.unwrap(parent)));
	}

	@Override public boolean deleteWorld(String id) {
		try (var access = mc().getLevelSource().createAccess(id)) {
			access.deleteLevel();
			return true;
		} catch (Exception e) {
			PClientFabric.LOG.warn("Dünya silinemedi: {}", id, e);
			return false;
		}
	}

	private static final Map<String, ResourceKey<WorldPreset>> PRESETS = Map.of("normal", WorldPresets.NORMAL, "flat", WorldPresets.FLAT,
		"large", WorldPresets.LARGE_BIOMES, "amplified", WorldPresets.AMPLIFIED);

	@Override public boolean createWorld(NewWorld w, ScreenRef parent) {
		String id;
		try {
			id = FileUtil.findAvailableName(mc().getLevelSource().getBaseDir(), w.name, "");
		} catch (Exception e) {
			return false;
		}
		boolean hardcore = w.mode.equals("hardcore");
		GameType type = w.mode.equals("creative") ? GameType.CREATIVE : GameType.SURVIVAL;
		Difficulty diff = hardcore ? Difficulty.HARD : Difficulty.byName(w.difficulty);
		LevelSettings settings = new LevelSettings(w.name, type,
			new LevelSettings.DifficultySettings(diff, hardcore, false), w.cheats && !hardcore, WorldDataConfiguration.DEFAULT);
		long seed = WorldOptions.parseSeed(w.seed).orElse(WorldOptions.randomSeed());
		WorldOptions options = new WorldOptions(seed, w.structures, w.bonusChest && !hardcore);
		ResourceKey<WorldPreset> preset = PRESETS.get(w.type);
		PClientFabric.LOG.info("PClient: yeni dünya {} ({})", id, preset.identifier());
		mc().createWorldOpenFlows().createFreshLevel(id, settings, options,
			registries -> registries.lookupOrThrow(Registries.WORLD_PRESET).getOrThrow(preset).value().createWorldDimensions(), Screens26.unwrap(parent));
		return true;
	}

	@Override public ServerBook serverBook() { return new Servers26.Book(); }

	@Override public ServerEntry newServer(String name, String address) {
		return Servers26.wrap(new ServerData(name, address, ServerData.Type.OTHER));
	}

	@Override public Pinger newPinger() { return new Servers26.Ping(); }

	@Override public void join(ServerEntry server, ScreenRef parent) {
		ServerData d = Servers26.data(server);
		ConnectScreen.startConnecting(Screens26.unwrap(parent), mc(), ServerAddress.parseString(d.ip), d, false, null);
	}

	@Override public List<ModInfo> mods() {
		List<ModInfo> out = new ArrayList<>();
		for (ModContainer c : FabricLoader.getInstance().getAllMods()) {
			ModMetadata m = c.getMetadata();
			if (m.getId().equals("java")) continue;
			boolean nested = c.getContainingMod().isPresent(), game = m.getId().equals("minecraft");
			boolean library = nested || m.getId().equals("fabricloader") || (m.containsCustomValue("modmenu") && m.getCustomValue("modmenu").toString().contains("library"));
			Map<String, String> links = new java.util.LinkedHashMap<>();
			for (String key : List.of("homepage", "sources", "issues")) m.getContact().get(key).ifPresent(url -> links.put(key, url));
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

	@Override public PlayerModel playerModel() { return new PlayerModel26(); }

	@Override public void quit() { mc().stop(); }

	@Override public void showWindow() {
		long window = mc().getWindow().handle();
		//#if MC >= 26.3
		org.lwjgl.sdl.SDLVideo.SDL_ShowWindow(window);
		org.lwjgl.sdl.SDLVideo.SDL_RaiseWindow(window);
		//#else
		//$ org.lwjgl.glfw.GLFW.glfwShowWindow(window);
		//$ org.lwjgl.glfw.GLFW.glfwFocusWindow(window);
		//$ // Gizli pencere pencereli açılır; tam ekran isteniyorsa şimdi uygulanır.
		//$ if (mc().options.fullscreen().get() && !mc().getWindow().isFullscreen()) mc().getWindow().toggleFullScreen();
		//#endif
		mc().getSoundManager().refreshCategoryVolume(net.minecraft.sounds.SoundSource.MASTER);
	}

	@Override public PlayerView player() {
		var p = mc().player;
		return p == null ? null : new Player26(p);
	}

	@Override public long dayTime() { return mc().level == null ? -1 : mc().level.getOverworldClockTime(); }

	@Override public Object levelToken() { return mc().level; }

	@Override public byte[] resource(String path) {
		Identifier id = Identifier.tryParse(path);
		if (id == null) return null;
		try (java.io.InputStream in = mc().getResourceManager().open(id)) {
			return in.readAllBytes();
		} catch (java.io.IOException e) {
			return null;
		}
	}

	/** Kaynak paketleri değişince önizleme dokuları dünyanın blok modelleriyle birlikte yenilenir (BlockTextures). */
	@Override public Object resources() { return mc().getResourceManager(); }

	@Override public String singleplayerWorldName() {
		var server = mc().getSingleplayerServer();
		return server == null ? null : server.getWorldData().getLevelName();
	}

	@Override public int onlinePlayers() {
		var connection = mc().getConnection();
		return connection == null ? -1 : connection.getOnlinePlayers().size();
	}

	@Override public int ping() {
		Minecraft mc = mc();
		if (mc.player == null || mc.getConnection() == null || mc.hasSingleplayerServer()) return -1;
		net.minecraft.client.multiplayer.PlayerInfo info = mc.getConnection().getPlayerInfo(mc.player.getUUID());
		return info == null ? -1 : info.getLatency();
	}

	private net.minecraft.client.KeyMapping mapping(String key) {
		var o = mc().options;
		switch (key) {
			case "forward": return o.keyUp;
			case "left": return o.keyLeft;
			case "back": return o.keyDown;
			case "right": return o.keyRight;
			case "attack": return o.keyAttack;
			case "use": return o.keyUse;
			case "jump": return o.keyJump;
			default: throw new IllegalArgumentException("Bilinmeyen tuş: " + key);
		}
	}

	@Override public boolean keyDown(String key) { return mapping(key).isDown(); }

	@Override public String keyLabel(String key) { return mapping(key).getTranslatedKeyMessage().getString(); }

	@Override public boolean screenOpen() { return mc().gui.screen() != null; }

	@Override public boolean sendChat(String text) {
		var conn = mc().getConnection();
		if (conn == null) return false;
		if (text.startsWith("/")) conn.sendCommand(text.substring(1));
		else conn.sendChat(text);
		return true;
	}

	// Profil, oyun ayarları oluşmadan (istemci başlarken) yüklenebilir; o anda bırakılacak bir tuş yoktur.
	@Override public void setSprintDown(boolean down) { if (mc().options != null) mc().options.keySprint.setDown(down); }

	@Override public boolean toggleCrouch() { return mc().options.toggleCrouch().get(); }

	@Override public void setToggleCrouch(boolean on) { mc().options.toggleCrouch().set(on); }

	@Override public EffectInfo effect(String id, int amplifier, int durationTicks) {
		var holder = BuiltInRegistries.MOB_EFFECT.get(Identifier.parse(id)).orElseThrow();
		return Player26.effect(new net.minecraft.world.effect.MobEffectInstance(holder, durationTicks, amplifier));
	}

	/** Dünya yüklenmeden eşya oluşturulamaz (bileşenler bağlı değil). */
	@Override public ItemInfo item(String id) {
		if (mc().level == null) return null;
		return Player26.item(new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(id))));
	}

	private final List<net.minecraft.world.entity.item.PrimedTnt> nearbyTnt = new ArrayList<>();
	private final org.joml.Matrix4f tntMatrix = new org.joml.Matrix4f();
	private final org.joml.Vector4f tntVec = new org.joml.Vector4f();

	@Override public void trackTnt(double range) {
		Minecraft mc = mc();
		nearbyTnt.clear();
		if (mc.level == null || mc.player == null) return;
		for (net.minecraft.world.entity.Entity e : mc.level.entitiesForRendering())
			if (e instanceof net.minecraft.world.entity.item.PrimedTnt tnt && tnt.distanceToSqr(mc.player) <= range * range) nearbyTnt.add(tnt);
	}

	@Override public List<int[]> tntMarks(int screenWidth, int screenHeight) {
		List<int[]> out = new ArrayList<>();
		if (nearbyTnt.isEmpty()) return out;
		var cam = mc().gameRenderer.mainCamera();
		if (!cam.isInitialized()) return out;
		cam.getViewRotationProjectionMatrix(tntMatrix);
		var cp = cam.position();
		for (var tnt : nearbyTnt) {
			tntVec.set((float) (tnt.getX() - cp.x), (float) (tnt.getY() + 1.2 - cp.y), (float) (tnt.getZ() - cp.z), 1f);
			tntMatrix.transform(tntVec);
			if (tntVec.w <= 0.05f) continue;
			float nx = tntVec.x / tntVec.w, ny = tntVec.y / tntVec.w;
			if (Math.abs(nx) > 1.1f || Math.abs(ny) > 1.1f) continue;
			out.add(new int[] { Math.round((nx + 1) / 2 * screenWidth), Math.round((1 - ny) / 2 * screenHeight), tnt.getFuse() });
		}
		return out;
	}

	@Override public boolean smoothCamera() { return mc().options.smoothCamera; }

	@Override public void setSmoothCamera(boolean on) { mc().options.smoothCamera = on; }

	@Override public String cameraView() {
		var type = mc().options.getCameraType();
		return type == net.minecraft.client.CameraType.FIRST_PERSON ? "first" : type == net.minecraft.client.CameraType.THIRD_PERSON_FRONT ? "front" : "back";
	}

	@Override public void setCameraView(String view) {
		mc().options.setCameraType(view.equals("first") ? net.minecraft.client.CameraType.FIRST_PERSON
			: view.equals("front") ? net.minecraft.client.CameraType.THIRD_PERSON_FRONT : net.minecraft.client.CameraType.THIRD_PERSON_BACK);
	}

	@Override public double[] cameraPos() {
		var camera = mc().gameRenderer.mainCamera();
		if (!camera.isInitialized()) return null;
		var p = camera.position();
		return new double[] { p.x, p.y, p.z };
	}

	private final org.joml.Matrix4f projMatrix = new org.joml.Matrix4f();
	private final org.joml.Vector4f projVec = new org.joml.Vector4f();

	@Override public int[] project(double x, double y, double z, int screenWidth, int screenHeight) {
		var cam = mc().gameRenderer.mainCamera();
		if (!cam.isInitialized()) return null;
		cam.getViewRotationProjectionMatrix(projMatrix);
		var cp = cam.position();
		projVec.set((float) (x - cp.x), (float) (y - cp.y), (float) (z - cp.z), 1f);
		projMatrix.transform(projVec);
		if (projVec.w <= 0.05f) return null;
		float nx = projVec.x / projVec.w, ny = projVec.y / projVec.w;
		if (Math.abs(nx) > 1.1f || Math.abs(ny) > 1.1f) return null;
		return new int[] { Math.round((nx + 1) / 2 * screenWidth), Math.round((1 - ny) / 2 * screenHeight) };
	}

	@Override public void actionBar(String text) {
		if (mc().player != null) mc().player.sendOverlayMessage(net.minecraft.network.chat.Component.literal(text));
	}

	private static Identifier debugEntry(String entry) {
		return entry.equals("entity_hitboxes") ? net.minecraft.client.gui.components.debug.DebugScreenEntries.ENTITY_HITBOXES
			: net.minecraft.client.gui.components.debug.DebugScreenEntries.CHUNK_BORDERS;
	}

	@Override public Object debugStatus(String entry) {
		var entries = mc().debugEntries;
		return entries == null ? null : entries.getStatus(debugEntry(entry));
	}

	@Override public void forceDebug(String entry) {
		var entries = mc().debugEntries;
		if (entries == null) return;
		var on = net.minecraft.client.gui.components.debug.DebugScreenEntryStatus.ALWAYS_ON;
		if (entries.getStatus(debugEntry(entry)) != on) entries.setStatus(debugEntry(entry), on);
	}

	@Override public void setDebugStatus(String entry, Object status) {
		var entries = mc().debugEntries;
		if (entries != null) entries.setStatus(debugEntry(entry), (net.minecraft.client.gui.components.debug.DebugScreenEntryStatus) status);
	}

	@Override public void clearWeather() {
		var level = mc().level;
		if (level == null) return;
		level.setRainLevel(0);
		level.setThunderLevel(0);
	}

	@Override public float attackStrength() { return mc().player == null ? 1f : mc().player.getAttackStrengthScale(0f); }

	@Override public boolean chatScreenOpen() { return mc().gui.screen() instanceof net.minecraft.client.gui.screens.ChatScreen; }

	@Override public boolean loading() { return mc().gui.overlay() != null; }

	@Override public void applyVideoSettings(com.patron.pclient.platform.VideoSettings s) {
		var o = mc().options;
		// Önce "Şık" ön ayarı (doku süzme, mipmap vb.), sonra öneriler; Minecraft ön ayarı kendiliğinden "Özel" yapar.
		if (s.fancyGraphics()) o.graphicsPreset().set(net.minecraft.client.GraphicsPreset.FANCY);
		o.renderDistance().set(s.renderDistance());
		o.simulationDistance().set(s.simulationDistance());
		o.framerateLimit().set(s.maxFps());
		o.enableVsync().set(s.vsync());
		o.cloudStatus().set(s.fastClouds() ? net.minecraft.client.CloudStatus.FAST : net.minecraft.client.CloudStatus.FANCY);
		o.particles().set(s.reducedParticles() ? net.minecraft.server.level.ParticleStatus.DECREASED : net.minecraft.server.level.ParticleStatus.ALL);
		o.entityShadows().set(s.entityShadows());
		o.inactivityFpsLimit().set(s.throttleOnlyWhenMinimized() ? net.minecraft.client.InactivityFpsLimit.MINIMIZED : net.minecraft.client.InactivityFpsLimit.AFK);
		o.save();
	}
}
