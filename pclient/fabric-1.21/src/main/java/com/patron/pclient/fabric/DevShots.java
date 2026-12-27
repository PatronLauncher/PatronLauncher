package com.patron.pclient.fabric;

import com.patron.pclient.gui.BuildsScreen;
import com.patron.pclient.gui.ComingSoonScreen;
import com.patron.pclient.gui.HudEditorScreen;
import com.patron.pclient.gui.ModuleSettingsScreen;
import com.patron.pclient.gui.ModulesScreen;
import com.patron.pclient.gui.PClientHomeScreen;
import com.patron.pclient.module.ModuleManager;
import com.patron.pclient.modules.SoonModule;
import java.io.File;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;

/**
 * Yalnızca geliştirme: -Dpclient.devshots=<klasör> verilirse ana menüden sonra PClient ekranlarını
 * sırayla açıp ekran görüntüsü alır ve oyunu kapatır. Normal oyunda hiçbir şey yapmaz.
 */
public final class DevShots {
	private static final String DIR = System.getProperty("pclient.devshots");
	private static final String DEV_ACCOUNT = "11111111-1111-4111-8111-111111111111";
	private static int tick = -1;

	/** Ekran görüntüsü modu açık mı (yalnızca -Pdevshots ile). Açıkken menü arka planı saati sabitler ki çekimler karşılaştırılabilsin. */
	public static boolean active() { return DIR != null; }

	private record Shot(String name, Supplier<Screen> screen) {}

	/** -Pdevworld: ekran çekimlerini atlar, yalnızca dünya listesi ve oyun içi denetimler yapılır. */
	private static final boolean WORLD_ONLY = Boolean.getBoolean("pclient.devworld");

	private static final List<Shot> ALL = List.of(
		new Shot("00-title", () -> HostScreen.of(new com.patron.pclient.gui.PClientTitleScreen())),
		new Shot("01-home", () -> HostScreen.of(new PClientHomeScreen())),
		new Shot("09-pause", () -> HostScreen.of(new com.patron.pclient.gui.PClientPauseScreen())),
		new Shot("02-modules", () -> HostScreen.of(new ModulesScreen(ModulesScreen.Tab.MODULES))),
		new Shot("03-settings", () -> HostScreen.of(new ModulesScreen(ModulesScreen.Tab.SETTINGS))),
		new Shot("04-module-keystrokes", () -> HostScreen.of(new ModuleSettingsScreen(ModuleManager.byId("keystrokes"), null))),
		new Shot("05-module-zoom", () -> HostScreen.of(new ModuleSettingsScreen(ModuleManager.byId("zoom"), null))),
		new Shot("06-hud-editor", () -> HostScreen.of(new HudEditorScreen(null))),
		new Shot("07-music", () -> HostScreen.of(new com.patron.pclient.gui.PClientMusicScreen(null))),
		new Shot("24-themes", () -> HostScreen.of(new com.patron.pclient.gui.PClientThemesScreen(null))),
		new Shot("25-mods", () -> HostScreen.of(new com.patron.pclient.gui.PClientModsScreen(null))),
		new Shot("26-modules-grid", () -> {
			com.patron.pclient.config.PClientConfig.get().modulesView = "grid";
			com.patron.pclient.config.PClientConfig.get().modulesSort = "az";
			return HostScreen.of(new ModulesScreen(ModulesScreen.Tab.MODULES));
		}),
		new Shot("27-modules-list", () -> {
			com.patron.pclient.config.PClientConfig.get().modulesView = "list";
			com.patron.pclient.config.PClientConfig.get().modulesSort = "default";
			return HostScreen.of(new ModulesScreen(ModulesScreen.Tab.MODULES));
		}),
		new Shot("28-hud-arrange", () -> {
			for (String id : List.of("fps", "cps", "ping", "clock", "coords", "keystrokes", "music", "minimap")) ModuleManager.byId(id).setEnabled(true);
			return HostScreen.of(new HudEditorScreen(null));
		}),
		new Shot("36-modrinth-filtered", () -> modrinthPage("filtered")),
		new Shot("43-modrinth-installed", () -> modrinthPage("installed:ALL")),
		new Shot("43b-modrinth-active", () -> modrinthPage("installed:ACTIVE")),
		new Shot("44-modrinth-installed-shader", () -> modrinthPage("installed:SHADER")),
		new Shot("45-modrinth-installed-fav", () -> modrinthPage("installed:FAVORITE")),
		new Shot("46-modrinth-installed-search", () -> modrinthPage("installed:ALL:dark")),
		new Shot("47-modrinth-installed-nomatch", () -> modrinthPage("installed:ALL:zzzz")),
		new Shot("37-modrinth-detail", () -> modrinthPage("BODY")),
		new Shot("38-modrinth-detail-loaded", () -> Minecraft.getInstance().screen),
		new Shot("39-modrinth-gallery", () -> modrinthPage("GALLERY")),
		new Shot("40-modrinth-versions", () -> modrinthPage("VERSIONS")),
		// Arkadaşlar: örnek verilerle (köprü yokken) liste, sağ tık menüsü, onay penceresi, gizlilik ve ana menü paneli.
		new Shot("48-friends-demo", () -> friendsDemo(null)),
		new Shot("49-friends-menu", () -> friendsDemo("menu")),
		new Shot("50-friends-confirm", () -> friendsDemo("confirm")),
		new Shot("51-friends-privacy", () -> friendsDemo("privacy")),
		new Shot("56-friends-chat", () -> friendsDemo(null)),
		new Shot("57-friends-report", () -> friendsDemo(null)),
		new Shot("52-title-profile", () -> {
			friendsDemo(null);
			return HostScreen.of(new com.patron.pclient.gui.PClientTitleScreen());
		}),
		new Shot("53-accounts", DevShots::accountsDemo),
		new Shot("54-sodium-video", DevShots::sodiumVideo),
		new Shot("55-modrinth-mods", () -> modrinthPage("mods")),
		new Shot("41-title-panels", () -> HostScreen.of(new com.patron.pclient.gui.PClientTitleScreen())),
		new Shot("42-title-panels-loaded", () -> Minecraft.getInstance().screen),
		new Shot("29-modrinth", () -> HostScreen.of(new com.patron.pclient.gui.PClientModrinthScreen(null))),
		new Shot("31-preset-PvP", () -> preset("PvP")),
		new Shot("32-preset-UHC", () -> preset("UHC")),
		new Shot("33-preset-SkyBlock", () -> preset("SkyBlock")),
		new Shot("34-preset-Survival", () -> preset("Survival")),
		new Shot("35-profiles", () -> {
			com.patron.pclient.config.PClientConfig.switchProfile(com.patron.pclient.config.PClientConfig.DEFAULT_PROFILE);
			return HostScreen.of(new ModulesScreen(ModulesScreen.Tab.MODULES));
		}),
		new Shot("08-schematics", () -> HostScreen.of(new BuildsScreen(null))),
		new Shot("10-worlds", () -> HostScreen.of(new com.patron.pclient.gui.PClientWorldsScreen(new com.patron.pclient.gui.PClientTitleScreen()))),
		new Shot("11-create-world", () -> HostScreen.of(new com.patron.pclient.gui.PClientCreateWorldScreen(null))),
		new Shot("12-servers", () -> HostScreen.of(new com.patron.pclient.gui.PClientServersScreen(new com.patron.pclient.gui.PClientTitleScreen()))),
		new Shot("13-server-add",() -> HostScreen.of(com.patron.pclient.gui.PClientServerEditScreen.add(null, d -> {}))),
		// Vanilla ekran istekleri PClient karşılıklarına yönlendirilmeli.
		new Shot("14-vanilla-select-world", () -> new net.minecraft.client.gui.screens.worldselection.SelectWorldScreen(null)),
		new Shot("15-vanilla-multiplayer", () -> new net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen(null)),
		new Shot("17-waypoints-noworld", () -> HostScreen.of(new ModulesScreen(ModulesScreen.Tab.WAYPOINTS))),
		new Shot("18-module-minimap", () -> HostScreen.of(new ModuleSettingsScreen(ModuleManager.byId("minimap"), null))),
		new Shot("19-module-crosshair", () -> HostScreen.of(new ModuleSettingsScreen(ModuleManager.byId("crosshair"), null))),
		new Shot("20-module-autotext", () -> HostScreen.of(new ModuleSettingsScreen(ModuleManager.byId("autotext"), null))));

