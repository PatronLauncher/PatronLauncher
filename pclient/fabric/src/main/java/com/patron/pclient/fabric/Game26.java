package com.patron.pclient.fabric;

import com.mojang.blaze3d.Blaze3D;
import com.patron.pclient.PClient;
import com.patron.pclient.platform.Game;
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
	@Override public boolean isKeyDown(int key) { return key != InputConstants.UNKNOWN.getValue() && InputConstants.isKeyDown(key); }
	@Override public String keyName(int key) { return InputConstants.Type.KEYBOARD.getOrCreate(key).getDisplayName().getString(); }
	@Override public void execute(Runnable task) { mc().execute(task); }
	@Override public void openUri(String uri) { Blaze3D.openUri(URI.create(uri)); }
	@Override public void openPath(Path path) { Blaze3D.openPath(path); }
	@Override public boolean isModLoaded(String modId) { return FabricLoader.getInstance().isModLoaded(modId); }
	@Override public String modVersion() { return PClient.version; }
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
		ConnectScreen.startConnecting(Screens26.unwrap(parent), mc(), ServerAddress.parseString(address),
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
			PClient.LOG.warn("Dünya silinemedi: {}", id, e);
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
		PClient.LOG.info("PClient: yeni dünya {} ({})", id, preset.identifier());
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
}
