package com.patron.pclient.fabric;

//#if MC >= 1.21.9
import net.minecraft.util.Util;
//#else
//$ import net.minecraft.Util;
//#endif
import com.patron.pclient.platform.KeyCodes;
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
//#if MC >= 1.17
import net.minecraft.client.multiplayer.resolver.ServerAddress;
//#endif
import net.minecraft.client.resources.language.I18n;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
//#if MC >= 1.19.4
import net.minecraft.core.registries.Registries;
//#endif
import net.minecraft.locale.Language;
import net.minecraft.resources.Identifier;
//#if MC >= 1.16
import net.minecraft.resources.ResourceKey;
//#endif
import net.minecraft.sounds.SoundEvents;
//#if MC >= 1.21.9
import net.minecraft.util.FileUtil;
//#else
//$ import net.minecraft.FileUtil;
//#endif
import net.minecraft.world.Difficulty;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
//#if MC >= 1.19.4
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPreset;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
//#endif
import net.minecraft.world.level.storage.LevelSummary;
import java.net.URI;
import net.fabricmc.loader.api.FabricLoader;
import java.nio.file.Path;
import java.util.Locale;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
//#if MC >= 1.16
import net.minecraft.world.level.storage.LevelResource;
//#endif

/** Minecraft 1.21.11 oyun bilgileri. */
public final class Game121 implements Game {
	private static Minecraft mc() { return Minecraft.getInstance(); }

	//#if MC >= 1.21.6
	@Override public String minecraftVersion() { return SharedConstants.getCurrentVersion().name(); }
	//#else
	//$ @Override public String minecraftVersion() { return SharedConstants.getCurrentVersion().getName(); }
	//#endif

	private static net.minecraft.world.phys.Vec3 position(net.minecraft.client.Camera camera) {
		//#if MC >= 1.21.11
		return camera.position();
		//#else
		//$ return camera.getPosition();
		//#endif
	}
	@Override public Path gameDir() { return mc().gameDirectory.toPath(); }
	@Override public String languageCode() { return mc().options.languageCode; }
	@Override public String clipboard() { return mc().keyboardHandler.getClipboard(); }
	@Override public void setClipboard(String s) { mc().keyboardHandler.setClipboard(s); }
	@Override public boolean inWorld() { return mc().level != null; }
	@Override public boolean isLocalServer() { return mc().isLocalServer(); }
	@Override public int fps() { return Mc.fps(); }
	@Override public boolean isKeyDown(int key) {
		int glfw = KeyCodes.toGlfw(key);
		//#if MC >= 1.21.9
		return glfw >= 0 && InputConstants.isKeyDown(mc().getWindow(), glfw);
		//#else
		//$ return glfw >= 0 && InputConstants.isKeyDown(mc().getWindow().getWindow(), glfw);
		//#endif
	}
	@Override public String keyName(int key) {
		//#if MC >= 1.16
		String name = InputConstants.Type.KEYSYM.getOrCreate(KeyCodes.toGlfw(key)).getDisplayName().getString();
		//#else
		//$ // 1.16 öncesi tuşun görünen adı: klavye düzenindeki karakter, yoksa çeviri anahtarı.
		//$ int glfw = KeyCodes.toGlfw(key);
		//$ String typed = org.lwjgl.glfw.GLFW.glfwGetKeyName(glfw, -1);
		//$ String name = typed != null ? typed : I18n.get(InputConstants.Type.KEYSYM.getOrCreate(glfw).getName());
		//#endif
		// Eski sürümler harf tuşlarını küçük harfle adlandırır ("w"); her sürümde aynı görünsün.
		return name.length() == 1 ? name.toUpperCase(java.util.Locale.ROOT) : name;
	}
	@Override public void execute(Runnable task) { mc().execute(task); }
	@Override public void openUri(String uri) { Util.getPlatform().openUri(URI.create(uri)); }
	@Override public void openPath(Path path) {
		//#if MC >= 1.20.5
		Util.getPlatform().openPath(path);
		//#else
		//$ Util.getPlatform().openFile(path.toFile());
		//#endif
	}
	@Override public boolean isModLoaded(String modId) { return FabricLoader.getInstance().isModLoaded(modId); }
	@Override public String modVersion() { return PClientFabric.version; }
	//#if MC >= 1.15
	@Override public boolean resourcePackActive(String id) { return mc().getResourcePackRepository().getSelectedIds().contains(id); }
	//#else
	//$ @Override public boolean resourcePackActive(String id) {
	//$ 	return mc().getResourcePackRepository().getSelected().stream().anyMatch(p -> p.getId().equals(id));
	//$ }
	//#endif