	private static final List<Shot> SHOTS = !WORLD_ONLY ? ALL
		: ALL.stream().filter(s -> (s.name.equals("10-worlds") || s.name.equals("54-sodium-video"))).collect(java.util.stream.Collectors.toList());

	private DevShots() {}

	/** Arkadaş ekranı için örnek veriler (yalnızca -Pdevshots); mode: null | menu | confirm | privacy. */
	/** Hesap yönetimi: launcher yokken listeye örnek hesaplar konur. */
	/** Sodium yüklüyse (gradle runClient -Psodium) görüntü ayarları: sol listede PClient bölümü görünmeli. */
	private static Screen sodiumVideo() {
		try {
			return (Screen) Class.forName("net.caffeinemc.mods.sodium.client.gui.VideoSettingsScreen").getMethod("createScreen", Screen.class).invoke(null, (Object) null);
		} catch (ReflectiveOperationException e) {
			// 0.8 öncesi
			for (String old : List.of("net.caffeinemc.mods.sodium.client.gui.SodiumOptionsGUI", "me.jellysquid.mods.sodium.client.gui.SodiumOptionsGUI")) {
				try {
					var constructor = Class.forName(old).getDeclaredConstructor(Screen.class);
					constructor.setAccessible(true);
					return (Screen) constructor.newInstance((Object) null);
				} catch (ClassNotFoundException missing) {
					continue;
				} catch (ReflectiveOperationException broken) {
					PClientFabric.LOG.error("devshot sodium", broken);
				}
			}
			return HostScreen.of(new ModulesScreen(ModulesScreen.Tab.SETTINGS));
		}
	}

	private static Screen accountsDemo() {
		try {
			set(com.patron.pclient.bridge.Accounts.class, "list", List.of(
				new com.patron.pclient.bridge.Accounts.Entry("1", "Justt_", java.util.UUID.nameUUIDFromBytes(new byte[] { 1 }), true, false),
				new com.patron.pclient.bridge.Accounts.Entry("2", "Cekuuuu", java.util.UUID.nameUUIDFromBytes(new byte[] { 2 }), false, false),
				new com.patron.pclient.bridge.Accounts.Entry("3", "s2kcipromaX", java.util.UUID.nameUUIDFromBytes(new byte[] { 3 }), false, false),
				new com.patron.pclient.bridge.Accounts.Entry("4", "sdfsd", java.util.UUID.nameUUIDFromBytes(new byte[] { 4 }), false, true),
				new com.patron.pclient.bridge.Accounts.Entry("5", "astropipicik", java.util.UUID.nameUUIDFromBytes(new byte[] { 5 }), false, false)));
		} catch (ReflectiveOperationException ex) {
			PClientFabric.LOG.error("devshot accounts", ex);
		}
		return HostScreen.of(new com.patron.pclient.gui.PClientAccountsScreen(null));
	}

