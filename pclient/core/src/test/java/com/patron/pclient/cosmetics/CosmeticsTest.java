package com.patron.pclient.cosmetics;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.patron.pclient.module.Module;
import com.patron.pclient.module.ModuleManager;
import com.patron.pclient.modules.CosmeticsModule;
import com.patron.pclient.platform.FakeGame;
import com.patron.pclient.platform.FakeTextures;
import com.patron.pclient.platform.Platform;
import com.patron.pclient.platform.RecordingGfx;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Sahte siteyle uçtan uca: sorma, indirme, önbellek, çizim kuralları. */
class CosmeticsTest {
	private static final UUID SELF = UUID.fromString("11111111-1111-4111-8111-111111111111");
	private static final UUID OTHER = UUID.fromString("22222222-2222-4222-8222-222222222222");
	/** Oyunun ana iş parçacığı: işler await içinde, testin kendi iş parçacığında yürür. */
	private static final ConcurrentLinkedQueue<Runnable> mainThread = new ConcurrentLinkedQueue<>();
	private TestSite site;
	private FakeGame game;
	private CosmeticsModule module;

	@BeforeEach
	void start() throws IOException {
		game = new FakeGame() {
			@Override public void execute(Runnable task) { mainThread.add(task); }
		};
		game.character = SELF;
		Platform.init(game, null, new FakeTextures(), RecordingGfx.FONTS, Paths.get("build", "test-config"));
		Path cache = game.gameDir().resolve("pclient").resolve("cosmetics");
		if (Files.isDirectory(cache)) try (Stream<Path> s = Files.walk(cache)) {
			s.sorted(Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
		}
		// Modül kaydı JVM başına bir kez kurulur: sonraki testler ilk kayıtlı modülü kullanır.
		ModuleManager.init(Arrays.<Module>asList(new CosmeticsModule()));
		module = ModuleManager.get(CosmeticsModule.class);
		module.setEnabled(true);
		module.others.set(true);
		Cosmetics.clear();
		mainThread.clear();
		site = new TestSite();
		System.setProperty("pclient.site", site.url);
	}

	@AfterEach
	void stop() {
		System.clearProperty("pclient.site");
		site.close();
	}

	private static List<String> drawn(UUID id, boolean elytra) {
		List<String> out = new ArrayList<>();
		Cosmetics.draw(id, elytra, false, false, false, 0, 0, (part, texture, v, glow) -> out.add(part + (glow ? "*" : "")));
		return out;
	}

	/** Oyunun tiklerini taklit eder: koşul sağlanana kadar ana iş parçacığının işleri ve sorgular yürür. */
	private static void await(java.util.function.BooleanSupplier done) {
		for (int i = 0; i < 200 && !done.getAsBoolean(); i++) {
			for (Runnable r; (r = mainThread.poll()) != null; ) r.run();
			Cosmetics.sync();
			try {
				Thread.sleep(20);
			} catch (InterruptedException e) {
				throw new IllegalStateException(e);
			}
		}
		assertTrue(done.getAsBoolean(), "süre doldu");
	}

	private static String plain(UUID id) { return id.toString().replace("-", ""); }

	@Test
	void ownCosmeticsComeFromThePatronLauncherAccount() {
		site.wearOwn("cape", "wings", "hat");
		assertTrue(drawn(SELF, false).isEmpty());
		assertNull(Cosmetics.cape(SELF));
		await(() -> drawn(SELF, false).size() == 3 && Cosmetics.cape(SELF) != null);
		assertEquals(Arrays.asList("body", "head", "head*"), drawn(SELF, false));
		assertEquals(Arrays.asList("head", "head*"), drawn(SELF, true), "elytra giyince kanat çizilmez");
		assertEquals(64, Cosmetics.cape(SELF).width());
		assertTrue(site.asked.isEmpty(), "oyuncunun kendisi açık uçtan sorulmaz");
		assertEquals("/api/cosmetics/wear", site.report.get("path").getAsString());
		assertNull(site.report.getAsJsonObject("body").get("uuid"), "kendi dünyasında yalnızken karakter bildirilmez");
	}

	@Test
	void theCharacterIsReportedWhereOthersCanSeeIt() {
		game.server = "8.8.8.8";
		// Çevrimdışı sunucu hesabınkinden farklı, addan türetilen bir kimlik verir.
		game.character = UUID.nameUUIDFromBytes("OfflinePlayer:Ali".getBytes(StandardCharsets.UTF_8));
		await(() -> site.report != null);
		assertEquals(plain(game.character), site.report.getAsJsonObject("body").get("uuid").getAsString());
		assertEquals(ServerKey.of("8.8.8.8:25565"), site.report.getAsJsonObject("body").get("at").getAsString());
		// Yerel ağa açılmış dünyada başka oyuncu görününce bildirilir.
		game.server = null;
		site.report = null;
		await(() -> site.report != null);
		assertNull(site.report.getAsJsonObject("body").get("uuid"));
		await(() -> { drawn(OTHER, false); return site.report.getAsJsonObject("body").has("uuid"); });
	}

	@Test
	void withoutAPatronLauncherAccountOthersAreStillSeen() {
		site.signedIn = false;
		site.wearOwn("hat");
		site.wear(SELF, "hat");
		site.wear(OTHER, "wings");
		game.server = "8.8.8.8";
		await(() -> drawn(OTHER, false).size() == 1 && site.report != null);
		assertTrue(drawn(SELF, false).isEmpty(), "hesap yoksa kendi kozmetiği olmaz");
		assertEquals(Arrays.asList(plain(OTHER)), site.asked, "bilinen oyuncu hemen yeniden sorulmaz");
		assertEquals(ServerKey.of("8.8.8.8"), site.at);
		drawn(new UUID(0x2000, 1), false);
		game.server = "8.8.4.4";
		Cosmetics.sync();
		assertTrue(drawn(OTHER, false).isEmpty(), "başka sunucuda aynı kimlik başkası olabilir");
	}

	@Test
	void signingOutTakesOwnCosmeticsOff() {
		site.wearOwn("hat");
		await(() -> drawn(SELF, false).size() == 2);
		site.signedIn = false;
		game.server = "8.8.8.8";
		await(() -> drawn(SELF, false).isEmpty());
	}

	@Test
	void othersCanBeHiddenAndTheModuleSwitchedOff() {
		module.others.set(false);
		site.wearOwn("hat");
		site.wear(OTHER, "hat");
		await(() -> { drawn(OTHER, false); return drawn(SELF, false).size() == 2; });
		assertTrue(site.asked.isEmpty());
		module.setEnabled(false);
		assertTrue(drawn(SELF, false).isEmpty());
	}

	@Test
	void aChangedLookIsAskedAtOnceWhenTheSiteTells() {
		site.wear(OTHER, "wings");
		await(() -> drawn(OTHER, false).equals(Arrays.asList("body")));
		site.wear(OTHER, "hat");
		Emotes.receive("{\"type\":\"look\",\"uuid\":\"" + plain(OTHER) + "\"}");
		await(() -> drawn(OTHER, false).equals(Arrays.asList("head", "head*")));
	}

	@Test
	void aCrowdDoesNotFloodTheSite() {
		int before = site.asks;
		for (int i = 0; i < 40; i++) {
			int seen = i;
			// Her turda kalabalığa yeni bir oyuncu katılır; öncekiler de görünmeye devam eder.
			for (int k = 0; k <= seen; k++) drawn(new UUID(0x4000L, 0x8000000000000000L | k), false);
			long until = System.currentTimeMillis() + 15;
			while (System.currentTimeMillis() < until) for (Runnable r; (r = mainThread.poll()) != null; ) r.run();
			Cosmetics.sync();
		}
		int asked = site.asks - before;
		assertTrue(asked > 1 && asked <= 11, "istek sayısı: " + asked);
	}

	@Test
	void aurasStayAroundThePlayerShineAndCanBeHidden() {
		site.wear(OTHER, "aura", "hat");
		await(() -> drawn(OTHER, false).size() == 3);
		assertEquals(Arrays.asList("root*", "head", "head*"), drawn(OTHER, false));
		module.auras.set(false);
		assertEquals(Arrays.asList("head", "head*"), drawn(OTHER, false));
		module.auras.set(true);
	}

	@Test
	void petsWalkInTheWorldInsteadOfThePlayersLayerAndCanBeHidden() {
		site.wear(OTHER, "pet", "hat");
		await(() -> drawn(OTHER, false).size() == 2 && pet(OTHER) > 0);
		assertEquals(Arrays.asList("head", "head*"), drawn(OTHER, false), "pet oyuncunun katmanında çizilmez");
		module.pets.set(false);
		assertEquals(0, pet(OTHER));
		module.pets.set(true);
		module.others.set(false);
		assertEquals(0, pet(OTHER));
	}

	private static int pet(UUID id) {
		int[] meshes = new int[1];
		Pets.draw(id, 0, 64, 0, 0, false, (x, y, z, fluid) -> y < 64 && !fluid ? y + 1 : Double.NaN, (x, y, z, texture, v, glow) -> meshes[0]++);
		return meshes[0];
	}

	@Test
	void serversAreComparedWithoutTheirAddress() {
		assertEquals(ServerKey.of("1.1.1.1"), ServerKey.of(" 1.1.1.1:25565 "));
		assertEquals(16, ServerKey.of("1.1.1.1").length());
		assertNotEquals(ServerKey.of("1.1.1.1"), ServerKey.of("1.1.1.1:25566"));
		for (String own : new String[] { null, "", "localhost", "192.168.1.5:5000", "10.0.0.2", "127.0.0.1", "[::1]:25565" }) assertEquals("", ServerKey.of(own), own);
		assertEquals(16, ServerKey.of("no-such-host.invalid").length());
	}

	@Test
	void damagedAndForeignFilesAreRefused() throws IOException {
		String path = site.file("hat.json");
		byte[] good = Cosmetics.file(site.url, path);
		Path cached = Platform.game().gameDir().resolve("pclient").resolve("cosmetics").resolve(path.substring(path.lastIndexOf('/') + 1));
		Files.write(cached, new byte[] { 1, 2, 3 });
		assertArrayEquals(good, Cosmetics.file(site.url, path), "bozuk önbellek yeniden indirilir");
		assertThrows(IOException.class, () -> Cosmetics.file(site.url, "/api/cosmetics/file/../../x.json"));
		assertThrows(IOException.class, () -> Cosmetics.file(site.url, "https://example.com/a.png"));
		site.damage = true;
		Files.delete(cached);
		assertThrows(IOException.class, () -> Cosmetics.file(site.url, path));
	}

	@Test
	void theStateFollowsMovement() {
		assertEquals(CosmeticPack.State.IDLE, Cosmetics.state(false, false, true, 0, 0));
		assertEquals(CosmeticPack.State.WALK, Cosmetics.state(false, false, false, 0.1, 0));
		assertEquals(CosmeticPack.State.SPRINT, Cosmetics.state(false, false, true, 0, 0.2));
		assertEquals(CosmeticPack.State.SNEAK, Cosmetics.state(false, true, false, 0.05, 0));
		assertEquals(CosmeticPack.State.FLY, Cosmetics.state(true, true, true, 1, 0));
	}
}