	@Override public boolean toggleResourcePack(String id) {
		var repository = mc().getResourcePackRepository();
		//#if MC >= 1.19
		repository.reload();
		if (repository.getSelectedIds().contains(id)) repository.removePack(id);
		else if (!repository.addPack(id)) return false;
		mc().options.updateResourcePacks(repository);
		//#else
		//$ // 1.19 öncesi: seçim listesi elle değişir, ayarlar paket ekranındaki gibi güncellenip kaynaklar yeniden yüklenir.
		//$ // reload() açık paketleri kapatır; kullanımdaki kaynaklar bozulmasın diye yalnızca yeni paket için çağrılır.
		//#if MC >= 1.15
		//$ if (!repository.isAvailable(id)) repository.reload();
		//$ var selected = new ArrayList<>(repository.getSelectedIds());
		//$ if (selected.contains(id)) selected.remove(id);
		//$ else if (repository.isAvailable(id)) selected.add(id);
		//$ else return false;
		//$ repository.setSelected(selected);
		//#else
		//$ // 1.15 öncesi seçim kimlik değil paket nesneleriyle yapılır.
		//$ if (repository.getPack(id) == null) repository.reload();
		//$ var selected = new ArrayList<>(repository.getSelected());
		//$ if (!selected.removeIf(p -> p.getId().equals(id))) {
		//$ 	var pack = repository.getPack(id);
		//$ 	if (pack == null) return false;
		//$ 	selected.add(pack);
		//$ }
		//$ repository.setSelected(selected);
		//#endif
		//$ var o = mc().options;
		//$ o.resourcePacks.clear();
		//$ o.incompatibleResourcePacks.clear();
		//#if MC >= 1.15
		//$ for (var pack : repository.getSelectedPacks()) {
		//#else
		//$ for (var pack : repository.getSelected()) {
		//#endif
		//$ 	if (pack.isFixedPosition()) continue;
		//$ 	o.resourcePacks.add(pack.getId());
		//$ 	if (!pack.getCompatibility().isCompatible()) o.incompatibleResourcePacks.add(pack.getId());
		//$ }
		//$ o.save();
		//$ mc().reloadResourcePacks();
		//#endif
		return true;
	}

	@Override public String playerName() { return mc().getUser().getName(); }
	@Override public java.util.UUID characterUuid() { return mc().player == null ? null : mc().player.getUUID(); }
	//#if MC >= 1.19
	@Override public java.util.UUID playerUuid() { return mc().getUser().getProfileId(); }
	//#else
	//$ @Override public java.util.UUID playerUuid() { return mc().getUser().getGameProfile().getId(); }
	//#endif
	/** 1.21.11 (GLFW) karakter olaylarını hep gönderir; metin girişini açıp kapatmak gerekmez. */
	@Override public void textInput(boolean on) {}
	@Override public void switchSession(String name, String uuid, String token, String xuid, boolean local, Runnable done) {
		SessionSwap.run(name, uuid, token, xuid, local, done);
	}

	@Override public String worldKey() {
		Minecraft mc = mc();
		if (mc.level == null) return null;
		if (mc.getSingleplayerServer() != null) {
			//#if MC >= 1.16
			Path root = mc.getSingleplayerServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
			return "sp:" + (root.getFileName() == null ? "world" : root.getFileName().toString());
			//#else
			//$ // 1.16 öncesi sunucu dünya klasörünün adını doğrudan verir.
			//$ return "sp:" + mc.getSingleplayerServer().getLevelIdName();
			//#endif
		}
		if (mc.getCurrentServer() != null) return "mp:" + mc.getCurrentServer().ip.toLowerCase(Locale.ROOT);
		return null;
	}

	@Override public String dimension() {
		var level = mc().level;
		//#if MC >= 1.21.11
		return level == null ? "" : level.dimension().identifier().toString();
		//#elif MC >= 1.16
		//$ return level == null ? "" : level.dimension().location().toString();
		//#else
		//$ return level == null ? "" : net.minecraft.world.level.dimension.DimensionType.getName(level.dimension.getType()).toString();
		//#endif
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
		//#if MC >= 1.17
		return net.minecraft.client.multiplayer.resolver.ServerAddress.isValidAddress(address);
		//#else
		//$ // 1.16'da adres ayrıştırma SRV sorgusu yapar (ağ); burada yalnızca biçim denetlenir.
		//$ return address != null && address.matches("[A-Za-z0-9._-]{1,253}(:\\d{1,5})?");
		//#endif
	}

	@Override public String currentServer() {
		var cur = mc().getCurrentServer();
		return cur == null ? null : cur.ip;
	}

	@Override public void disconnect() {
		//#if MC >= 1.21.9
		if (mc().level != null) mc().disconnectFromWorld(net.minecraft.client.multiplayer.ClientLevel.DEFAULT_QUIT_MESSAGE);
		//#elif MC >= 1.21.6
		//$ if (mc().level != null) net.minecraft.client.gui.screens.PauseScreen.disconnectFromWorld(mc(), net.minecraft.client.multiplayer.ClientLevel.DEFAULT_QUIT_MESSAGE);
		//#else
		//$ // Duraklatma ekranındaki "Bağlantıyı kes" düğmesiyle aynı adımlar.
		//$ // disconnect() yalnızca "kaydediliyor" ekranını açar; sonraki ekranı (ana menü / sunucu listesi) çağıran seçer.
		//$ if (mc().level == null) return;
		//$ boolean local = mc().isLocalServer();
		//$ mc().level.disconnect();
		//#endif
		//#if MC >= 1.20.5 && MC < 1.21.6
		//$ var saving = new net.minecraft.client.gui.screens.GenericMessageScreen(net.minecraft.network.chat.Component.translatable("menu.savingLevel"));
		//#elif MC < 1.20.5
		//$ var saving = new net.minecraft.client.gui.screens.GenericDirtMessageScreen(net.minecraft.network.chat.Component.translatable("menu.savingLevel"));
		//#endif
		//#if MC >= 1.20.2 && MC < 1.21.6
		//$ var server = mc().getCurrentServer();
		//$ boolean realms = server != null && server.isRealm();
		//$ if (local) mc().disconnect(saving);
		//$ else mc().disconnect();
		//#elif MC < 1.20.2
		//$ boolean realms = mc().isConnectedToRealms();
		//$ if (local) mc().clearLevel(saving);
		//$ else mc().clearLevel();
		//#endif
		//#if MC < 1.21.6
		//$ var title = new net.minecraft.client.gui.screens.TitleScreen();
		//$ if (local) mc().setScreen(title);
		//#if MC >= 1.15
		//$ else if (realms) mc().setScreen(new com.mojang.realmsclient.RealmsMainScreen(title));
		//#else
		//$ else if (realms) new net.minecraft.realms.RealmsBridge().switchToRealms(title);
		//#endif
		//$ else mc().setScreen(new net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen(title));
		//#endif
	}