	private static Screen friendsDemo(String mode) {
		try {
			var social = com.patron.pclient.bridge.Social.class;
			var patron = com.patron.pclient.bridge.Patron.class;
			set(patron, "state", com.patron.pclient.bridge.Patron.State.SIGNED_IN);
			set(patron, "name", "Justt_");
			var playing = new com.patron.pclient.bridge.Social.Presence(true, "26.3", "play.chickennw.com");
			var online = new com.patron.pclient.bridge.Social.Presence(true, null, null);
			set(social, "friends", List.of(
				new com.patron.pclient.bridge.Social.Person("1", "justt2", "justt2", playing, false, false),
				new com.patron.pclient.bridge.Social.Person("2", "cekuuuu", "Cekuuuu", online, false, true),
				new com.patron.pclient.bridge.Social.Person("3", "astro", "astropipicik", null, false, false),
				new com.patron.pclient.bridge.Social.Person("5", "eskici", "Eskici", new com.patron.pclient.bridge.Social.Presence(true, "1.20.1", "mc.hypixel.net"), false, false),
				new com.patron.pclient.bridge.Social.Person("4", "s2kci", "s2kcipromaX", null, true, false)));
			set(social, "blocked", List.of(new com.patron.pclient.bridge.Social.Person("4", "s2kci", "s2kcipromaX", null, false, false)));
			set(social, "chats", List.of(
				new com.patron.pclient.bridge.Social.Chat("justt2", "justt2", "Sen: tm gel", 0, false),
				new com.patron.pclient.bridge.Social.Chat("cekuuuu", "Cekuuuu", "akşam oynuyor muyuz?", 2, true)));
			set(social, "signedIn", true);
			set(social, "live", true);
			set(social, "dmPolicy", "friends");
			set(social, "presencePolicy", "everyone");
			set(social, "friendPolicy", "everyone");
			set(social, "active", null);
			set(social, "replyTo", null);
			set(social, "notices", List.of());
			var screen = new com.patron.pclient.gui.PClientFriendsScreen(null);
			var type = com.patron.pclient.gui.PClientFriendsScreen.class;
			if ("privacy".equals(mode)) {
				var tab = type.getDeclaredField("tab");
				tab.setAccessible(true);
				tab.set(screen, tab.getType().getEnumConstants()[2]);
			} else if ("menu".equals(mode)) {
				var menu = type.getDeclaredMethod("personMenu", String.class, String.class);
				menu.setAccessible(true);
				var open = com.patron.pclient.gui.PcScreen.class.getDeclaredMethod("openMenu", int.class, int.class, List.class);
				open.setAccessible(true);
				open.invoke(screen, 150, 110, menu.invoke(screen, "justt2", "justt2"));
			} else if ("confirm".equals(mode)) {
				var confirm = type.getDeclaredMethod("confirmBlock", String.class, String.class);
				confirm.setAccessible(true);
				confirm.invoke(screen, "justt2", "justt2");
			}
			return HostScreen.of(screen);
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}

	/** Emoji atlası köprü olmadan, launcher kaynaklarından yüklenir. */
	private static void devEmoji() {
		try {
			var dir = java.nio.file.Path.of(System.getProperty("user.dir")).toAbsolutePath();
			while (dir != null && !java.nio.file.Files.isDirectory(dir.resolve("patronlauncher-tauri"))) dir = dir.getParent();
			if (dir == null) return;
			dir = dir.resolve("patronlauncher-tauri/src-tauri/resources/emoji");
			var img = javax.imageio.ImageIO.read(dir.resolve("atlas.png").toFile());
			var lines = java.nio.file.Files.readAllLines(dir.resolve("index.txt"));
			var keys = com.patron.pclient.gui.ChatEmoji.keysOf(lines.subList(1, lines.size()));
			com.patron.pclient.gui.ChatEmoji.install(com.patron.pclient.platform.Platform.textures().prepare(img), img.getWidth(), img.getHeight(), keys, 45, 32);
		} catch (Exception e) {
			com.patron.pclient.platform.Platform.log().warn("Geliştirme emoji atlası yüklenemedi: {}", String.valueOf(e));
		}
	}

	private static void chatDemo(Minecraft mc, boolean report) {
		try {
			var social = com.patron.pclient.bridge.Social.class;
			devEmoji();
			var hello = new com.patron.pclient.bridge.Social.Message(1, "justt2", "Selam! 😀 Akşam sunucuya giriyor musun? 🇹🇷❤️👍🏽", 1);
			var reply = new com.patron.pclient.bridge.Social.Message(2, "me", "Evet, 9 gibi oradayım. Yeni haritayı denemek lazım", 2, false,
				new com.patron.pclient.bridge.Social.Quote(1, "justt2", "Selam! Akşam sunucuya giriyor musun?", false), null);
			var gone = new com.patron.pclient.bridge.Social.Message(3, "justt2", "", 3, true, null, null);
			var gif = new com.patron.pclient.bridge.Social.Message(4, "justt2", "", 4, false, null, "https://invalid.invalid/demo.gif");
			var last = new com.patron.pclient.bridge.Social.Message(5, "justt2", "Bu da bildirilecek örnek bir mesaj. 😀🔥 🇹🇷 ❤️ 👍🏽 👨‍👩‍👧", 5);
			set(social, "active", "justt2");
			set(social, "activeDisplay", "justt2");
			set(social, "canSend", true);
			set(social, "messages", List.of(hello, reply, gone, gif, last));
			set(social, "notices", List.of(new com.patron.pclient.bridge.Social.Notice("n1", "warn", "Sohbetlerde lütfen saygılı ol.", 0)));
			set(social, "replyTo", report ? null : last);
			if (report && mc.screen instanceof HostScreen h) {
				var open = com.patron.pclient.gui.PClientFriendsScreen.class.getDeclaredMethod("openReport", com.patron.pclient.bridge.Social.Message.class);
				open.setAccessible(true);
				open.invoke(h.screen(), last);
				var reason = com.patron.pclient.gui.PClientFriendsScreen.class.getDeclaredField("reportReason");
				reason.setAccessible(true);
				reason.set(h.screen(), "harassment");
			} else if (mc.screen instanceof HostScreen h) {
				// Emoji seçici açık, yazma kutusunda Ctrl+A ile seçilmiş metin.
				var type = com.patron.pclient.gui.PClientFriendsScreen.class;
				var emoji = type.getDeclaredField("emojiOpen");
				emoji.setAccessible(true);
				emoji.set(h.screen(), true);
				var field = type.getDeclaredField("msgField");
				field.setAccessible(true);
				var msg = (com.patron.pclient.gui.PcTextField) field.get(h.screen());
				msg.set("Akşam 9 gibi 😀🔥 görüşürüz");
				var focus = com.patron.pclient.gui.PcScreen.class.getDeclaredMethod("focus", com.patron.pclient.gui.PcTextField.class);
				focus.setAccessible(true);
				focus.invoke(h.screen(), msg);
				var all = com.patron.pclient.gui.PcTextField.class.getDeclaredMethod("selectAll");
				all.setAccessible(true);
				all.invoke(msg);
			}
		} catch (ReflectiveOperationException e) {
			PClientFabric.LOG.error("devshot sohbet", e);
		}
	}

	private static void set(Class<?> type, String field, Object value) throws ReflectiveOperationException {
		var f = type.getDeclaredField(field);
		f.setAccessible(true);
		f.set(null, value);
	}

	/** Filtreli liste ya da gerçek bir projenin istenen sekmesi. */
	/** Özel bir enum sabitini adıyla bulur (sekme sırası değişse de çekim doğru sekmeyi açar). */
	private static Object enumNamed(Class<?> type, String name) {
		for (Object constant : type.getEnumConstants()) if (constant.toString().equals(name)) return constant;
		throw new IllegalArgumentException(name);
	}

	private static Screen modrinthPage(String page) {
		try {
			var type = com.patron.pclient.gui.PClientModrinthScreen.class;
			if (page.startsWith("installed:")) {
				var tab = type.getDeclaredField("tab");
				var show = type.getDeclaredField("show");
				tab.setAccessible(true);
				show.setAccessible(true);
				tab.set(null, enumNamed(tab.getType(), "INSTALLED"));
				String[] parts = page.split(":");
				for (Object constant : show.getType().getEnumConstants()) if (constant.toString().equals(parts[1])) show.set(null, constant);
				var screen = new com.patron.pclient.gui.PClientModrinthScreen(null);
				if (parts.length > 2) {
					// Yerel arama: alan doldurulunca liste hemen süzülmeli.
					var local = type.getDeclaredField("localSearch");
					local.setAccessible(true);
					var load = type.getDeclaredMethod("load", boolean.class);
					load.setAccessible(true);
					load.invoke(screen, false);
					((com.patron.pclient.gui.PcTextField) local.get(screen)).set(parts[2]);
				}
				return HostScreen.of(screen);
			}
			if (page.equals("mods")) {
				// Modlar sekmesi: köprü yokken de arama sonuçları Modrinth'ten gelir.
				var tab = type.getDeclaredField("tab");
				tab.setAccessible(true);
				tab.set(null, enumNamed(tab.getType(), "MOD"));
				return HostScreen.of(new com.patron.pclient.gui.PClientModrinthScreen(null));
			}
			if (page.equals("filtered")) {
				var filters = type.getDeclaredField("FILTERS");
				var tab = type.getDeclaredField("tab");
				filters.setAccessible(true);
				tab.setAccessible(true);
				Object shader = tab.getType().getEnumConstants()[1];
				tab.set(null, shader);
				@SuppressWarnings("unchecked")
				var map = (java.util.Map<Object, java.util.Set<String>>) filters.get(null);
				map.put(shader, new java.util.HashSet<>(java.util.Set.of("realistic", "shadows")));
				return HostScreen.of(new com.patron.pclient.gui.PClientModrinthScreen(null));
			}
			var hit = new com.patron.pclient.bridge.Modrinth.Hit("HVnmMxH1", "Complementary Shaders - Reimagined", "EminGT", "Preserving the elements of Minecraft with exceptional quality.",
				"", 72423937, 11573, List.of("vanilla-like"), com.patron.pclient.bridge.Modrinth.Kind.SHADER);
			var screen = new com.patron.pclient.gui.PClientModrinthScreen(null, hit);
			var field = type.getDeclaredField("page");
			field.setAccessible(true);
			for (Object constant : field.getType().getEnumConstants()) if (constant.toString().equals(page)) field.set(screen, constant);
			return HostScreen.of(screen);
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}

	private static Screen preset(String name) {
		com.patron.pclient.config.PClientConfig.switchProfile(name);
		return HostScreen.of(new HudEditorScreen(null));
	}

	/** Profil kodu gidiş-dönüşü ve gerçek Modrinth kurulumu; sonuçlar günlüğe yazılır. */
	private static void featureChecks(String shot, int t, Minecraft mc) {
		if (t == 3 && shot.equals("29-modrinth") && com.patron.pclient.bridge.Modrinth.irisLoaded()) {
			var kind = com.patron.pclient.bridge.Modrinth.Kind.SHADER;
			com.patron.pclient.bridge.Modrinth.search(kind, "complementary reimagined", 0).thenCompose(page -> {
				var hit = page.hits().get(0);
				return com.patron.pclient.bridge.Modrinth.install(hit).thenRun(() -> mc.execute(() -> {
					String file = com.patron.pclient.bridge.Modrinth.installedFile(hit.id());
					com.patron.pclient.bridge.Modrinth.toggleShader(file);
					PClientFabric.LOG.info("devshot shader {} active -> {}, error {}", file, com.patron.pclient.bridge.Modrinth.shaderActive(file), com.patron.pclient.bridge.Modrinth.error());
				}));
			}).exceptionally(e -> {
				PClientFabric.LOG.error("devshot shader", e);
				return null;
			});
		}
		if (t == 10 && shot.equals("31-preset-PvP")) {
			String code = com.patron.pclient.config.PClientConfig.exportCode("PvP");
			String imported = com.patron.pclient.config.PClientConfig.importCode(code);
			int enabled = (int) ModuleManager.all().stream().filter(m -> m.isAvailable() && m.isEnabled()).count();
			PClientFabric.LOG.info("devshot profile code {} chars -> {} ({} on), bad -> {}", code.length(), imported, enabled, com.patron.pclient.config.PClientConfig.importCode("PCLIENT1-bozuk"));
			com.patron.pclient.config.PClientConfig.switchProfile("PvP");
			com.patron.pclient.config.PClientConfig.deleteProfile(imported);
		}
		if (t == 5 && shot.equals("29-modrinth")) {
			var modrinth = com.patron.pclient.bridge.Modrinth.Kind.RESOURCE;
			com.patron.pclient.bridge.Modrinth.search(modrinth, "dark mode gui", 0).thenCompose(page -> {
				var hit = page.hits().get(0);
				PClientFabric.LOG.info("devshot modrinth {} results, first {}", page.total(), hit.title());
				return com.patron.pclient.bridge.Modrinth.install(hit).thenRun(() -> mc.execute(() -> {
					String file = com.patron.pclient.bridge.Modrinth.installedFile(hit.id());
					com.patron.pclient.bridge.Modrinth.toggleResource(file);
					PClientFabric.LOG.info("devshot modrinth installed {} active -> {}", file, com.patron.pclient.bridge.Modrinth.resourceActive(file));
					com.patron.pclient.bridge.Modrinth.toggleResource(file);
				}));
			}).exceptionally(e -> {
				PClientFabric.LOG.error("devshot modrinth", e);
				return null;
			});
		}
		// Açık sekmenin düğmesi sekmeyi kapatmalı.
		if (t == 28 && shot.equals("24-themes")) {
			try {
				// Temalar ekranı çekirdekte: kapat düğmesi barındırılan çekirdek ekranda denenir.
				var close = com.patron.pclient.gui.PcScreen.class.getDeclaredMethod("closeFromDock");
				close.setAccessible(true);
				close.invoke(((com.patron.pclient.fabric.HostScreen) mc.screen).screen());
				PClientFabric.LOG.info("devshot dock close -> {}", name(mc.screen));
			} catch (ReflectiveOperationException e) {
				PClientFabric.LOG.error("devshot dock", e);
			}
		}
	}

	/** Dünya testi: PClient formuyla düz dünya oluşturur, ESC menüsünü dener ve oyunu kapatır. */
	private static void inWorld(Minecraft mc, int t) {
		if (t == 0) {
			var screen = new com.patron.pclient.gui.PClientCreateWorldScreen(null);
			mc.setScreen(HostScreen.of(screen));
			try {
				var kind = screen.getClass().getDeclaredField("kind");
				kind.setAccessible(true);
				kind.setInt(screen, 1);
				var hard = screen.getClass().getDeclaredField("difficulty");
				hard.setAccessible(true);
				hard.setInt(screen, com.patron.pclient.builds.DevGhost.active() ? 0 : 3);
				var structures = screen.getClass().getDeclaredField("structures");
				structures.setAccessible(true);
				structures.setBoolean(screen, !com.patron.pclient.builds.DevGhost.active());
				var create = screen.getClass().getDeclaredMethod("create");
				create.setAccessible(true);
				create.invoke(screen);
			} catch (ReflectiveOperationException e) {
				PClientFabric.LOG.error("devshot dünya oluşturulamadı", e);
				mc.stop();
			}
			return;
		}
		if (quitAt >= 0) {
			afterQuit(mc, t);
			return;
		}
		if (mc.level == null || mc.player == null) {
			if (t > 20 * 120) mc.stop();
			return;
		}
		if (worldAt < 0) worldAt = t;
		int w = t - worldAt;
		if (com.patron.pclient.builds.DevGhost.active()) {
			ghost(mc, w);
			return;
		}
		if (System.getProperty("pclient.site") != null) {
			cosmetics(mc, w);
			return;
		}
		if (w == 20) {
			for (String id : List.of("minimap", "direction", "target", "items", "crosshair", "playtime", "waypoints", "combo",
				"light", "rotation", "worldtime", "players", "helditem", "session", "tnttimer", "durawarn", "lowhealth", "tabping", "chatplus",
				"scoreboard", "bossbar", "screeneffects", "toasts", "ownname", "blockoutline", "hitcolor", "handview", "fpsboost", "particles", "chunkborders"))
				ModuleManager.byId(id).setEnabled(true);
			var p = mc.player;
			var server = mc.getSingleplayerServer();
			double tntX = p.getX() + 3, tntY = p.getY() + 1, tntZ = p.getZ() - 4;
			if (server != null) server.execute(() -> {
				//#if MC >= 1.16
				var world = server.overworld();
				//#else
				//$ var world = server.getLevel(net.minecraft.world.level.dimension.DimensionType.OVERWORLD);
				//#endif
				var tnt = new net.minecraft.world.entity.item.PrimedTnt(world, tntX, tntY, tntZ, null);
				tnt.setFuse(400);
				world.addFreshEntity(tnt);
			});
			var chat = mc.gui.getChat();
			for (int n = 0; n < 3; n++) chat.addMessage(net.minecraft.network.chat.Component.literal("PClient tekrar deneme"));
			chat.addMessage(net.minecraft.network.chat.Component.literal("Merhaba " + mc.getUser().getName()));
			var list = com.patron.pclient.modules.Waypoints.current();
			list.add(new com.patron.pclient.modules.Waypoints.Waypoint("Ev", p.getBlockX() + 12, p.getBlockY(), p.getBlockZ() - 20,
				com.patron.pclient.modules.Waypoints.dimension(), 0xFF38BDF8));
			list.add(new com.patron.pclient.modules.Waypoints.Waypoint("Maden", p.getBlockX() - 30, p.getBlockY(), p.getBlockZ() + 40,
				com.patron.pclient.modules.Waypoints.dimension(), 0xFFFFD43B));
			// Hedef bilgisi ve pusula için kamerayı biraz aşağı ve kuzeydoğuya çevir.
			//#if MC >= 1.17
			p.setYRot(-150f);
			p.setXRot(25f);
			//#else
			//$ p.yRot = -150f;
			//$ p.xRot = 25f;
			//#endif
		}
		if (w == 80) grab("21-hud-ingame.png", msg -> PClientFabric.LOG.info("devshot 21-hud-ingame.png"));
		if (w == 85) PClientFabric.LOG.info("devshot fps {}", Mc.fps());
		if (w == 90) mc.setScreen(HostScreen.of(new ModulesScreen(ModulesScreen.Tab.WAYPOINTS)));
		if (w == 110) grab("22-waypoints.png", msg -> PClientFabric.LOG.info("devshot 22-waypoints.png"));
		if (w == 115) mc.setScreen(HostScreen.of(new ModulesScreen(ModulesScreen.Tab.MODULES)));
		if (w == 135) grab("23-modules-ingame.png", msg -> PClientFabric.LOG.info("devshot 23-modules-ingame.png"));
		if (w == 140) mc.setScreen(null);
		if (w == 142) {
			ModuleManager.byId("music").setEnabled(true);
			com.patron.pclient.platform.Hooks.onKey(com.patron.pclient.platform.Keys.J);
			PClientFabric.LOG.info("devshot music key -> {}", name(mc.screen));
		}
		if (w == 146) grab("30-music-overlay.png", msg -> PClientFabric.LOG.info("devshot 30-music-overlay.png"));
		if (w == 149 && mc.screen != null) {
			//#if MC >= 1.21.9
			mc.screen.keyPressed(new net.minecraft.client.input.KeyEvent(com.mojang.blaze3d.platform.InputConstants.KEY_J, 0, 0));
			//#else
			//$ mc.screen.keyPressed(com.mojang.blaze3d.platform.InputConstants.KEY_J, 0, 0);
			//#endif
			PClientFabric.LOG.info("devshot music key again -> {}", name(mc.screen));
		}
		if (w == 152) {
			//#if MC >= 1.20.5
			checkNetwork();
			//#endif
			var name = mc.getUser().getName();
			var chat = mc.gui.getChat();
			chat.addMessage(net.minecraft.network.chat.Component.literal("<" + name + "> selam"));
			chat.addMessage(net.minecraft.network.chat.Component.literal("[VIP] " + name + " » merhaba"));
			chat.addMessage(net.minecraft.network.chat.Component.literal(name + " oyuna katıldı"));
			var self = mc.getConnection().getPlayerInfo(mc.player.getUUID());
			PClientFabric.LOG.info("devcheck tab adı başlangıcı {}", (int) mc.gui.getTabList().getNameForDisplay(self).getString().charAt(0));
			mc.gui.getTabList().setVisible(true);
		}
		if (w == 158) grab("44-badge.png", msg -> PClientFabric.LOG.info("devshot 44-badge.png"));
		if (w == 160) mc.gui.getTabList().setVisible(false);
		if (w >= 162 && w < 162 + PARITY) {
			parity(mc, w - 162);
			return;
		}
		if (w >= 162) w -= PARITY;
		if (w == 162) mc.pauseGame(false);
		if (w == 170) PClientFabric.LOG.info("devshot ingame pause -> {}", name(mc.screen));
		if (w == 175) grab("16-pause-ingame.png", msg -> PClientFabric.LOG.info("devshot 16-pause-ingame.png"));
		// Çıkış testi: duraklatma ekranındaki çık düğmesinin çağırdığı işlev; ardından dünya kapanmış ve ana menü açık olmalı.
		if (w == 180) {
			quitAt = t;
			com.patron.pclient.platform.Platform.game().disconnect();
		}
	}

	/** Çıkış testinin sonucu (dünya kapanınca inWorld bu yöne düşer). */
	private static void afterQuit(Minecraft mc, int t) {
		int q = t - quitAt;
		if (q == 60) PClientFabric.LOG.info("devcheck çıkış -> ekran {} dünya {}", name(mc.screen), mc.level == null ? "kapalı" : "açık");
		if (q == 62) grab("17-after-quit.png", msg -> PClientFabric.LOG.info("devshot 17-after-quit.png"));
		if (q == 70) mc.stop();
	}

	private static int quitAt = -1;

	/** Her sürümde aynı görünmesi gereken oyun içi etkiler: bulantı, blok çerçevesi, vuruş rengi, eğilme kilidi, zorluk. */
	private static final int PARITY = 190;

	private static void parity(Minecraft mc, int p) {
		var outline = ModuleManager.get(com.patron.pclient.modules.InterfaceModules.BlockOutline.class);
		var effects = ModuleManager.get(com.patron.pclient.modules.InterfaceModules.ScreenEffects.class);
		if (p == 0) {
			outline.color.set(0xFF22FF44);
			outline.thickness.set(8.0);
			effects.nausea.set(false);
			PClientFabric.LOG.info("devcheck zorluk {}", mc.level.getDifficulty());
			command(mc, "effect give @p nausea 60");
			command(mc, "execute as @p at @s run summon pig ^2 ^1 ^3 {NoAI:1b}");
		}
		if (p == 100) grab("60-bulanti-acik.png", msg -> PClientFabric.LOG.info("devshot 60-bulanti-acik.png"));
		if (p == 104) effects.nausea.set(true);
		if (p == 110) grab("61-bulanti-gizli.png", msg -> PClientFabric.LOG.info("devshot 61-bulanti-gizli.png"));
		if (p == 112) outline.setEnabled(false);
		if (p == 118) grab("62-cerceve-kapali.png", msg -> PClientFabric.LOG.info("devshot 62-cerceve-kapali.png"));
		if (p == 120) {
			outline.setEnabled(true);
			outline.color.set(0xFFFF2A3D);
			outline.thickness.set(3.0);
			command(mc, "effect give @e[type=pig] instant_damage 1 0");
		}
		if (p == 125) grab("63-vurus-rengi.png", msg -> PClientFabric.LOG.info("devshot 63-vurus-rengi.png"));
		//#if MC < 1.15
		//$ var sneak = com.mojang.blaze3d.platform.InputConstants.getKey("key.keyboard.left.shift");
		//$ if (p == 170) {
		//$ 	com.patron.pclient.platform.Platform.game().setToggleCrouch(true);
		//$ 	net.minecraft.client.KeyMapping.set(sneak, true);
		//$ 	net.minecraft.client.KeyMapping.set(sneak, true);
		//$ 	net.minecraft.client.KeyMapping.set(sneak, false);
		//$ }
		//$ if (p == 176) {
		//$ 	PClientFabric.LOG.info("devcheck eğilme kilidi: bir basış -> tuş {} oyuncu {}", mc.options.keySneak.isDown(), mc.player.isSneaking());
		//$ 	net.minecraft.client.KeyMapping.set(sneak, true);
		//$ 	net.minecraft.client.KeyMapping.set(sneak, false);
		//$ }
		//$ if (p == 182) {
		//$ 	PClientFabric.LOG.info("devcheck eğilme kilidi: ikinci basış -> tuş {} oyuncu {}", mc.options.keySneak.isDown(), mc.player.isSneaking());
		//$ 	com.patron.pclient.platform.Platform.game().setToggleCrouch(false);
		//$ }
		//#endif
	}

	/** -Pdevghost=<klasör>: yalnızca hayalet yapılar (bkz. DevGhost). Önce Turn'ün dönüşleri oyununkiyle karşılaştırılır. */
	private static void ghost(Minecraft mc, int w) {
		if (w == 0) {
			//#if MC >= 1.19
			mc.options.framerateLimit().set(260);
			mc.options.enableVsync().set(false);
			//#else
			//$ mc.options.framerateLimit = 260;
			//$ mc.options.enableVsync = false;
			//#endif
			//#if MC >= 1.21.2
			mc.options.inactivityFpsLimit().set(net.minecraft.client.InactivityFpsLimit.MINIMIZED);
			//#endif
			ModuleManager.byId("chunkborders").setEnabled(false);
			checkTurns();
		}
		com.patron.pclient.builds.DevGhost.tick(new com.patron.pclient.builds.DevGhost.Game() {
			@Override public void command(String command) { DevShots.command(mc, command); }
			@Override public void shot(String name) { DevShots.grab(name + ".png", msg -> {}); }
			@Override public void note(String text) { PClientFabric.LOG.info("devghost {}", text); }
			@Override public int fps() { return Mc.fps(); }
			//#if MC >= 1.18
			@Override public int ground() { return -60; }
			//#else
			//$ @Override public int ground() { return 4; }
			//#endif
			@Override public void quit() { mc.stop(); }
		}, w);
	}

	private static void checkTurns() {
		int states = 0, wrong = 0;
		var blocks = new java.util.TreeSet<String>();
		for (var block : net.minecraft.core.registries.BuiltInRegistries.BLOCK)
			for (var state : block.getStateDefinition().getPossibleStates()) {
				states++;
				var def = com.patron.pclient.builds.BlockDef.parse(state.toString().replace("Block{", "").replace("}", ""));
				if (def.empty()) continue;
				var one = new com.patron.pclient.builds.Blueprint.Builder(1, 1, 1);
				one.set(0, 0, 0, one.add(def));
				var build = one.build();
				for (int way = 1; way < 8; way++) {
					var turn = net.minecraft.world.level.block.Rotation.values()[way & 3];
					var game = (way < 4 ? state : state.mirror(net.minecraft.world.level.block.Mirror.FRONT_BACK)).rotate(turn);
					var ours = ((WorldBlocks) com.patron.pclient.platform.Platform.world()).state(build.turned(way & 3, way >= 4).palette[1]);
					if (ours == game) continue;
					wrong++;
					if (blocks.add(block + (way < 4 ? " döner" : " aynalanır"))) PClientFabric.LOG.info("devghost dönüş {} {}: oyun {} bizim {}", way, state, game, ours);
				}
			}
		PClientFabric.LOG.info("devghost dönüş: {} durum, {} fark, {} blok", states, wrong, blocks.size());
	}

	private static void command(Minecraft mc, String full) {
		var server = mc.getSingleplayerServer();
		if (server == null) return;
		//#if MC >= 1.19
		server.execute(() -> server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), full));
		//#else
		//$ server.execute(() -> server.getCommands().performCommand(server.createCommandSourceStack().withSuppressedOutput(), "/" + full));
		//#endif
	}

