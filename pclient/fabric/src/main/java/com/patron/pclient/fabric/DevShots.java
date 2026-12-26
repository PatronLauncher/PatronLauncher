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
		new Shot("38-modrinth-detail-loaded", () -> Minecraft.getInstance().gui.screen()),
		new Shot("39-modrinth-gallery", () -> modrinthPage("GALLERY")),
		new Shot("40-modrinth-versions", () -> modrinthPage("VERSIONS")),
		// Arkadaşlar: örnek verilerle (köprü yokken) liste, sağ tık menüsü, onay penceresi, gizlilik ve ana menü paneli.
		new Shot("48-friends-demo", () -> friendsDemo(null)),
		new Shot("49-friends-menu", () -> friendsDemo("menu")),
		new Shot("50-friends-confirm", () -> friendsDemo("confirm")),
		new Shot("51-friends-privacy", () -> friendsDemo("privacy")),
		new Shot("52-title-profile", () -> {
			friendsDemo(null);
			return HostScreen.of(new com.patron.pclient.gui.PClientTitleScreen());
		}),
		new Shot("53-accounts", DevShots::accountsDemo),
		new Shot("54-sodium-video", DevShots::sodiumVideo),
		new Shot("55-modrinth-mods", () -> modrinthPage("mods")),
		new Shot("41-title-panels", () -> HostScreen.of(new com.patron.pclient.gui.PClientTitleScreen())),
		new Shot("42-title-panels-loaded", () -> Minecraft.getInstance().gui.screen()),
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
		: ALL.stream().filter(s -> s.name.equals("10-worlds")).collect(java.util.stream.Collectors.toList());

	private DevShots() {}

	/** Arkadaş ekranı için örnek veriler (yalnızca -Pdevshots); mode: null | menu | confirm | privacy. */
	/** Hesap yönetimi: launcher yokken listeye örnek hesaplar konur. */
	/** Sodium yüklüyse (gradle runClient -Psodium) görüntü ayarları: sol listede PClient bölümü görünmeli. */
	private static Screen sodiumVideo() {
		try {
			return (Screen) Class.forName("net.caffeinemc.mods.sodium.client.gui.VideoSettingsScreen").getMethod("createScreen", Screen.class).invoke(null, (Object) null);
		} catch (ReflectiveOperationException e) {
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
				var hit = page.hits().getFirst();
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
				var hit = page.hits().getFirst();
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
				close.invoke(((com.patron.pclient.fabric.HostScreen) mc.gui.screen()).screen());
				PClientFabric.LOG.info("devshot dock close -> {}", name(mc.gui.screen()));
			} catch (ReflectiveOperationException e) {
				PClientFabric.LOG.error("devshot dock", e);
			}
		}
	}

	/** Dünya testi: PClient formuyla düz dünya oluşturur, ESC menüsünü dener ve oyunu kapatır. */
	private static void inWorld(Minecraft mc, int t) {
		if (t == 0) {
			var screen = new com.patron.pclient.gui.PClientCreateWorldScreen(null);
			mc.gui.setScreen(HostScreen.of(screen));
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
		if (mc.level == null || mc.player == null) {
			if (t > 20 * 120) mc.stop();
			return;
		}
		if (worldAt < 0) worldAt = t;
		int w = t - worldAt;
		//#if MC >= 26.3
		if (com.patron.pclient.builds.DevGhost.active()) {
			ghost(mc, w);
			return;
		}
		//#endif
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
				var world = server.overworld();
				var tnt = new net.minecraft.world.entity.item.PrimedTnt(world, tntX, tntY, tntZ, null);
				tnt.setFuse(400);
				world.addFreshEntity(tnt);
			});
			var chat = mc.gui.hud.getChat();
			for (int n = 0; n < 3; n++) chat.addClientSystemMessage(net.minecraft.network.chat.Component.literal("PClient tekrar deneme"));
			chat.addClientSystemMessage(net.minecraft.network.chat.Component.literal("Merhaba " + mc.getUser().getName()));
			var list = com.patron.pclient.modules.Waypoints.current();
			list.add(new com.patron.pclient.modules.Waypoints.Waypoint("Ev", p.getBlockX() + 12, p.getBlockY(), p.getBlockZ() - 20,
				com.patron.pclient.modules.Waypoints.dimension(), 0xFF38BDF8));
			list.add(new com.patron.pclient.modules.Waypoints.Waypoint("Maden", p.getBlockX() - 30, p.getBlockY(), p.getBlockZ() + 40,
				com.patron.pclient.modules.Waypoints.dimension(), 0xFFFFD43B));
			// Hedef bilgisi ve pusula için kamerayı biraz aşağı ve kuzeydoğuya çevir.
			p.setYRot(-150f);
			p.setXRot(25f);
		}
		if (w == 80) Screenshot.grab(new File(DIR), "21-hud-ingame.png", mc.gameRenderer.mainRenderTarget(), 1, msg -> PClientFabric.LOG.info("devshot 21-hud-ingame.png"));
		if (w == 85) PClientFabric.LOG.info("devshot fps {}", mc.getFps());
		if (w == 90) mc.gui.setScreen(HostScreen.of(new ModulesScreen(ModulesScreen.Tab.WAYPOINTS)));
		if (w == 110) Screenshot.grab(new File(DIR), "22-waypoints.png", mc.gameRenderer.mainRenderTarget(), 1, msg -> PClientFabric.LOG.info("devshot 22-waypoints.png"));
		if (w == 115) mc.gui.setScreen(HostScreen.of(new ModulesScreen(ModulesScreen.Tab.MODULES)));
		if (w == 135) Screenshot.grab(new File(DIR), "23-modules-ingame.png", mc.gameRenderer.mainRenderTarget(), 1, msg -> PClientFabric.LOG.info("devshot 23-modules-ingame.png"));
		if (w == 140) mc.gui.setScreen(null);
		if (w == 142) {
			ModuleManager.byId("music").setEnabled(true);
			//#if MC >= 26.3
			com.patron.pclient.platform.Hooks.onKey(com.mojang.blaze3d.platform.InputConstants.KEY_J);
			//#else
			//$ com.patron.pclient.platform.Hooks.onKey(com.patron.pclient.platform.KeyCodes.fromGlfw(com.mojang.blaze3d.platform.InputConstants.KEY_J));
			//#endif
			PClientFabric.LOG.info("devshot music key -> {}", name(mc.gui.screen()));
		}
		if (w == 146) Screenshot.grab(new File(DIR), "30-music-overlay.png", mc.gameRenderer.mainRenderTarget(), 1, msg -> PClientFabric.LOG.info("devshot 30-music-overlay.png"));
		if (w == 149 && mc.gui.screen() != null) {
			mc.gui.screen().keyPressed(new net.minecraft.client.input.KeyEvent(com.mojang.blaze3d.platform.InputConstants.KEY_J, 0, 0));
			PClientFabric.LOG.info("devshot music key again -> {}", name(mc.gui.screen()));
		}
		if (w == 152) {
			checkNetwork();
			var name = mc.getUser().getName();
			var chat = mc.gui.hud.getChat();
			chat.addClientSystemMessage(net.minecraft.network.chat.Component.literal("<" + name + "> selam"));
			chat.addClientSystemMessage(net.minecraft.network.chat.Component.literal("[VIP] " + name + " » merhaba"));
			chat.addClientSystemMessage(net.minecraft.network.chat.Component.literal(name + " oyuna katıldı"));
			var self = mc.getConnection().getPlayerInfo(mc.player.getUUID());
			PClientFabric.LOG.info("devcheck tab adı başlangıcı {}", (int) mc.gui.hud.getTabList().getNameForDisplay(self).getString().charAt(0));
			mc.gui.hud.getTabList().setVisible(true);
		}
		if (w == 158) Screenshot.grab(new File(DIR), "44-badge.png", mc.gameRenderer.mainRenderTarget(), 1, msg -> PClientFabric.LOG.info("devshot 44-badge.png"));
		if (w == 160) mc.gui.hud.getTabList().setVisible(false);
		if (w >= 162 && w < 162 + PARITY) {
			parity(mc, w - 162);
			return;
		}
		if (w >= 162) w -= PARITY;
		if (w == 162) mc.pauseGame(false);
		if (w == 170) PClientFabric.LOG.info("devshot ingame pause -> {}", name(mc.gui.screen()));
		if (w == 175) Screenshot.grab(new File(DIR), "16-pause-ingame.png", mc.gameRenderer.mainRenderTarget(), 1, msg -> PClientFabric.LOG.info("devshot 16-pause-ingame.png"));
		if (w == 190) mc.stop();
	}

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
		if (p == 100) Screenshot.grab(new File(DIR), "60-bulanti-acik.png", mc.gameRenderer.mainRenderTarget(), 1, msg -> PClientFabric.LOG.info("devshot 60-bulanti-acik.png"));
		if (p == 104) effects.nausea.set(true);
		if (p == 110) Screenshot.grab(new File(DIR), "61-bulanti-gizli.png", mc.gameRenderer.mainRenderTarget(), 1, msg -> PClientFabric.LOG.info("devshot 61-bulanti-gizli.png"));
		if (p == 112) outline.setEnabled(false);
		if (p == 118) Screenshot.grab(new File(DIR), "62-cerceve-kapali.png", mc.gameRenderer.mainRenderTarget(), 1, msg -> PClientFabric.LOG.info("devshot 62-cerceve-kapali.png"));
		if (p == 120) {
			outline.setEnabled(true);
			outline.color.set(0xFFFF2A3D);
			outline.thickness.set(3.0);
			command(mc, "effect give @e[type=pig] instant_damage 1 0");
		}
		if (p == 125) Screenshot.grab(new File(DIR), "63-vurus-rengi.png", mc.gameRenderer.mainRenderTarget(), 1, msg -> PClientFabric.LOG.info("devshot 63-vurus-rengi.png"));
	}

	private static void command(Minecraft mc, String full) {
		var server = mc.getSingleplayerServer();
		if (server == null) return;
		server.execute(() -> server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), full));
	}

	//#if MC >= 26.3
	/** -Pdevghost=<klasör>: yalnızca hayalet yapılar (bkz. DevGhost). Önce Turn'ün dönüşleri oyununkiyle karşılaştırılır. */
	private static void ghost(Minecraft mc, int w) {
		if (w == 0) {
			mc.options.framerateLimit().set(260);
			mc.options.enableVsync().set(false);
			mc.options.inactivityFpsLimit().set(net.minecraft.client.InactivityFpsLimit.MINIMIZED);
			ModuleManager.byId("chunkborders").setEnabled(false);
			checkTurns();
		}
		com.patron.pclient.builds.DevGhost.tick(new com.patron.pclient.builds.DevGhost.Game() {
			@Override public void command(String command) { DevShots.command(mc, command); }
			@Override public void shot(String name) { Screenshot.grab(new File(DIR), name + ".png", mc.gameRenderer.mainRenderTarget(), 1, msg -> {}); }
			@Override public void note(String text) { PClientFabric.LOG.info("devghost {}", text); }
			@Override public int fps() { return mc.getFps(); }
			@Override public int ground() { return -60; }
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
					var ours = Ghost26.INSTANCE.state(build.turned(way & 3, way >= 4).palette[1]);
					if (ours == game) continue;
					wrong++;
					if (blocks.add(block + (way < 4 ? " döner" : " aynalanır"))) PClientFabric.LOG.info("devghost dönüş {} {}: oyun {} bizim {}", way, state, game, ours);
				}
			}
		PClientFabric.LOG.info("devghost dönüş: {} durum, {} fark, {} blok", states, wrong, blocks.size());
	}
	//#endif

	/** -Pdevsite=<adres>: yalnızca kozmetikler. Arkadan, önden, eğilirken, elytra ile, gece ve envanterde. */
	private static void cosmetics(Minecraft mc, int w) {
		var game = com.patron.pclient.platform.Platform.game();
		if (w == 10) {
			//#if MC >= 26.2
			if (!mc.gui.hud.isHidden()) mc.gui.hud.toggle();
			//#else
			//$ mc.options.hideGui = true;
			//#endif
			game.setCameraView("back");
			command(mc, "time set noon");
			ModuleManager.byId("chunkborders").setEnabled(false);
		}
		if (w == 100) Screenshot.grab(new File(DIR), "70-cosmetics-back.png", mc.gameRenderer.mainRenderTarget(), 1, msg -> PClientFabric.LOG.info("devshot 70-cosmetics-back"));
		if (w == 102) game.setCameraView("front");
		if (w == 115) Screenshot.grab(new File(DIR), "71-cosmetics-front.png", mc.gameRenderer.mainRenderTarget(), 1, msg -> PClientFabric.LOG.info("devshot 71-cosmetics-front"));
		if (w == 117) game.setCameraView("back");
		if (w >= 120 && w < 142) mc.options.keyShift.setDown(true);
		if (w == 142) mc.options.keyShift.setDown(false);
		if (w == 140) Screenshot.grab(new File(DIR), "72-cosmetics-sneak.png", mc.gameRenderer.mainRenderTarget(), 1, msg -> PClientFabric.LOG.info("devshot 72-cosmetics-sneak"));
		if (w == 145) chest(mc, net.minecraft.world.item.Items.ELYTRA);
		if (w == 165) Screenshot.grab(new File(DIR), "73-cosmetics-elytra.png", mc.gameRenderer.mainRenderTarget(), 1, msg -> PClientFabric.LOG.info("devshot 73-cosmetics-elytra"));
		if (w == 170) {
			chest(mc, net.minecraft.world.item.Items.AIR);
			command(mc, "time set midnight");
			game.setCameraView("front");
		}
		if (w == 210) Screenshot.grab(new File(DIR), "74-cosmetics-night.png", mc.gameRenderer.mainRenderTarget(), 1, msg -> PClientFabric.LOG.info("devshot 74-cosmetics-night"));
		if (w == 212) mc.gui.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player));
		if (w == 225) Screenshot.grab(new File(DIR), "75-cosmetics-inventory.png", mc.gameRenderer.mainRenderTarget(), 1, msg -> PClientFabric.LOG.info("devshot 75-cosmetics-inventory"));
		// Gardırop: market, denenen kozmetik, sonra oyunda çıkarılıp yeniden takma (dünyadaki karakterde hemen görünmeli).
		if (w == 230) mc.gui.setScreen(HostScreen.of(new com.patron.pclient.gui.WardrobeScreen(null)));
		if (w == 300) Screenshot.grab(new File(DIR), "76-wardrobe.png", mc.gameRenderer.mainRenderTarget(), 1, msg -> PClientFabric.LOG.info("devshot 76-wardrobe"));
		if (w == 302) for (com.patron.pclient.cosmetics.Wardrobe.Entry e : com.patron.pclient.cosmetics.Wardrobe.worn()) com.patron.pclient.cosmetics.Wardrobe.takeOff(e.id);
		if (w == 320) Screenshot.grab(new File(DIR), "77-wardrobe-off.png", mc.gameRenderer.mainRenderTarget(), 1, msg -> PClientFabric.LOG.info("devshot 77-wardrobe-off"));
		if (w == 322) {
			mc.gui.setScreen(null);
			game.setCameraView("back");
		}
		if (w == 334) Screenshot.grab(new File(DIR), "78-live-off.png", mc.gameRenderer.mainRenderTarget(), 1, msg -> PClientFabric.LOG.info("devshot 78-live-off"));
		if (w == 336) for (com.patron.pclient.cosmetics.Wardrobe.Entry e : com.patron.pclient.cosmetics.Wardrobe.entries()) com.patron.pclient.cosmetics.Wardrobe.wear(e.id);
		if (w == 348) Screenshot.grab(new File(DIR), "79-live-on.png", mc.gameRenderer.mainRenderTarget(), 1, msg -> PClientFabric.LOG.info("devshot 79-live-on"));
		// Emote'lar: arkadan ve önden dans, havada takla, selam, çark ve market.
		if (w == 350) for (com.patron.pclient.cosmetics.Wardrobe.Entry e : com.patron.pclient.cosmetics.Wardrobe.emotes()) if (e.id.equals("victory-dance")) com.patron.pclient.cosmetics.Emotes.play(e);
		if (w == 368) Screenshot.grab(new File(DIR), "80-emote-dance-back.png", mc.gameRenderer.mainRenderTarget(), 1, msg -> PClientFabric.LOG.info("devshot 80-emote-dance-back"));
		if (w == 370) game.setCameraView("front");
		if (w == 379) Screenshot.grab(new File(DIR), "81-emote-dance-front.png", mc.gameRenderer.mainRenderTarget(), 1, msg -> PClientFabric.LOG.info("devshot 81-emote-dance-front"));
		if (w == 381) for (com.patron.pclient.cosmetics.Wardrobe.Entry e : com.patron.pclient.cosmetics.Wardrobe.emotes()) if (e.id.equals("backflip")) com.patron.pclient.cosmetics.Emotes.play(e);
		if (w == 394) Screenshot.grab(new File(DIR), "82-emote-flip.png", mc.gameRenderer.mainRenderTarget(), 1, msg -> PClientFabric.LOG.info("devshot 82-emote-flip"));
		if (w == 428) for (com.patron.pclient.cosmetics.Wardrobe.Entry e : com.patron.pclient.cosmetics.Wardrobe.emotes()) if (e.id.equals("friendly-wave")) com.patron.pclient.cosmetics.Emotes.play(e);
		if (w == 442) Screenshot.grab(new File(DIR), "83-emote-wave.png", mc.gameRenderer.mainRenderTarget(), 1, msg -> PClientFabric.LOG.info("devshot 83-emote-wave"));
		if (w == 498) Screenshot.grab(new File(DIR), "84-emote-over.png", mc.gameRenderer.mainRenderTarget(), 1, msg -> PClientFabric.LOG.info("devshot 84-emote-over"));
		if (w == 500) mc.gui.setScreen(HostScreen.of(new com.patron.pclient.gui.EmoteWheelScreen()));
		if (w == 528) Screenshot.grab(new File(DIR), "85-emote-wheel.png", mc.gameRenderer.mainRenderTarget(), 1, msg -> PClientFabric.LOG.info("devshot 85-emote-wheel"));
		if (w == 530) mc.gui.setScreen(HostScreen.of(com.patron.pclient.gui.WardrobeScreen.emotes()));
		if (w == 563) Screenshot.grab(new File(DIR), "86-emote-market.png", mc.gameRenderer.mainRenderTarget(), 1, msg -> PClientFabric.LOG.info("devshot 86-emote-market"));
		// Pet: dururken arkadan, yürürken, koşarken, birinci kişide ve gardıropta.
		if (w == 565) {
			mc.gui.setScreen(null);
			game.setCameraView("back");
			command(mc, "time set noon");
			for (com.patron.pclient.cosmetics.Wardrobe.Entry e : com.patron.pclient.cosmetics.Wardrobe.entries()) if (e.id.equals("ember-fox")) com.patron.pclient.cosmetics.Wardrobe.wear(e.id);
		}
		if (w == 615) Screenshot.grab(new File(DIR), "87-pet-idle.png", mc.gameRenderer.mainRenderTarget(), 1, msg -> PClientFabric.LOG.info("devshot 87-pet-idle"));
		if (w >= 617 && w < 651) mc.options.keyUp.setDown(true);
		if (w >= 633 && w < 651) mc.options.keySprint.setDown(true);
		if (w == 651) {
			mc.options.keyUp.setDown(false);
			mc.options.keySprint.setDown(false);
		}
		if (w == 631) Screenshot.grab(new File(DIR), "88-pet-walk.png", mc.gameRenderer.mainRenderTarget(), 1, msg -> PClientFabric.LOG.info("devshot 88-pet-walk"));
		if (w == 649) Screenshot.grab(new File(DIR), "89-pet-run.png", mc.gameRenderer.mainRenderTarget(), 1, msg -> PClientFabric.LOG.info("devshot 89-pet-run"));
		if (w == 661) {
			game.setCameraView("first");
			mc.player.turn(760, 200);
		}
		if (w == 677) Screenshot.grab(new File(DIR), "90-pet-first-person.png", mc.gameRenderer.mainRenderTarget(), 1, msg -> PClientFabric.LOG.info("devshot 90-pet-first-person"));
		if (w == 679) mc.gui.setScreen(HostScreen.of(new com.patron.pclient.gui.WardrobeScreen(null)));
		if (w == 729) Screenshot.grab(new File(DIR), "91-pet-wardrobe.png", mc.gameRenderer.mainRenderTarget(), 1, msg -> PClientFabric.LOG.info("devshot 91-pet-wardrobe"));
		if (w == 735) mc.stop();
	}

	private static void chest(Minecraft mc, net.minecraft.world.item.Item item) {
		var server = mc.getSingleplayerServer();
		if (server != null) server.execute(() -> server.getPlayerList().getPlayers().get(0)
			.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, new net.minecraft.world.item.ItemStack(item)));
	}

	private static int worldAt = -1;

	/** Günlükte ekranın adı; barındırılan çekirdek ekranlar kendi adıyla yazılır (referans günlükleriyle karşılaştırma için). */
	private static String name(Screen s) {
		if (s == null) return "null";
		if (s instanceof com.patron.pclient.fabric.HostScreen h) return h.screen().getClass().getSimpleName();
		return s.getClass().getSimpleName();
	}

	/** Disconnect raporlarındaki çerçeveyi gerçek çözücüden geçirir; varlık servisini de dener. */
	private static void checkNetwork() {
		var access = net.minecraft.core.RegistryAccess.fromRegistryOfRegistries(net.minecraft.core.registries.BuiltInRegistries.REGISTRY);
		var info = net.minecraft.network.protocol.game.GameProtocols.CLIENTBOUND_TEMPLATE.bind(net.minecraft.network.RegistryFriendlyByteBuf.decorator(access));
		var channel = new io.netty.channel.embedded.EmbeddedChannel(new net.minecraft.network.PacketDecoder<>(info));
		var real = io.netty.buffer.Unpooled.buffer();
		@SuppressWarnings("unchecked")
		var codec = (net.minecraft.network.codec.StreamCodec<io.netty.buffer.ByteBuf, net.minecraft.network.protocol.Packet<?>>) (net.minecraft.network.codec.StreamCodec<?, ?>) info.codec();
		codec.encode(real, new net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket(7,
			new net.minecraft.world.entity.PositionMoveRotation(net.minecraft.world.phys.Vec3.ZERO, net.minecraft.world.phys.Vec3.ZERO, 0f, 0f), java.util.Set.of()));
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

	public static void tick() {
		if (DIR == null) return;
		Minecraft mc = Minecraft.getInstance();
		// Pencere arka plana düşerse oyun duraklamasın (oyun içi çekimler duraklatma menüsüne dönüşüyordu).
		mc.options.pauseOnLostFocus = false;
		if (tick < 0) {
			if (!(mc.gui.screen() instanceof TitleScreen || mc.gui.screen() instanceof com.patron.pclient.fabric.HostScreen h && h.screen() instanceof com.patron.pclient.gui.PClientTitleScreen)) return;
			tick = 0;
		}
		// Kaynaklar yeniden yüklenirken (yükleme ekranı) beklenir: yavaş makinede çekimler yükleme ekranına denk geliyordu.
		if (mc.gui.overlay() != null) return;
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
			if (next != mc.gui.screen()) mc.gui.setScreen(next);
		}
		// Tıklama testi: ana ekrandaki MODÜLLER düğmesine gerçek bir sol tık olayı gönderilir.
		if (t == 27 && SHOTS.get(i).name.equals("01-home")) {
			var s = mc.gui.screen();
			double x = s.width / 2.0, y = s.height / 2.0 - 18 + 34 + 11;
			s.mouseClicked(new net.minecraft.client.input.MouseButtonEvent(x, y,
				new net.minecraft.client.input.MouseButtonInfo(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT, 0)), false);
			PClientFabric.LOG.info("devshot click -> {}", name(mc.gui.screen()));
		}
		// Arama kutusu: modüller açılınca metin girişi (SDL) başlamış olmalı.
		if (t == 20 && SHOTS.get(i).name.equals("02-modules")) {
			try {
				var f = com.mojang.blaze3d.platform.TextInputManager.class.getDeclaredField("textInputEnabled");
				f.setAccessible(true);
				PClientFabric.LOG.info("devshot textInput -> {}", f.get(mc.textInputManager()));
			} catch (ReflectiveOperationException e) {
				PClientFabric.LOG.warn("devshot textInput okunamadı", e);
			}
		}
		// ESC testi: ayarlardan ESC ile çıkınca PClient ana menüsü gelmeli.
		if (t == 28 && SHOTS.get(i).name.equals("03-settings")) {
			mc.gui.screen().keyPressed(new net.minecraft.client.input.KeyEvent(com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE, 0, 0));
			PClientFabric.LOG.info("devshot esc -> {}", name(mc.gui.screen()));
		}
		if (t == 26 && SHOTS.get(i).name.startsWith("1") && SHOTS.get(i).name.contains("vanilla"))
			PClientFabric.LOG.info("devshot {} -> {}", SHOTS.get(i).name, name(mc.gui.screen()));
		featureChecks(SHOTS.get(i).name, t, mc);
		// HUD düzenleyici: otomatik hizalama ve geri alma gerçek düğme işleviyle denenir.
		if (t == 15 && SHOTS.get(i).name.equals("28-hud-arrange")) {
			try {
				var s = ((com.patron.pclient.fabric.HostScreen) mc.gui.screen()).screen();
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
		if (t == 25) {
			PClientFabric.LOG.info("devshot user -> {}", mc.getUser().getName());
			String name = SHOTS.get(i).name + ".png";
			Screenshot.grab(new File(DIR), name, mc.gameRenderer.mainRenderTarget(), 1, msg -> PClientFabric.LOG.info("devshot {}", name));
		}
	}
}
