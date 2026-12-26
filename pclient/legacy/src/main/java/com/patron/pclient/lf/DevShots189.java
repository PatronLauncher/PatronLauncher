package com.patron.pclient.lf;

import com.patron.pclient.config.PClientConfig;
import com.patron.pclient.gui.HudEditorScreen;
import com.patron.pclient.gui.ModuleSettingsScreen;
import com.patron.pclient.gui.ModulesScreen;
import com.patron.pclient.gui.PClientCreateWorldScreen;
import com.patron.pclient.gui.PClientHomeScreen;
import com.patron.pclient.gui.PClientModsScreen;
import com.patron.pclient.gui.PClientMusicScreen;
import com.patron.pclient.gui.PClientPauseScreen;
import com.patron.pclient.gui.PClientServerEditScreen;
import com.patron.pclient.gui.PClientServersScreen;
import com.patron.pclient.gui.PClientThemesScreen;
import com.patron.pclient.gui.PClientTitleScreen;
import com.patron.pclient.gui.PClientWorldsScreen;
import com.patron.pclient.module.ModuleManager;
import com.patron.pclient.platform.NewWorld;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.gui.screen.world.SelectWorldScreen;
import net.minecraft.client.util.ScreenshotUtils;

import java.io.File;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Geliştirme: gradle -p legacy runClient -Pdevshots=<klasör> PClient ekranlarını sırayla açıp ekran görüntüsü alır,
 * sonra düz bir dünyada HUD'u çeker ve oyunu kapatır. Normal oyunda hiçbir şey yapmaz.
 */
public final class DevShots189 {
	private static final String DIR = System.getProperty("pclient.devshots");
	private static int tick = -1;

	private static final class Shot {
		final String name;
		final Supplier<Screen> screen;

		Shot(String name, Supplier<Screen> screen) {
			this.name = name;
			this.screen = screen;
		}
	}

	private static final List<Shot> SHOTS = Arrays.asList(
		new Shot("00-title", () -> HostScreen189.of(new PClientTitleScreen())),
		new Shot("01-home", () -> HostScreen189.of(new PClientHomeScreen())),
		new Shot("02-modules", () -> HostScreen189.of(new ModulesScreen(ModulesScreen.Tab.MODULES))),
		new Shot("03-settings", () -> HostScreen189.of(new ModulesScreen(ModulesScreen.Tab.SETTINGS))),
		new Shot("04-module-zoom", () -> HostScreen189.of(new ModuleSettingsScreen(ModuleManager.byId("zoom"), null))),
		new Shot("05-hud-editor", () -> HostScreen189.of(new HudEditorScreen(null))),
		new Shot("06-music", () -> HostScreen189.of(new PClientMusicScreen(null))),
		new Shot("07-themes", () -> HostScreen189.of(new PClientThemesScreen(null))),
		new Shot("08-mods", () -> HostScreen189.of(new PClientModsScreen(null))),
		new Shot("09-pause", () -> HostScreen189.of(new PClientPauseScreen())),
		new Shot("10-worlds", () -> HostScreen189.of(new PClientWorldsScreen(new PClientTitleScreen()))),
		new Shot("11-create-world", () -> HostScreen189.of(new PClientCreateWorldScreen(null))),
		new Shot("12-servers", () -> HostScreen189.of(new PClientServersScreen(new PClientTitleScreen()))),
		new Shot("13-server-add", () -> HostScreen189.of(PClientServerEditScreen.add(null, d -> {}))),
		new Shot("14-vanilla-select-world", () -> new SelectWorldScreen(null)),
		new Shot("15-vanilla-multiplayer", () -> new MultiplayerScreen(null)),
		new Shot("16-modrinth-shaders", () -> modrinth("SHADER", null)),
		new Shot("17-modrinth-resource", () -> modrinth("RESOURCE", null)),
		new Shot("18-modrinth-installed", () -> modrinth("INSTALLED", null)),
		new Shot("19-modrinth-detail", () -> modrinth(null, com.patron.pclient.bridge.Modrinth.installedHits().stream().findFirst().orElse(null))));