	@Override public void connect(String address, ScreenRef parent) {
		// Ebeveyn verilmezse (hazır oyuna "sunucuya katıl") geri dönüş o anki ekrana olur.
		var back = Screens121.unwrap(parent);
		startConnecting(back != null ? back : mc().screen, address, newServerData(address, address));
	}

	/** Sunucuya bağlanma (1.20.5'ten beri aktarım durumu parametresi var). */
	private static void startConnecting(net.minecraft.client.gui.screens.Screen parent, String address, ServerData data) {
		//#if MC >= 1.20.5
		ConnectScreen.startConnecting(parent, mc(), ServerAddress.parseString(address), data, false, null);
		//#elif MC >= 1.20
		//$ ConnectScreen.startConnecting(parent, mc(), ServerAddress.parseString(address), data, false);
		//#elif MC >= 1.17
		//$ ConnectScreen.startConnecting(parent, mc(), ServerAddress.parseString(address), data);
		//#else
		//$ // 1.16: bağlantı ekranı adresi kendisi çözer (SRV dahil, arka planda).
		//$ mc().setScreen(new ConnectScreen(parent, mc(), data));
		//#endif
	}

	/** Elle eklenen sunucu kaydı (1.20.2 öncesinde tür yerine "yerel ağ" bayrağı vardı). */
	private static ServerData newServerData(String name, String address) {
		//#if MC >= 1.20.2
		return new ServerData(name, address, ServerData.Type.OTHER);
		//#else
		//$ return new ServerData(name, address, false);
		//#endif
	}