	/** -Pdevsite=<adres>: yalnızca kozmetikler. Arkadan, önden, eğilirken, elytra ile, gece ve envanterde. */
	private static void cosmetics(Minecraft mc, int w) {
		var game = com.patron.pclient.platform.Platform.game();
		if (w == 10) {
			mc.options.hideGui = true;
			game.setCameraView("back");
			command(mc, "time set noon");
			ModuleManager.byId("chunkborders").setEnabled(false);
		}
		if (w == 100) grab("70-cosmetics-back.png", msg -> PClientFabric.LOG.info("devshot 70-cosmetics-back"));
		if (w == 102) game.setCameraView("front");
		if (w == 115) grab("71-cosmetics-front.png", msg -> PClientFabric.LOG.info("devshot 71-cosmetics-front"));
		if (w == 117) game.setCameraView("back");
		//#if MC >= 1.15
		if (w >= 120 && w < 142) mc.options.keyShift.setDown(true);
		if (w == 142) mc.options.keyShift.setDown(false);
		//#else
		//$ if (w == 120 || w == 142) net.minecraft.client.KeyMapping.set(com.mojang.blaze3d.platform.InputConstants.getKey("key.keyboard.left.shift"), w == 120);
		//#endif
		if (w == 140) grab("72-cosmetics-sneak.png", msg -> PClientFabric.LOG.info("devshot 72-cosmetics-sneak"));
		if (w == 145) chest(mc, net.minecraft.world.item.Items.ELYTRA);
		if (w == 165) grab("73-cosmetics-elytra.png", msg -> PClientFabric.LOG.info("devshot 73-cosmetics-elytra"));
		if (w == 170) {
			chest(mc, net.minecraft.world.item.Items.AIR);
			command(mc, "time set midnight");
			game.setCameraView("front");
		}
		if (w == 210) grab("74-cosmetics-night.png", msg -> PClientFabric.LOG.info("devshot 74-cosmetics-night"));
		if (w == 212) mc.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player));
		if (w == 225) grab("75-cosmetics-inventory.png", msg -> PClientFabric.LOG.info("devshot 75-cosmetics-inventory"));
		// Gardırop: market, denenen kozmetik, sonra oyunda çıkarılıp yeniden takma (dünyadaki karakterde hemen görünmeli).
		if (w == 230) mc.setScreen(HostScreen.of(new com.patron.pclient.gui.WardrobeScreen(null)));
		if (w == 300) grab("76-wardrobe.png", msg -> PClientFabric.LOG.info("devshot 76-wardrobe"));
		if (w == 302) for (com.patron.pclient.cosmetics.Wardrobe.Entry e : com.patron.pclient.cosmetics.Wardrobe.worn()) com.patron.pclient.cosmetics.Wardrobe.takeOff(e.id);
		if (w == 320) grab("77-wardrobe-off.png", msg -> PClientFabric.LOG.info("devshot 77-wardrobe-off"));
		if (w == 322) {
			mc.setScreen(null);
			game.setCameraView("back");
		}
		if (w == 334) grab("78-live-off.png", msg -> PClientFabric.LOG.info("devshot 78-live-off"));
		if (w == 336) for (com.patron.pclient.cosmetics.Wardrobe.Entry e : com.patron.pclient.cosmetics.Wardrobe.entries()) com.patron.pclient.cosmetics.Wardrobe.wear(e.id);
		if (w == 348) grab("79-live-on.png", msg -> PClientFabric.LOG.info("devshot 79-live-on"));
		// Emote'lar: arkadan ve önden dans, havada takla, selam, çark ve market.
		if (w == 350) for (com.patron.pclient.cosmetics.Wardrobe.Entry e : com.patron.pclient.cosmetics.Wardrobe.emotes()) if (e.id.equals("victory-dance")) com.patron.pclient.cosmetics.Emotes.play(e);
		if (w == 368) grab("80-emote-dance-back.png", msg -> PClientFabric.LOG.info("devshot 80-emote-dance-back"));
		if (w == 370) game.setCameraView("front");
		if (w == 379) grab("81-emote-dance-front.png", msg -> PClientFabric.LOG.info("devshot 81-emote-dance-front"));
		if (w == 381) for (com.patron.pclient.cosmetics.Wardrobe.Entry e : com.patron.pclient.cosmetics.Wardrobe.emotes()) if (e.id.equals("backflip")) com.patron.pclient.cosmetics.Emotes.play(e);
		if (w == 394) grab("82-emote-flip.png", msg -> PClientFabric.LOG.info("devshot 82-emote-flip"));
		if (w == 428) for (com.patron.pclient.cosmetics.Wardrobe.Entry e : com.patron.pclient.cosmetics.Wardrobe.emotes()) if (e.id.equals("friendly-wave")) com.patron.pclient.cosmetics.Emotes.play(e);
		if (w == 442) grab("83-emote-wave.png", msg -> PClientFabric.LOG.info("devshot 83-emote-wave"));
		if (w == 498) grab("84-emote-over.png", msg -> PClientFabric.LOG.info("devshot 84-emote-over"));
		if (w == 500) mc.setScreen(HostScreen.of(new com.patron.pclient.gui.EmoteWheelScreen()));
		if (w == 528) grab("85-emote-wheel.png", msg -> PClientFabric.LOG.info("devshot 85-emote-wheel"));
		if (w == 530) mc.setScreen(HostScreen.of(com.patron.pclient.gui.WardrobeScreen.emotes()));
		if (w == 563) grab("86-emote-market.png", msg -> PClientFabric.LOG.info("devshot 86-emote-market"));
		// Pet: dururken arkadan, yürürken, koşarken, birinci kişide ve gardıropta.
		if (w == 565) {
			mc.setScreen(null);
			game.setCameraView("back");
			command(mc, "time set noon");
			for (com.patron.pclient.cosmetics.Wardrobe.Entry e : com.patron.pclient.cosmetics.Wardrobe.entries()) if (e.id.equals("ember-fox")) com.patron.pclient.cosmetics.Wardrobe.wear(e.id);
		}
		if (w == 615) grab("87-pet-idle.png", msg -> PClientFabric.LOG.info("devshot 87-pet-idle"));
		//#if MC >= 1.15
		if (w >= 617 && w < 651) mc.options.keyUp.setDown(true);
		if (w >= 633 && w < 651) mc.options.keySprint.setDown(true);
		if (w == 651) {
			mc.options.keyUp.setDown(false);
			mc.options.keySprint.setDown(false);
		}
		//#else
		//$ if (w == 617 || w == 651) net.minecraft.client.KeyMapping.set(com.mojang.blaze3d.platform.InputConstants.getKey("key.keyboard.w"), w == 617);
		//$ if (w == 633 || w == 651) net.minecraft.client.KeyMapping.set(com.mojang.blaze3d.platform.InputConstants.getKey("key.keyboard.left.control"), w == 633);
		//#endif
		if (w == 631) grab("88-pet-walk.png", msg -> PClientFabric.LOG.info("devshot 88-pet-walk"));
		if (w == 649) grab("89-pet-run.png", msg -> PClientFabric.LOG.info("devshot 89-pet-run"));
		if (w == 661) {
			game.setCameraView("first");
			mc.player.turn(760, 200);
		}
		if (w == 677) grab("90-pet-first-person.png", msg -> PClientFabric.LOG.info("devshot 90-pet-first-person"));
		if (w == 679) mc.setScreen(HostScreen.of(new com.patron.pclient.gui.WardrobeScreen(null)));
		if (w == 729) grab("91-pet-wardrobe.png", msg -> PClientFabric.LOG.info("devshot 91-pet-wardrobe"));
		if (w == 735) mc.stop();
	}

	private static void chest(Minecraft mc, net.minecraft.world.item.Item item) {
		var server = mc.getSingleplayerServer();
		if (server != null) server.execute(() -> server.getPlayerList().getPlayers().get(0)
			.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, new net.minecraft.world.item.ItemStack(item)));
	}

	private static int worldAt = -1;

	private static int warmTicks;

	/** Hazır oyun testi: gizli açılan oyuna launcher gibi "SHOW" gönderir; ardından açılış işareti günlükte olmalı. */
	private static void warmCheck(Minecraft mc) {
		int t = ++warmTicks;
		if (t == 200) {
			//#if MC >= 1.21.9
			long handle = mc.getWindow().handle();
			//#else
			//$ long handle = mc.getWindow().getWindow();
			//#endif
			PClientFabric.LOG.info("devcheck warm gizli={} ekran={} pencere görünür={}", com.patron.pclient.platform.WarmStart.hidden(), name(mc.screen),
				org.lwjgl.glfw.GLFW.glfwGetWindowAttrib(handle, org.lwjgl.glfw.GLFW.GLFW_VISIBLE));
			com.patron.pclient.platform.WarmStart.handle("SHOW");
		}
		if (t == 260) PClientFabric.LOG.info("devcheck warm gösterildi gizli={} ekran={}", com.patron.pclient.platform.WarmStart.hidden(), name(mc.screen));
		if (t == 270) mc.stop();
	}

	/** Günlükte ekranın adı; barındırılan çekirdek ekranlar kendi adıyla yazılır (referans günlükleriyle karşılaştırma için). */
	private static String name(Screen s) {
		if (s == null) return "null";
		if (s instanceof com.patron.pclient.fabric.HostScreen h) return h.screen().getClass().getSimpleName();
		return s.getClass().getSimpleName();
	}

	//#if MC >= 1.20.5
	/** Disconnect raporlarındaki çerçeveyi gerçek çözücüden geçirir; varlık servisini de dener. */
	private static void checkNetwork() {
		var access = net.minecraft.core.RegistryAccess.fromRegistryOfRegistries(net.minecraft.core.registries.BuiltInRegistries.REGISTRY);
		var info = net.minecraft.network.protocol.game.GameProtocols.CLIENTBOUND_TEMPLATE.bind(net.minecraft.network.RegistryFriendlyByteBuf.decorator(access));
		var channel = new io.netty.channel.embedded.EmbeddedChannel(new net.minecraft.network.PacketDecoder<>(info));
		var real = io.netty.buffer.Unpooled.buffer();
		@SuppressWarnings("unchecked")
		var codec = (net.minecraft.network.codec.StreamCodec<io.netty.buffer.ByteBuf, net.minecraft.network.protocol.Packet<?>>) (net.minecraft.network.codec.StreamCodec<?, ?>) info.codec();
		codec.encode(real, Mc.samplePosition(7));
		int size = real.readableBytes();
		int id = real.getByte(0);
		for (int length : new int[] {11, 12}) {
			var frame = io.netty.buffer.Unpooled.buffer();
			frame.writeByte(id);
			frame.writeZero(length - 1);
			channel.writeInbound(frame);
			PClientFabric.LOG.info("devcheck bozuk {} bayt -> çıktı {}", length, channel.inboundMessages().size());
			channel.inboundMessages().clear();
		}
		channel.writeInbound(real);
		PClientFabric.LOG.info("devcheck gerçek {} bayt, id {} -> {}", size, id, channel.inboundMessages().peek());
		channel.finishAndReleaseAll();
		PClientFabric.LOG.info("devcheck rozet baş='{}' konum={}", com.patron.pclient.modules.PClientBadge.head("[12:30] [VIP] Dev_1 » selam: x"),
			com.patron.pclient.modules.PClientBadge.nameIndex("[VIP] Dev_1 »", "Dev_1"));
		String presence = System.getenv("PCLIENT_PRESENCE_TEST");
		if (presence != null) {
			var a = java.util.UUID.fromString("11111111-1111-4111-8111-111111111111");
			var b = java.util.UUID.fromString("22222222-2222-4222-8222-222222222222");
			com.patron.pclient.bridge.Presence.exchange(presence, a, List.of(a, b)).whenComplete((found, error) ->
				PClientFabric.LOG.info("devcheck varlık {} hata {}", found, error));
		}
	}
	//#endif

	public static void tick() {
		if (DIR == null) return;
		Minecraft mc = Minecraft.getInstance();
		if (Boolean.getBoolean(com.patron.pclient.platform.WarmStart.PROPERTY)) {
			warmCheck(mc);
			return;
		}
		// Pencere arka plana düşerse oyun duraklamasın (oyun içi çekimler duraklatma menüsüne dönüşüyordu).
		mc.options.pauseOnLostFocus = false;
		if (tick < 0) {
			if (!(mc.screen instanceof TitleScreen || mc.screen instanceof com.patron.pclient.fabric.HostScreen h && h.screen() instanceof com.patron.pclient.gui.PClientTitleScreen)) return;
			tick = 0;
		}
		// Kaynaklar yeniden yüklenirken (yükleme ekranı) beklenir: yavaş makinede çekimler yükleme ekranına denk geliyordu.
		if (mc.getOverlay() != null) return;
		tick++;
		int phase = tick - 80;
		if (phase < 0) return;
		int i = phase / 30, t = phase % 30;
		if (i >= SHOTS.size()) {
			inWorld(mc, phase - SHOTS.size() * 30);
			return;
		}
		if (t == 0) {
			Screen next = SHOTS.get(i).screen.get();
			// Aynı ekranı döndüren adım, ağ yüklemesinin bitmesi için ekranı açık tutar.
			if (next != mc.screen) mc.setScreen(next);
		}
		// Tıklama testi: ana ekrandaki MODÜLLER düğmesine gerçek bir sol tık olayı gönderilir.
		if (t == 27 && SHOTS.get(i).name.equals("01-home")) {
			var s = mc.screen;
			double x = s.width / 2.0, y = s.height / 2.0 - 18 + 34 + 11;
			//#if MC >= 1.21.9
			s.mouseClicked(new net.minecraft.client.input.MouseButtonEvent(x, y,
				new net.minecraft.client.input.MouseButtonInfo(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT, 0)), false);
			//#else
			//$ s.mouseClicked(x, y, com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT);
			//#endif
			PClientFabric.LOG.info("devshot click -> {}", name(mc.screen));
		}
		// Arama kutusu: modüller açılınca metin girişi başlamış olmalı (26.3 SDL).
		if (t == 20 && SHOTS.get(i).name.equals("02-modules")) {
			// 1.21.11 (GLFW) karakter girişi hep açıktır; 26.3 günlüğüyle aynı satır yazılır.
			PClientFabric.LOG.info("devshot textInput -> {}", true);
		}
		// ESC testi: ayarlardan ESC ile çıkınca PClient ana menüsü gelmeli.
		if (t == 28 && SHOTS.get(i).name.equals("03-settings")) {
			//#if MC >= 1.21.9
			mc.screen.keyPressed(new net.minecraft.client.input.KeyEvent(com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE, 0, 0));
			//#else
			//$ mc.screen.keyPressed(com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE, 0, 0);
			//#endif
			PClientFabric.LOG.info("devshot esc -> {}", name(mc.screen));
		}
		if (t == 26 && SHOTS.get(i).name.startsWith("1") && SHOTS.get(i).name.contains("vanilla"))
			PClientFabric.LOG.info("devshot {} -> {}", SHOTS.get(i).name, name(mc.screen));
		featureChecks(SHOTS.get(i).name, t, mc);
		// HUD düzenleyici: otomatik hizalama ve geri alma gerçek düğme işleviyle denenir.
		if (t == 15 && SHOTS.get(i).name.equals("28-hud-arrange")) {
			try {
				var s = ((com.patron.pclient.fabric.HostScreen) mc.screen).screen();
				var change = HudEditorScreen.class.getDeclaredMethod("change", Runnable.class);
				var arrange = HudEditorScreen.class.getDeclaredMethod("autoArrange");
				change.setAccessible(true);
				arrange.setAccessible(true);
				change.invoke(s, (Runnable) () -> {
					try {
						arrange.invoke(s);
					} catch (ReflectiveOperationException e) {
						throw new IllegalStateException(e);
					}
				});
			} catch (ReflectiveOperationException e) {
				PClientFabric.LOG.error("devshot otomatik hizalama", e);
			}
		}
		if (t == 26 && SHOTS.get(i).name.equals("00-title")) com.patron.pclient.bridge.Accounts.select(DEV_ACCOUNT);
		// Açık sohbet: yanıt, silinmiş mesaj, GIF yeri, ekip uyarısı ve yanıt çubuğu (ekran açılışındaki ağ isteği bittikten sonra).
		if (t == 12 && SHOTS.get(i).name.startsWith("56-friends-chat")) chatDemo(mc, false);
		if (t == 12 && SHOTS.get(i).name.startsWith("57-friends-report")) chatDemo(mc, true);
		// Hesap yönetimi: launcher olmadan da Microsoft düğmesi ve ekleme satırı görünsün (yenileme hatası "ulaşılamıyor" yapar).
		if (t == 22 && SHOTS.get(i).name.equals("53-accounts")) {
			try {
				set(com.patron.pclient.bridge.Accounts.class, "reachable", true);
			} catch (ReflectiveOperationException e) {
				PClientFabric.LOG.error("devshot hesaplar", e);
			}
		}
		if (t == 20 && SHOTS.get(i).name.equals("01-home")) {
			try {
				var open = com.patron.pclient.gui.PcScreen.class.getDeclaredField("accountOpen");
				open.setAccessible(true);
				open.setBoolean(null, true);
				com.patron.pclient.bridge.Accounts.refresh();
			} catch (ReflectiveOperationException e) {
				PClientFabric.LOG.error("devshot hesap menüsü", e);
			}
		}
		//#if MC < 1.20.2
		//$ // Döndürülmüş modelde gölge kalmamalı (ışık modelle döner).
		//#if MC >= 1.15
		//$ if (SHOTS.get(i).name.equals("52-title-profile") && PlayerModel120.last != null) {
		//$ 	// Model dört açıda da aydınlık olmalı (0, 90, 180, 270 derece).
		//$ 	if (t == 4 || t == 9 || t == 14 || t == 19) PlayerModel120.last.devRotate((t - 4) / 5 * 90f);
		//#else
		//$ if (SHOTS.get(i).name.equals("52-title-profile") && PlayerModel114.last != null) {
		//$ 	if (t == 4 || t == 9 || t == 14 || t == 19) PlayerModel114.last.devRotate((t - 4) / 5 * 90f);
		//#endif
		//$ 	if (t == 7 || t == 12 || t == 17 || t == 22) grab("52-rot" + ((t - 7) / 5 * 90) + ".png", msg -> {});
		//$ }
		//#endif
		//#if MC >= 1.15
		if (t == 27 && SHOTS.get(i).name.equals("54-sodium-video") && !(mc.screen instanceof HostScreen)) {
			Screen sodium = mc.screen;
			PClientFabric.LOG.info("devcheck sodium yenileme -> {}", RecommendedPrompt.fresh(sodium) != sodium);
			for (var child : List.copyOf(sodium.children()))
				if (child instanceof net.minecraft.client.gui.components.AbstractWidget w && w.getMessage().getString().startsWith("PClient")) RecommendedPrompt.open(sodium);
			PClientFabric.LOG.info("devcheck sodium düğmesi -> {}", name(mc.screen));
		}
		//#endif
		//#if MC < 1.20.3
		//$ // Daha yeni sürümde oynanmış dünya açılmamalı (dünya klasörü bütün sürümlerde ortaktır).
		//$ if (t == 27 && WORLD_ONLY && SHOTS.get(i).name.equals("10-worlds")) {
		//$ 	com.patron.pclient.platform.Platform.game().openWorld("New World", null);
		//$ 	PClientFabric.LOG.info("devcheck yeni sürüm dünyası -> ekran {} sunucu {}", name(mc.screen), mc.getSingleplayerServer() == null ? "yok" : "AÇILDI");
		//$ }
		//#endif
		if (t == 25) {
			PClientFabric.LOG.info("devshot user -> {}", mc.getUser().getName());
			String name = SHOTS.get(i).name + ".png";
			grab(name, msg -> PClientFabric.LOG.info("devshot {}", name));
		}
	}

	/** Oyun penceresinin ekran görüntüsü (1.21.6'dan beri küçültme çarpanı da alır). */
	private static void grab(String name, java.util.function.Consumer<net.minecraft.network.chat.Component> done) {
		Minecraft mc = Minecraft.getInstance();
		//#if MC >= 1.21.6
		Screenshot.grab(new File(DIR), name, mc.getMainRenderTarget(), 1, done);
		//#elif MC >= 1.17
		//$ Screenshot.grab(new File(DIR), name, mc.getMainRenderTarget(), done);
		//#else
		//$ Screenshot.grab(new File(DIR), name, mc.getWindow().getWidth(), mc.getWindow().getHeight(), mc.getMainRenderTarget(), done);
		//#endif
	}
}