	private static Screen modrinth(String tab, com.patron.pclient.bridge.Modrinth.Hit open) {
		try {
			if (tab != null) {
				java.lang.reflect.Field f = com.patron.pclient.gui.PClientModrinthScreen.class.getDeclaredField("tab");
				f.setAccessible(true);
				for (Object t : f.getType().getEnumConstants()) if (t.toString().equals(tab)) f.set(null, t);
			}
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
		return HostScreen189.of(open == null ? new com.patron.pclient.gui.PClientModrinthScreen(null) : new com.patron.pclient.gui.PClientModrinthScreen(null, open));
	}

	/** Gerçek indirme: bir kaynak paketi kurulur ve etkinleştirilir; shader indirmesi reddedilmeli. */
	private static void modrinthInstall(MinecraftClient mc) {
		com.patron.pclient.bridge.Modrinth.search(com.patron.pclient.bridge.Modrinth.Kind.SHADER, "", 0).thenCompose(p -> com.patron.pclient.bridge.Modrinth.install(
			p.hits().isEmpty() ? com.patron.pclient.bridge.Modrinth.installedHits().get(0) : p.hits().get(0)))
			.whenComplete((v, e) -> {
				note("shader indirme: " + (e == null ? "İNDİ (hata)" : com.patron.pclient.bridge.Modrinth.error()));
				com.patron.pclient.bridge.Modrinth.search(com.patron.pclient.bridge.Modrinth.Kind.RESOURCE, "pvp", 0).thenCompose(p -> com.patron.pclient.bridge.Modrinth.install(p.hits().get(0)))
					.whenComplete((w, x) -> mc.submit(() -> {
						com.patron.pclient.bridge.Modrinth.installedHits().forEach(h -> com.patron.pclient.bridge.Modrinth.toggleResource(com.patron.pclient.bridge.Modrinth.installedFile(h.id())));
						note("paket kuruldu: " + (x == null ? com.patron.pclient.bridge.Modrinth.installedHits().size() : x));
					}));
			});
	}

	/** Etkin paketi kaldırır; dosyanın gerçekten silindiği yazılır. */
	private static void modrinthRemove(MinecraftClient mc) {
		for (com.patron.pclient.bridge.Modrinth.Hit h : com.patron.pclient.bridge.Modrinth.installedHits()) {
			String file = com.patron.pclient.bridge.Modrinth.installedFile(h.id());
			boolean active = com.patron.pclient.bridge.Modrinth.resourceActive(file);
			com.patron.pclient.bridge.Modrinth.remove(h).whenComplete((v, e) -> note("kaldırma: etkin=" + active + " dosya duruyor="
				+ new File(mc.runDirectory, "resourcepacks/" + file).exists() + " listede=" + com.patron.pclient.bridge.Modrinth.installedHits().size()));
		}
	}

	private DevShots189() {}

	public static boolean active() { return DIR != null; }

	static void shot(MinecraftClient mc, String name) {
		//#if MC >= 1.12
		//$ ScreenshotUtils.method_12154(new File(DIR), name + ".png", mc.width, mc.height, mc.getFramebuffer());
		//#else
		ScreenshotUtils.saveScreenshot(new File(DIR), name + ".png", mc.width, mc.height, mc.getFramebuffer());
		//#endif
		PClientLegacy.LOG.info("devshot " + name + " -> " + (mc.currentScreen == null ? "oyun" : mc.currentScreen instanceof HostScreen189
			? ((HostScreen189) mc.currentScreen).screen().getClass().getSimpleName() : mc.currentScreen.getClass().getSimpleName()));
	}

	private static int warmTicks;

	/** Hazır oyun testi: gizli açılan oyuna launcher gibi "SHOW" gönderir; durum notes.txt'ye yazılır. */
	private static void warmCheck(MinecraftClient mc) {
		int t = ++warmTicks;
		if (t == 200) {
			note("gizli=" + com.patron.pclient.platform.WarmStart.hidden() + " ekran=" + mc.currentScreen + " parent=" + org.lwjgl.opengl.Display.getParent());
			com.patron.pclient.platform.WarmStart.handle("SHOW");
		}
		if (t == 260) {
			note("gösterildi gizli=" + com.patron.pclient.platform.WarmStart.hidden() + " parent=" + org.lwjgl.opengl.Display.getParent()
					+ " aktif=" + org.lwjgl.opengl.Display.isActive() + " boyut=" + org.lwjgl.opengl.Display.getWidth() + "x" + org.lwjgl.opengl.Display.getHeight());
			shot(mc, "warm-shown");
		}
		if (t == 300) mc.scheduleStop();
	}

	static void note(String line) {
		try {
			java.nio.file.Files.write(java.nio.file.Paths.get(DIR, "notes.txt"), (System.currentTimeMillis() + " " + line + "\n").getBytes(java.nio.charset.StandardCharsets.UTF_8),
					java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND);
		} catch (java.io.IOException e) {
			PClientLegacy.LOG.warn("notes.txt yazılamadı", e);
		}
	}

	public static void tick() {
		if (DIR == null) return;
		MinecraftClient mc = MinecraftClient.getInstance();
		if (Boolean.getBoolean(com.patron.pclient.platform.WarmStart.PROPERTY)) {
			warmCheck(mc);
			return;
		}
		mc.options.pauseOnLostFocus = false;
		if (DevBench189.ON) {
			DevBench189.tick(mc);
			return;
		}
		if (tick < 0) {
			if (!(mc.currentScreen instanceof HostScreen189)) return;
			tick = 0;
		}
		tick++;
		//#if MC < 1.12
		if (com.patron.pclient.builds.DevGhost.active()) {
			if (tick == 1) Worlds189.create(new NewWorld("PClient Test " + System.currentTimeMillis(), "1", "creative", "peaceful", "flat", true, false, false));
			if (tick > 1 && mc.world != null && mc.player != null) ghost(mc, ghostTick++);
			return;
		}
		//#endif
		if (tick <= 260) {
			interact(mc);
			return;
		}
		int phase = tick - 260;
		if (phase < 0) return;
		int i = phase / 25, t = phase % 25;
		if (i < SHOTS.size()) {
			if (t == 0) mc.setScreen(SHOTS.get(i).screen.get());
			if (t == 22) shot(mc, SHOTS.get(i).name);
			return;
		}
		int w = phase - SHOTS.size() * 25;
		if (w == 0) {
			modrinthRemove(mc);
			for (String id : new String[] { "fps", "cps", "ping", "clock", "coords", "keystrokes", "armor", "effects", "direction" }) {
				com.patron.pclient.module.Module m = ModuleManager.byId(id);
				if (m != null) m.setEnabled(true);
			}
			Worlds189.create(new NewWorld("PClient Test " + System.currentTimeMillis(), "1", "creative", "peaceful", "flat", true, false, false));
		}
		if (mc.world == null || mc.player == null) return;
		if (tick < 0) return;
		inWorld(mc);
	}

	//#if MC < 1.12
	private static int ghostTick;

	/** Sayısal blok tablosu (LegacyBlocks) oyunun kendisiyle karşılaştırılır: her satır var olan bir duruma gitmeli, ortak özellikler aynı olmalı. */
	private static void checkIds() {
		int rows = 0, wrong = 0;
		for (int id = 1; id <= 197; id++)
			for (int meta = 0; meta < 16; meta++) {
				com.patron.pclient.builds.BlockDef def = com.patron.pclient.builds.LegacyBlocks.state(id, meta);
				if (def == null || def.empty()) continue;
				rows++;
				Object state = Ghost189.INSTANCE.state(def);
				String game = state == null ? "yok" : state.toString();
				boolean ok = state != null && net.minecraft.block.Block.getIdByBlock(((net.minecraft.block.BlockState) state).getBlock()) != 0;
				if (ok && game.indexOf('[') > 0)
					for (String p : game.substring(game.indexOf('[') + 1, game.length() - 1).split(",")) {
						String[] kv = p.split("=");
						String ours = def.get(kv[0]);
						if (ours != null && !ours.equals(kv[1])) ok = false;
					}
				// Kapının öbür yarısı, düğme ve kolun yön adları oyunda başka yazılır: sayısal değerleri doğrudur.
				if (!ok && !def.name.endsWith("_door") && !def.name.endsWith("_button") && !def.name.equals("lever") && wrong++ < 80) note("devghost kimlik " + id + ":" + meta + " " + def + " -> " + game);
			}
		note("devghost kimlik: " + rows + " satır, " + wrong + " fark");
	}

	/** -Pdevghost=<klasör>: yalnızca hayalet yapılar (bkz. DevGhost). */
	private static void ghost(MinecraftClient mc, int w) {
		if (w == 0) {
			mc.setScreen(null);
			mc.options.maxFramerate = 260;
			mc.options.vsync = false;
			org.lwjgl.opengl.Display.setVSyncEnabled(false);
			World189.chunkBorders = false;
			checkIds();
		}
		com.patron.pclient.builds.DevGhost.tick(new com.patron.pclient.builds.DevGhost.Game() {
			// 1.8.9 blok adlarında ve oyun kiplerinde aynı yazım geçerlidir.
			@Override public void command(String command) { mc.player.sendChatMessage("/" + command); }
			@Override public void shot(String name) { DevShots189.shot(mc, name); }
			@Override public void note(String text) { DevShots189.note("devghost " + text); }
			@Override public int fps() { return MinecraftClient.getCurrentFps(); }
			@Override public int ground() { return 4; }
			@Override public void quit() { mc.scheduleStop(); }
		}, w);
	}
	//#endif

	/** Gerçek girdiyle deneme: alt çubuğa tıklar, sunucu formuna yazar, modeli döndürür ve kare süresini ölçer. */
	private static void interact(MinecraftClient mc) {
		if (tick == 1) note("açılışta paket klasörü: " + Arrays.toString(new File(mc.runDirectory, "resourcepacks").list()));
		if (tick == 2) modrinthInstall(mc);
		if (tick == 40) {
			java.util.Set<String> opened = new java.util.LinkedHashSet<>();
			Screen title = mc.currentScreen;
			int dockY = Math.round(title.height - 22 * Gfx189.fixedScale());
			for (int x = 0; x < title.width; x += 4) {
				mc.setScreen(title);
				((HostScreen189) title).mouseClicked(x, dockY, 0);
				if (mc.currentScreen != title) opened.add(mc.currentScreen instanceof HostScreen189
					? ((HostScreen189) mc.currentScreen).screen().getClass().getSimpleName() : mc.currentScreen.getClass().getSimpleName());
			}
			note("alt çubuk: " + opened);
			HostScreen189 form = HostScreen189.of(PClientServerEditScreen.add(null, d -> {}));
			mc.setScreen(form);
			String text = "oyna.test_1-x:25565/";
			int[] keys = { 24, 21, 49, 30, 52, 20, 18, 31, 20, 53, 2, 53, 45, 52, 3, 6, 6, 7, 6, 8 };
			for (int i = 0; i < text.length(); i++) form.keyPressed(text.charAt(i), keys[i]);
		}
		if (tick == 60) shot(mc, "30-typed");
		if (tick == 62) mc.setScreen(HostScreen189.of(new PClientTitleScreen()));
		for (int i = 0; i < 4; i++) {
			if (tick == 90 + i * 20) PlayerModel189.last.devRotate(new float[] { 30, 120, 210, 300 }[i]);
			if (tick == 90 + i * 20) PlayerModel189.devId = new UUID(0, i % 2);
			if (tick == 105 + i * 20) shot(mc, "31-model-" + i);
		}
		measure("ana menü", 170, 210);
		if (tick == 4) {
			PClientConfig.get().menuTheme = com.patron.pclient.gui.MenuThemes.VANILLA;
		}
		if (tick == 30) {
			shot(mc, "32-minecraft-theme");
			PClientConfig.get().menuTheme = "crimson";
		}
		if (tick == 212) mc.setScreen(HostScreen189.of(new ModulesScreen(ModulesScreen.Tab.MODULES)));
		measure("modüller", 220, 258);
	}

	private static void measure(String name, int from, int to) {
		if (tick == from) {
			HostScreen189.devFrames = 0;
			HostScreen189.devNanos = 0;
		}
		if (tick == to) note(name + ": " + HostScreen189.devFrames + " kare, kare başına "
			+ HostScreen189.devNanos / Math.max(1, HostScreen189.devFrames) / 1000 + " us");
	}

	private static int worldTick;

	/** -Pdevsite=<adres>: yalnızca kozmetikler. Arkadan, önden, eğilirken, elytra ile (1.12.2), gece ve envanterde. */
	private static void cosmetics(MinecraftClient mc, int w) {
		com.patron.pclient.platform.Game game = com.patron.pclient.platform.Platform.game();
		if (w == 60) {
			mc.setScreen(null);
			// Yaratıcıda envanter ekranı oyuncuyu göstermez.
			mc.player.sendChatMessage("/gamemode 0");
			mc.options.hudHidden = true;
			game.setCameraView("back");
			mc.player.sendChatMessage("/time set 6000");
		}
		if (w == 160) shot(mc, "70-cosmetics-back");
		if (w == 162) game.setCameraView("front");
		if (w == 175) shot(mc, "71-cosmetics-front");
		if (w == 177) game.setCameraView("back");
		if (w == 180 || w == 202) net.minecraft.client.option.KeyBinding.setKeyPressed(mc.options.sneakKey.getCode(), w == 180);
		if (w == 200) shot(mc, "72-cosmetics-sneak");
		//#if MC >= 1.9
		//$ if (w == 205) mc.player.sendChatMessage("/replaceitem entity @p slot.armor.chest minecraft:elytra");
		//$ if (w == 225) shot(mc, "73-cosmetics-elytra");
		//$ if (w == 228) mc.player.sendChatMessage("/replaceitem entity @p slot.armor.chest minecraft:air");
		//#endif
		if (w == 230) mc.player.sendChatMessage("/time set 18000");
		if (w == 232) game.setCameraView("front");
		if (w == 270) shot(mc, "74-cosmetics-night");
		if (w == 272) mc.setScreen(new net.minecraft.client.gui.screen.ingame.SurvivalInventoryScreen(mc.player));
		if (w == 290) shot(mc, "75-cosmetics-inventory");
		// Gardırop: market, denenen kozmetik, sonra oyunda çıkarılıp yeniden takma (dünyadaki karakterde hemen görünmeli).
		if (w == 300) mc.setScreen(HostScreen189.of(new com.patron.pclient.gui.WardrobeScreen(null)));
		if (w == 370) shot(mc, "76-wardrobe");
		if (w == 372) for (com.patron.pclient.cosmetics.Wardrobe.Entry e : com.patron.pclient.cosmetics.Wardrobe.worn()) com.patron.pclient.cosmetics.Wardrobe.takeOff(e.id);
		if (w == 390) shot(mc, "77-wardrobe-off");
		if (w == 392) {
			mc.setScreen(null);
			game.setCameraView("back");
		}
		if (w == 404) shot(mc, "78-live-off");
		if (w == 406) for (com.patron.pclient.cosmetics.Wardrobe.Entry e : com.patron.pclient.cosmetics.Wardrobe.entries()) com.patron.pclient.cosmetics.Wardrobe.wear(e.id);
		if (w == 418) shot(mc, "79-live-on");
		// Emote'lar: arkadan ve önden dans, havada takla, selam, çark ve market.
		if (w == 420) for (com.patron.pclient.cosmetics.Wardrobe.Entry e : com.patron.pclient.cosmetics.Wardrobe.emotes()) if (e.id.equals("victory-dance")) com.patron.pclient.cosmetics.Emotes.play(e);
		if (w == 438) shot(mc, "80-emote-dance-back");
		if (w == 440) game.setCameraView("front");
		if (w == 449) shot(mc, "81-emote-dance-front");
		if (w == 451) for (com.patron.pclient.cosmetics.Wardrobe.Entry e : com.patron.pclient.cosmetics.Wardrobe.emotes()) if (e.id.equals("backflip")) com.patron.pclient.cosmetics.Emotes.play(e);
		if (w == 464) shot(mc, "82-emote-flip");
		if (w == 498) for (com.patron.pclient.cosmetics.Wardrobe.Entry e : com.patron.pclient.cosmetics.Wardrobe.emotes()) if (e.id.equals("friendly-wave")) com.patron.pclient.cosmetics.Emotes.play(e);
		if (w == 512) shot(mc, "83-emote-wave");
		if (w == 568) shot(mc, "84-emote-over");
		if (w == 570) mc.setScreen(HostScreen189.of(new com.patron.pclient.gui.EmoteWheelScreen()));
		if (w == 598) shot(mc, "85-emote-wheel");
		if (w == 600) mc.setScreen(HostScreen189.of(com.patron.pclient.gui.WardrobeScreen.emotes()));
		if (w == 633) shot(mc, "86-emote-market");
		// Pet: dururken arkadan, yürürken, koşarken, birinci kişide ve gardıropta.
		if (w == 635) {
			mc.setScreen(null);
			game.setCameraView("back");
			mc.player.sendChatMessage("/time set 6000");
			for (com.patron.pclient.cosmetics.Wardrobe.Entry e : com.patron.pclient.cosmetics.Wardrobe.entries()) if (e.id.equals("ember-fox")) com.patron.pclient.cosmetics.Wardrobe.wear(e.id);
		}
		if (w == 685) shot(mc, "87-pet-idle");
		if (w == 687 || w == 721) net.minecraft.client.option.KeyBinding.setKeyPressed(mc.options.forwardKey.getCode(), w == 687);
		if (w == 703 || w == 721) net.minecraft.client.option.KeyBinding.setKeyPressed(mc.options.sprintKey.getCode(), w == 703);
		if (w == 701) shot(mc, "88-pet-walk");
		if (w == 719) shot(mc, "89-pet-run");
		if (w == 731) {
			game.setCameraView("first");
			mc.player.increaseTransforms(760, -200);
		}
		if (w == 747) shot(mc, "90-pet-first-person");
		if (w == 749) mc.setScreen(HostScreen189.of(new com.patron.pclient.gui.WardrobeScreen(null)));
		if (w == 799) shot(mc, "91-pet-wardrobe");
		if (w == 805) mc.scheduleStop();
	}

	private static void inWorld(MinecraftClient mc) {
		worldTick++;
		if (System.getProperty("pclient.site") != null) {
			cosmetics(mc, worldTick);
			return;
		}
		if (worldTick == 120) {
			mc.setScreen(null);
		}
		if (worldTick == 160) shot(mc, "20-hud");
		if (worldTick == 170) mc.setScreen(new net.minecraft.client.gui.screen.GameMenuScreen());
		if (worldTick == 195) shot(mc, "21-pause-ingame");
		if (worldTick == 200) {
			mc.setScreen(null);
			allModules(true);
			mc.player.sendChatMessage("/scoreboard objectives add pclient dummy PClient");
			mc.player.sendChatMessage("/scoreboard objectives setdisplay sidebar pclient");
			mc.player.sendChatMessage("/scoreboard players set test pclient 7");
			mc.player.sendChatMessage("PClient devshot");
			mc.player.sendChatMessage("PClient devshot");
		}
		if (worldTick == 260) shot(mc, "22-all-modules");
		if (worldTick == 265) {
			allModules(false);
			// Ortak ayar eşitlemesi: oyunun kaydı options.txt'ye çevrilmeli.
			mc.options.save();
		}
		// Dünyadayken HUD düzenleyicisi: önizleme gerçek eşyaları çizer (menüdeki çekim çizmez).
		if (worldTick == 270) mc.setScreen(HostScreen189.of(new HudEditorScreen(null)));
		if (worldTick == 290) shot(mc, "23-hud-editor-ingame");
		if (worldTick == 295) {
			PClientLegacy.LOG.info("devshot bitti");
			mc.scheduleStop();
		}
	}

	/** Tüm modülleri açıp (geliştirme aşamasındakiler hariç) çökme olmadan çizildiklerini görür; sonra eski hale döner. */
	private static final java.util.Map<String, Boolean> BEFORE = new java.util.HashMap<>();

	private static void allModules(boolean on) {
		for (com.patron.pclient.module.Module m : ModuleManager.all()) {
			if (m instanceof com.patron.pclient.modules.SoonModule) continue;
			if (on) {
				BEFORE.put(m.id, m.isEnabled());
				m.setEnabled(true);
			} else if (BEFORE.containsKey(m.id)) m.setEnabled(BEFORE.get(m.id));
		}
	}
}