	@Override public void playChime(float pitch, float volume) {
		//#if MC >= 1.17
		mc().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.AMETHYST_BLOCK_CHIME, pitch, volume));
		//#else
		//$ // Ametist 1.17'de geldi; en yakın ses nota bloğu çanı.
		//$ mc().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_CHIME, pitch, volume));
		//#endif
	}

	@Override public void grabMouse() { mc().mouseHandler.grabMouse(); }

	@Override public String translate(String key) { return I18n.get(key); }

	//#if MC >= 1.16
	@Override public boolean hasTranslation(String key) { return Language.getInstance().has(key); }
	//#else
	//$ @Override public boolean hasTranslation(String key) { return I18n.exists(key); }
	//#endif

	/** Dünya yokken eşya bileşenleri hazır değildir; çağıran simgeye düşer. */
	@Override public Object itemStack(String id) {
		if (mc().level == null) return null;
		return new ItemStack(Mc.item(Mc.id(id)));
	}

	@Override public String gameModeName(String mode) { return Mc.gameModeName(GameType.byName(mode)); }

	@Override public String difficultyName(String difficulty) { return Difficulty.byName(difficulty).getDisplayName().getString(); }

	//#if MC < 1.20.3
	//$ /**
	//$  * Daha yeni sürümde oynanmış dünyalar (dünya klasörü bütün sürümlerde ortak). 1.20.3'ten itibaren Minecraft açarken kendisi
	//$  * sorar; öncesinde bu denetim yalnızca Minecraft'ın dünya listesindedir ve dünya uyarısız açılıp bozulurdu.
	//$  */
	//$ private static final java.util.Set<String> TOO_NEW = java.util.concurrent.ConcurrentHashMap.newKeySet();
	//#endif

	//#if MC < 1.16
	//$ /** Dünya başka bir oyunda açık mı: 1.16+ oyunlar session.lock dosyasını kilitli tutar. */
	//$ private static boolean locked(java.io.File lock) {
	//$ 	if (!lock.isFile()) return false;
	//$ 	try (var channel = java.nio.channels.FileChannel.open(lock.toPath(), java.nio.file.StandardOpenOption.WRITE); var held = channel.tryLock()) {
	//$ 		return held == null;
	//$ 	} catch (java.nio.channels.OverlappingFileLockException | java.io.IOException e) {
	//$ 		return true;
	//$ 	}
	//$ }
	//#endif

	@Override public CompletableFuture<List<WorldInfo>> worlds() {
		try {
			var source = mc().getLevelSource();
			//#if MC >= 1.19
			return source.loadLevelSummaries(source.findLevelCandidates()).thenApply(summaries -> {
			//#else
			//$ return CompletableFuture.completedFuture(source.getLevelList()).thenApply(summaries -> {
			//#endif
				List<LevelSummary> sorted = new ArrayList<>(summaries);
				sorted.sort(null);
				List<WorldInfo> out = new ArrayList<>();
				for (LevelSummary w : sorted) {
					//#if MC < 1.20.3
					//$ boolean tooNew = w.askToOpenWorld();
					//$ if (tooNew) TOO_NEW.add(w.getLevelId());
					//$ else TOO_NEW.remove(w.getLevelId());
					//#elif MC < 1.21
					//$ boolean tooNew = false; // Minecraft açarken kendisi sorar (backupStatus)
					//#endif
					//#if MC >= 1.16
					var icon = w.getIcon();
					//#else
					//$ // 1.16 öncesi simge yalnızca dünya klasöründeki dosyadır; kilidi dosyadan anlaşılır, açıklama satırı yok.
					//$ var icon = source.getFile(w.getLevelId(), "icon.png");
					//#endif
					//#if MC >= 1.20.5
					boolean cheats = w.hasCommands(), playable = w.primaryActionActive() && !w.isLocked(), deletable = w.canDelete();
					//#else
					//#if MC >= 1.17
					//$ boolean cheats = w.hasCheats(), playable = !w.isDisabled() && !w.isLocked() && !tooNew, deletable = !w.isLocked();
					//#elif MC >= 1.16
					//$ boolean cheats = w.hasCheats(), playable = !w.isLocked() && !tooNew, deletable = !w.isLocked();
					//#else
					//$ boolean locked = locked(source.getFile(w.getLevelId(), "session.lock"));
					//$ boolean cheats = w.hasCheats(), playable = !locked && !tooNew, deletable = !locked;
					//#endif
					//#endif
					//#if MC >= 1.16
					out.add(new WorldInfo(w.getLevelId(), w.getLevelName(), w.getLastPlayed(), w.isHardcore(), cheats, w.isLocked(),
					//#else
					//$ out.add(new WorldInfo(w.getLevelId(), w.getLevelName(), w.getLastPlayed(), w.isHardcore(), cheats, locked,
					//#endif
						playable, deletable, Mc.gameModeName(w.getGameMode()),
						//#if MC >= 1.20.3
						w.getWorldVersionName().getString(), w.getInfo().getString(), icon != null && Files.isRegularFile(icon) ? icon : null));
						//#elif MC >= 1.19
						//$ w.getWorldVersionName().getString(), tooNew ? com.patron.pclient.L.t("worlds.tooNew") : w.getInfo().getString(), icon != null && Files.isRegularFile(icon) ? icon : null));
						//#elif MC >= 1.16
						//$ w.getWorldVersionName().getString(), tooNew ? com.patron.pclient.L.t("worlds.tooNew") : w.getInfo().getString(), icon != null && icon.isFile() ? icon.toPath() : null));
						//#else
						//$ w.getWorldVersionName().getString(), tooNew ? com.patron.pclient.L.t("worlds.tooNew") : "", icon != null && icon.isFile() ? icon.toPath() : null));
						//#endif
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
		//#if MC < 1.20.3
		//$ if (TOO_NEW.contains(id)) {
		//$ 	PClientFabric.LOG.warn("Dünya daha yeni bir sürümden, açılmadı: {}", id);
		//$ 	return;
		//$ }
		//#endif
		//#if MC >= 1.20.5
		mc().createWorldOpenFlows().openWorld(id, () -> mc().setScreen(Screens121.unwrap(parent)));
		//#elif MC >= 1.20.3
		//$ mc().createWorldOpenFlows().checkForBackupAndLoad(id, () -> mc().setScreen(Screens121.unwrap(parent)));
		//#elif MC >= 1.19
		//$ mc().createWorldOpenFlows().loadLevel(Screens121.unwrap(parent), id);
		//#elif MC >= 1.16
		//$ mc().loadLevel(id);
		//#else
		//$ // 1.16 öncesi: dünya seçim listesindeki gibi kayıtlı ad ile açılır.
		//$ var data = mc().getLevelSource().getDataTagFor(id);
		//$ mc().selectLevel(id, data == null ? id : data.getLevelName(), null);
		//#endif
	}

	@Override public boolean deleteWorld(String id) {
		//#if MC >= 1.16
		try (var access = mc().getLevelSource().createAccess(id)) {
			access.deleteLevel();
			return true;
		} catch (Exception e) {
			PClientFabric.LOG.warn("Dünya silinemedi: {}", id, e);
			return false;
		}
		//#else
		//$ boolean deleted = mc().getLevelSource().deleteLevel(id);
		//$ if (!deleted) PClientFabric.LOG.warn("Dünya silinemedi: {}", id);
		//$ return deleted;
		//#endif
	}

	//#if MC >= 1.19.4
	private static final Map<String, ResourceKey<WorldPreset>> PRESETS = Map.of("normal", WorldPresets.NORMAL, "flat", WorldPresets.FLAT,
		"large", WorldPresets.LARGE_BIOMES, "amplified", WorldPresets.AMPLIFIED);
	//#elif MC >= 1.16
	//$ /** 1.19 öncesi dünya türleri istemci sınıfında; düz dünya gizli alan olduğu için erişimciyle. */
	//$ private static net.minecraft.client.gui.screens.worldselection.WorldPreset preset(String type) {
	//$ 	switch (type) {
	//$ 		case "flat": return com.patron.pclient.mixin.Legacy118Accessors.Presets.pclient$flat();
	//$ 		case "large": return com.patron.pclient.mixin.Legacy118Accessors.Presets.pclient$large();
	//$ 		case "amplified": return net.minecraft.client.gui.screens.worldselection.WorldPreset.AMPLIFIED;
	//$ 		default: return net.minecraft.client.gui.screens.worldselection.WorldPreset.NORMAL;
	//$ 	}
	//$ }
	//#else
	//$ /** 1.16 öncesi dünya türü LevelType. */
	//$ private static net.minecraft.world.level.LevelType levelType(String type) {
	//$ 	switch (type) {
	//$ 		case "flat": return net.minecraft.world.level.LevelType.FLAT;
	//$ 		case "large": return net.minecraft.world.level.LevelType.LARGE_BIOMES;
	//$ 		case "amplified": return net.minecraft.world.level.LevelType.AMPLIFIED;
	//$ 		default: return net.minecraft.world.level.LevelType.NORMAL;
	//$ 	}
	//$ }
	//#endif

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
		//#if MC >= 1.19.4
		LevelSettings settings = new LevelSettings(w.name, type, hardcore, diff, w.cheats && !hardcore,
			//#if MC >= 1.21.11
			new net.minecraft.world.level.gamerules.GameRules(WorldDataConfiguration.DEFAULT.enabledFeatures()), WorldDataConfiguration.DEFAULT);
			//#elif MC >= 1.21.2
			//$ new net.minecraft.world.level.GameRules(WorldDataConfiguration.DEFAULT.enabledFeatures()), WorldDataConfiguration.DEFAULT);
			//#else
			//$ new net.minecraft.world.level.GameRules(), WorldDataConfiguration.DEFAULT);
			//#endif
		long seed = WorldOptions.parseSeed(w.seed).orElse(WorldOptions.randomSeed());
		WorldOptions options = new WorldOptions(seed, w.structures, w.bonusChest && !hardcore);
		ResourceKey<WorldPreset> preset = PRESETS.get(w.type);
		PClientFabric.LOG.info("PClient: yeni dünya {} ({})", id, preset);
		mc().createWorldOpenFlows().createFreshLevel(id, settings, options,
			//#if MC >= 1.20.3
			registries -> registries.lookupOrThrow(Registries.WORLD_PRESET).getOrThrow(preset).value().createWorldDimensions(), Screens121.unwrap(parent));
			//#else
			//$ registries -> registries.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(preset).value().createWorldDimensions());
			//#endif
		//#elif MC < 1.16
		//$ String text = w.seed == null ? "" : w.seed.trim();
		//$ long seed;
		//$ if (text.isEmpty()) seed = new java.util.Random().nextLong();
		//$ else {
		//$ 	try {
		//$ 		seed = Long.parseLong(text);
		//$ 	} catch (NumberFormatException e) {
		//$ 		seed = text.hashCode();
		//$ 	}
		//$ }
		//$ LevelSettings settings = new LevelSettings(seed, type, w.structures, hardcore, levelType(w.type));
		//$ if (w.bonusChest && !hardcore) settings.enableStartingBonusItems();
		//$ if (w.cheats && !hardcore) settings.enableSinglePlayerCommands();
		//$ PClientFabric.LOG.info("PClient: yeni dünya {} ({}, {})", id, w.type, diff);
		//$ mc().selectLevel(id, w.name, settings);
		//$ // 1.16 öncesi dünya ayarları zorluk taşımaz, dünya hep "Normal" açılır: seçilen zorluk açılan dünyaya verilir.
		//$ var server = mc().getSingleplayerServer();
		//$ if (server != null) server.execute(() -> server.setDifficulty(diff, true));
		//#else
		//$ LevelSettings settings = new LevelSettings(w.name, type, hardcore, diff, w.cheats && !hardcore,
		//$ 	new net.minecraft.world.level.GameRules(), net.minecraft.world.level.DataPackConfig.DEFAULT);
		//#if MC >= 1.18
		//$ long seed = net.minecraft.world.level.levelgen.WorldGenSettings.parseSeed(w.seed).orElse(new java.util.Random().nextLong());
		//$ var registries = net.minecraft.core.RegistryAccess.builtinCopy();
		//#else
		//$ // Tohum ekranındaki gibi: boşsa rastgele, sayıysa kendisi, değilse metnin karması.
		//$ String text = w.seed == null ? "" : w.seed.trim();
		//$ long seed;
		//$ if (text.isEmpty()) seed = new java.util.Random().nextLong();
		//$ else {
		//$ 	try {
		//$ 		seed = Long.parseLong(text);
		//$ 	} catch (NumberFormatException e) {
		//$ 		seed = text.hashCode();
		//$ 	}
		//$ }
		//$ var registries = net.minecraft.core.RegistryAccess.builtin();
		//#endif
		//$ var generation = preset(w.type).create(registries, seed, w.structures, w.bonusChest && !hardcore);
		//$ PClientFabric.LOG.info("PClient: yeni dünya {} ({})", id, w.type);
		//$ mc().createLevel(id, settings, registries, generation);
		//#endif
		return true;
	}

	@Override public ServerBook serverBook() { return new Servers121.Book(); }

	@Override public ServerEntry newServer(String name, String address) {
		return Servers121.wrap(newServerData(name, address));
	}

	@Override public Pinger newPinger() { return new Servers121.Ping(); }

	@Override public void join(ServerEntry server, ScreenRef parent) {
		ServerData d = Servers121.data(server);
		startConnecting(Screens121.unwrap(parent), d.ip, d);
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

	@Override public PlayerModel playerModel() {
		//#if MC >= 1.20.2
		return new PlayerModel121();
		//#elif MC >= 1.15
		//$ return new PlayerModel120();
		//#else
		//$ return new PlayerModel114();
		//#endif
	}

	@Override public void quit() { mc().stop(); }

	@Override public void showWindow() {
		var window = mc().getWindow();
		//#if MC >= 1.21.9
		long handle = window.handle();
		//#else
		//$ long handle = window.getWindow();
		//#endif
		org.lwjgl.glfw.GLFW.glfwShowWindow(handle);
		org.lwjgl.glfw.GLFW.glfwFocusWindow(handle);
		// Gizli pencere pencereli açılır; tam ekran isteniyorsa şimdi uygulanır.
		//#if MC >= 1.19
		if (mc().options.fullscreen().get() && !window.isFullscreen()) window.toggleFullScreen();
		//#else
		//$ if (mc().options.fullscreen && !window.isFullscreen()) window.toggleFullScreen();
		//#endif
		//#if MC >= 1.21.9
		mc().getSoundManager().refreshCategoryVolume(net.minecraft.sounds.SoundSource.MASTER);
		//#else
		//$ var master = net.minecraft.sounds.SoundSource.MASTER;
		//$ mc().getSoundManager().updateSourceVolume(master, mc().options.getSoundSourceVolume(master));
		//#endif
	}

	@Override public PlayerView player() {
		var p = mc().player;
		return p == null ? null : new Player121(p);
	}

	@Override public long dayTime() { return mc().level == null ? -1 : mc().level.getDayTime(); }

	@Override public Object levelToken() { return mc().level; }

	/** Etkin kaynak paketlerinden bir dosya (önizlemenin blok dokuları); yoksa null. */
	@Override public byte[] resource(String path) {
		try {
			//#if MC >= 1.19
			try (java.io.InputStream in = mc().getResourceManager().open(Mc.id(path))) {
				return bytes(in);
			}
			//#else
			//$ try (net.minecraft.server.packs.resources.Resource r = mc().getResourceManager().getResource(Mc.id(path)); java.io.InputStream in = r.getInputStream()) {
			//$ 	return bytes(in);
			//$ }
			//#endif
		} catch (java.io.IOException | RuntimeException e) {
			return null;
		}
	}

	private static byte[] bytes(java.io.InputStream in) throws java.io.IOException {
		java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
		byte[] buf = new byte[8192];
		for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
		return out.toByteArray();
	}

	/** Kaynak paketleri değişince önizleme dokuları dünyanın blok modelleriyle birlikte yenilenir (BlockTextures). */
	@Override public Object resources() { return mc().getResourceManager(); }

	@Override public String singleplayerWorldName() {
		var server = mc().getSingleplayerServer();
		//#if MC >= 1.16
		return server == null ? null : server.getWorldData().getLevelName();
		//#else
		//$ return server == null ? null : server.getLevelName();
		//#endif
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

	@Override public String keyLabel(String key) {
		//#if MC >= 1.16
		String name = mapping(key).getTranslatedKeyMessage().getString();
		//#else
		//$ String name = mapping(key).getTranslatedKeyMessage();
		//#endif
		// Eski sürümler harf tuşlarını küçük harfle adlandırır ("w"); her sürümde aynı görünsün.
		return name.length() == 1 ? name.toUpperCase(java.util.Locale.ROOT) : name;
	}

	@Override public boolean screenOpen() { return mc().screen != null; }

	@Override public boolean sendChat(String text) {
		//#if MC >= 1.19
		var conn = mc().getConnection();
		if (conn == null) return false;
		if (text.startsWith("/")) conn.sendCommand(text.substring(1));
		else conn.sendChat(text);
		//#else
		//$ // 1.19 öncesi komutlar da sohbet iletisi olarak gider.
		//$ if (mc().getConnection() == null || mc().player == null) return false;
		//$ mc().player.chat(text);
		//#endif
		return true;
	}

	// Profil, oyun ayarları oluşmadan (istemci başlarken) yüklenebilir; o anda bırakılacak bir tuş yoktur.
	//#if MC >= 1.15
	@Override public void setSprintDown(boolean down) { if (mc().options != null) mc().options.keySprint.setDown(down); }
	//#else
	//$ // 1.15 öncesi tuş durumu yalnızca bağlı olduğu tuş üzerinden değişir.
	//$ @Override public void setSprintDown(boolean down) {
	//$ 	if (mc().options != null) net.minecraft.client.KeyMapping.set(InputConstants.getKey(mc().options.keySprint.saveString()), down);
	//$ }
	//#endif

	//#if MC >= 1.19
	@Override public boolean toggleCrouch() { return mc().options.toggleCrouch().get(); }

	@Override public void setToggleCrouch(boolean on) { mc().options.toggleCrouch().set(on); }
	//#elif MC >= 1.15
	//$ @Override public boolean toggleCrouch() { return mc().options.toggleCrouch; }
	//$
	//$ @Override public void setToggleCrouch(boolean on) { mc().options.toggleCrouch = on; }
	//#else
	//$ // Eğilme tuşunu bas-bırak yapma ayarı 1.15'te geldi; öncesinde Crouch114.
	//$ @Override public boolean toggleCrouch() { return Crouch114.toggle; }
	//$
	//$ @Override public void setToggleCrouch(boolean on) { Crouch114.set(on); }
	//#endif

	@Override public EffectInfo effect(String id, int amplifier, int durationTicks) {
		var holder = Mc.effect(Mc.id(id)).orElseThrow();
		return Player121.effect(new net.minecraft.world.effect.MobEffectInstance(holder, durationTicks, amplifier));
	}

	/** Dünya yüklenmeden eşya oluşturulamaz (bileşenler bağlı değil). */
	@Override public ItemInfo item(String id) {
		if (mc().level == null) return null;
		return Player121.item(new ItemStack(Mc.item(Mc.id(id))));
	}

	private final List<net.minecraft.world.entity.item.PrimedTnt> nearbyTnt = new ArrayList<>();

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
		for (var tnt : nearbyTnt) {
			int[] at = project(tnt.getX(), tnt.getY() + 1.2, tnt.getZ(), screenWidth, screenHeight);
			if (at == null) continue;
			//#if MC >= 1.17
			int fuse = tnt.getFuse();
			//#else
			//$ int fuse = tnt.getLife(); // getFuse burada yalnızca başlangıç süresidir
			//#endif
			out.add(new int[] { at[0], at[1], fuse });
		}
		return out;
	}

	@Override public boolean smoothCamera() { return mc().options.smoothCamera; }

	@Override public void setSmoothCamera(boolean on) { mc().options.smoothCamera = on; }

	//#if MC >= 1.15
	@Override public String cameraView() {
		var type = mc().options.getCameraType();
		return type == net.minecraft.client.CameraType.FIRST_PERSON ? "first" : type == net.minecraft.client.CameraType.THIRD_PERSON_FRONT ? "front" : "back";
	}

	@Override public void setCameraView(String view) {
		mc().options.setCameraType(view.equals("first") ? net.minecraft.client.CameraType.FIRST_PERSON
			: view.equals("front") ? net.minecraft.client.CameraType.THIRD_PERSON_FRONT : net.minecraft.client.CameraType.THIRD_PERSON_BACK);
	}
	//#else
	//$ // 1.15 öncesi görünüm sayıdır: 0 birinci şahıs, 1 arkadan, 2 önden.
	//$ @Override public String cameraView() {
	//$ 	int view = mc().options.thirdPersonView;
	//$ 	return view == 0 ? "first" : view == 2 ? "front" : "back";
	//$ }
	//$
	//$ @Override public void setCameraView(String view) {
	//$ 	mc().options.thirdPersonView = view.equals("first") ? 0 : view.equals("front") ? 2 : 1;
	//$ }
	//#endif

	@Override public double[] cameraPos() {
		var camera = mc().gameRenderer.getMainCamera();
		if (!camera.isInitialized()) return null;
		var p = position(camera);
		return new double[] { p.x, p.y, p.z };
	}

	//#if MC >= 1.19.3
	private final org.joml.Matrix4f projMatrix = new org.joml.Matrix4f();
	private final org.joml.Vector4f projVec = new org.joml.Vector4f();
	//#endif

	/**
	 * Dünya konumunun ekrandaki yeri (arayüz pikseli); kameranın arkasında ya da ekran dışındaysa null. Kameranın görüş × izdüşüm
	 * matrisi 26.3'teki Camera.getViewRotationProjectionMatrix karşılığıdır.
	 */
	@Override public int[] project(double x, double y, double z, int screenWidth, int screenHeight) {
		var renderer = mc().gameRenderer;
		var cam = renderer.getMainCamera();
		if (!cam.isInitialized()) return null;
		var cp = position(cam);
		float rx = (float) (x - cp.x), ry = (float) (y - cp.y), rz = (float) (z - cp.z);
		float fov = (float) ((com.patron.pclient.mixin.GameRendererAccessor) renderer).pclient$fov(cam, 0f, true);
		//#if MC >= 1.19.3
		projMatrix.set(renderer.getProjectionMatrix(fov));
		//#if MC < 1.20.5
		//$ projMatrix.rotateY((float) Math.PI); // 1.20.5 öncesi kamera uzayında ileri +Z'dir; Minecraft da çizerken 180° çevirir.
		//#endif
		projMatrix.rotate(cam.rotation().conjugate(new org.joml.Quaternionf()));
		projVec.set(rx, ry, rz, 1f);
		projMatrix.transform(projVec);
		float px = projVec.x, py = projVec.y, pw = projVec.w;
		//#elif MC >= 1.15
		//#if MC >= 1.17
		//$ var m = renderer.getProjectionMatrix(fov);
		//#else
		//$ var m = renderer.getProjectionMatrix(cam, 0f, true);
		//#endif
		//$ m.multiply(com.mojang.math.Vector3f.YP.rotationDegrees(180)); // Kamera uzayında ileri +Z'dir; Minecraft da çizerken 180° çevirir.
		//$ var q = cam.rotation().copy();
		//$ q.conj();
		//$ m.multiply(q);
		//$ var v = new com.mojang.math.Vector4f(rx, ry, rz, 1f);
		//$ v.transform(m);
		//$ float px = v.x(), py = v.y(), pw = v.w();
		//#else
		//$ // 1.15 öncesi izdüşüm sabit işlevli GL'dedir: kameranın bakış, yukarı ve sağ yönleri görüş uzayını verir,
		//$ // ardından oyunun perspektifi (görüş açısı, pencere oranı) uygulanır.
		//$ var forward = cam.getLookVector();
		//$ var up = cam.getUpVector();
		//$ var right = forward.cross(up);
		//$ double vx = rx * right.x + ry * right.y + rz * right.z, vy = rx * up.x + ry * up.y + rz * up.z;
		//$ double vz = rx * forward.x + ry * forward.y + rz * forward.z;
		//$ var window = mc().window;
		//$ double f = 1.0 / Math.tan(Math.toRadians(fov) / 2.0), aspect = (double) window.getWidth() / Math.max(1, window.getHeight());
		//$ float px = (float) (vx * f / aspect), py = (float) (vy * f), pw = (float) vz;
		//#endif
		if (pw <= 0.05f) return null;
		float nx = px / pw, ny = py / pw;
		if (Math.abs(nx) > 1.1f || Math.abs(ny) > 1.1f) return null;
		return new int[] { Math.round((nx + 1) / 2 * screenWidth), Math.round((1 - ny) / 2 * screenHeight) };
	}

	@Override public void actionBar(String text) {
		if (mc().player != null) mc().player.displayClientMessage(net.minecraft.network.chat.Component.literal(text), true);
	}

	//#if MC >= 1.21.9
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
	//#else
	//$ /** 1.21.8 ve öncesi: çarpışma kutuları ve yığın sınırları birer açık/kapalı anahtardır. */
	//$ private static boolean debugOn(String entry) {
	//$ 	if (entry.equals("entity_hitboxes")) return mc().getEntityRenderDispatcher().shouldRenderHitBoxes();
	//$ 	// Yığın sınırı durumu okunamaz; iki kez çevrilip ilk sonuç alınır (durum değişmez).
	//$ 	boolean flipped = mc().debugRenderer.switchRenderChunkborder();
	//$ 	mc().debugRenderer.switchRenderChunkborder();
	//$ 	return !flipped;
	//$ }
	//$
	//$ private static void setDebug(String entry, boolean on) {
	//$ 	if (entry.equals("entity_hitboxes")) mc().getEntityRenderDispatcher().setRenderHitBoxes(on);
	//$ 	else if (debugOn(entry) != on) mc().debugRenderer.switchRenderChunkborder();
	//$ }
	//$
	//$ @Override public Object debugStatus(String entry) { return mc().level == null ? null : debugOn(entry); }
	//$
	//$ @Override public void forceDebug(String entry) { if (!debugOn(entry)) setDebug(entry, true); }
	//$
	//$ @Override public void setDebugStatus(String entry, Object status) { setDebug(entry, (Boolean) status); }
	//#endif

	@Override public void clearWeather() {
		var level = mc().level;
		if (level == null) return;
		level.setRainLevel(0);
		level.setThunderLevel(0);
	}

	@Override public float attackStrength() { return mc().player == null ? 1f : mc().player.getAttackStrengthScale(0f); }

	@Override public boolean chatScreenOpen() { return mc().screen instanceof net.minecraft.client.gui.screens.ChatScreen; }

	@Override public boolean loading() { return mc().getOverlay() != null; }

	@Override public void applyVideoSettings(com.patron.pclient.platform.VideoSettings s) {
		var o = mc().options;
		// Önce "Şık" ön ayarı (doku süzme, mipmap vb.), sonra öneriler; Minecraft ön ayarı kendiliğinden "Özel" yapar.
		//#if MC >= 1.21.9
		if (s.fancyGraphics()) o.graphicsPreset().set(net.minecraft.client.GraphicsPreset.FANCY);
		//#elif MC >= 1.19
		//$ if (s.fancyGraphics()) o.graphicsMode().set(net.minecraft.client.GraphicsStatus.FANCY);
		//#else
		//#if MC >= 1.16
		//$ if (s.fancyGraphics()) o.graphicsMode = net.minecraft.client.GraphicsStatus.FANCY;
		//#else
		//$ if (s.fancyGraphics()) o.fancyGraphics = true;
		//#endif
		//$ o.renderDistance = s.renderDistance();
		//#if MC >= 1.18
		//$ o.simulationDistance = s.simulationDistance();
		//#endif
		//$ o.framerateLimit = s.maxFps();
		//$ o.enableVsync = s.vsync();
		//$ o.renderClouds = s.fastClouds() ? net.minecraft.client.CloudStatus.FAST : net.minecraft.client.CloudStatus.FANCY;
		//$ o.particles = s.reducedParticles() ? net.minecraft.client.ParticleStatus.DECREASED : net.minecraft.client.ParticleStatus.ALL;
		//$ o.entityShadows = s.entityShadows();
		//#endif
		//#if MC >= 1.19
		o.renderDistance().set(s.renderDistance());
		o.simulationDistance().set(s.simulationDistance());
		o.framerateLimit().set(s.maxFps());
		o.enableVsync().set(s.vsync());
		o.cloudStatus().set(s.fastClouds() ? net.minecraft.client.CloudStatus.FAST : net.minecraft.client.CloudStatus.FANCY);
		//#if MC >= 1.21.2
		o.particles().set(s.reducedParticles() ? net.minecraft.server.level.ParticleStatus.DECREASED : net.minecraft.server.level.ParticleStatus.ALL);
		//#else
		//$ o.particles().set(s.reducedParticles() ? net.minecraft.client.ParticleStatus.DECREASED : net.minecraft.client.ParticleStatus.ALL);
		//#endif
		o.entityShadows().set(s.entityShadows());
		//#endif
		// Hareketsizlikte kare hızı sınırı ayarı 1.21.2'de geldi.
		//#if MC >= 1.21.2
		o.inactivityFpsLimit().set(s.throttleOnlyWhenMinimized() ? net.minecraft.client.InactivityFpsLimit.MINIMIZED : net.minecraft.client.InactivityFpsLimit.AFK);
		//#endif
		o.save();
	}
}
