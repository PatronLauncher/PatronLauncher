package com.patron.pclient.cosmetics;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.patron.pclient.module.Module;
import com.patron.pclient.module.ModuleManager;
import com.patron.pclient.modules.CosmeticsModule;
import com.patron.pclient.platform.FakeGame;
import com.patron.pclient.platform.FakeTextures;
import com.patron.pclient.platform.Platform;
import com.patron.pclient.platform.PlayerView;
import com.patron.pclient.platform.RecordingGfx;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.lang.reflect.Proxy;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Emote hesabı, oynatma kuralları, siteye bildirim ve canlı bağlantı. */
class EmotesTest {
	private static final UUID SELF = UUID.fromString("11111111-1111-4111-8111-111111111111");
	private static final UUID OTHER = UUID.fromString("22222222-2222-4222-8222-222222222222");
	private static final ConcurrentLinkedQueue<Runnable> mainThread = new ConcurrentLinkedQueue<>();
	private TestSite site;
	private FakeGame game;
	private CosmeticsModule module;
	private String camera = "first";
	private volatile boolean walking;

	@BeforeEach
	void start() throws IOException {
		game = new FakeGame() {
			@Override public void execute(Runnable task) { mainThread.add(task); }

			@Override public String cameraView() { return camera; }

			@Override public void setCameraView(String view) { camera = view; }

			@Override public boolean keyDown(String key) { return walking && key.equals("forward"); }
		};
		game.character = SELF;
		// Ayakta duran, eğilmeyen, hasar almayan oyuncu.
		game.player = (PlayerView) Proxy.newProxyInstance(EmotesTest.class.getClassLoader(), new Class<?>[] { PlayerView.class },
			(proxy, method, args) -> method.getReturnType() == boolean.class ? (Object) false : method.getReturnType() == int.class ? (Object) 0 : null);
		game.server = "8.8.8.8";
		Platform.init(game, null, new FakeTextures(), RecordingGfx.FONTS, Paths.get("build", "test-config"));
		ModuleManager.init(Arrays.<Module>asList(new CosmeticsModule()));
		module = ModuleManager.get(CosmeticsModule.class);
		module.setEnabled(true);
		module.others.set(true);
		module.emotes.set(true);
		Cosmetics.clear();
		Wardrobe.reset();
		mainThread.clear();
		site = new TestSite();
		System.setProperty("pclient.site", site.url);
	}

	@AfterEach
	void stop() {
		Cosmetics.clear();
		Wardrobe.reset();
		System.clearProperty("pclient.site");
		site.close();
	}

	private static void await(BooleanSupplier done) {
		for (int i = 0; i < 250 && !done.getAsBoolean(); i++) {
			for (Runnable r; (r = mainThread.poll()) != null; ) r.run();
			sleep(20);
		}
		assertTrue(done.getAsBoolean(), "süre doldu");
	}

	private static void sleep(long ms) {
		try {
			Thread.sleep(ms);
		} catch (InterruptedException e) {
			throw new IllegalStateException(e);
		}
	}

	private static JsonObject pack(String name) throws IOException {
		try (InputStream in = EmotesTest.class.getResourceAsStream("/cosmetics/" + name + ".json")) {
			return new JsonParser().parse(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
		}
	}

	/** Oyunun bekleme duruşu: parçalar merkezlerinde, dönüş yok. */
	private static float[] rest() {
		float[] v = new float[Emote.VALUES];
		for (CosmeticPack.Part p : CosmeticPack.Part.values()) if (p != CosmeticPack.Part.ROOT) {
			v[p.ordinal() * 6] = p.x;
			v[p.ordinal() * 6 + 1] = p.y;
		}
		return v;
	}

	private static float value(float[] v, CosmeticPack.Part part, int k) { return v[part.ordinal() * 6 + k]; }

	// --- Hesap ---

	@Test
	void aWaveRaisesOneArmAndLeavesTheLegs() throws IOException {
		Emote wave = new Emote(pack("friendly-wave"));
		float[] v = rest();
		// Baş oyunda sağa bakıyor, bacaklar yürüyor.
		v[CosmeticPack.Part.RIGHT_LEG.ordinal() * 6 + 3] = 0.7f;
		wave.apply(v, 0.4, 1);
		assertEquals(148, Math.toDegrees(value(v, CosmeticPack.Part.RIGHT_ARM, 5)), 4);
		assertEquals(0.7f, value(v, CosmeticPack.Part.RIGHT_LEG, 3), 1e-6);
		float[] still = rest();
		wave.apply(still, 0.4, 0);
		assertArrayEquals(rest(), still, 1e-4f, "ağırlık 0 iken oyunun duruşu kalır");
		float[] end = rest();
		wave.apply(end, 99, 1);
		assertArrayEquals(rest(), end, 0.02f, "bitince başlangıç duruşundadır");
	}

	@Test
	void aBackflipTurnsThePlayerAroundTheWaist() throws IOException {
		Emote flip = new Emote(pack("backflip"));
		assertFalse(flip.loop);
		float[] v = rest();
		flip.apply(v, 0.65, 1);
		// Havada baş aşağı: baş ayaklardan aşağıdadır (y aşağı doğru artar).
		assertTrue(value(v, CosmeticPack.Part.HEAD, 1) > value(v, CosmeticPack.Part.RIGHT_LEG, 1));
		float[] end = rest();
		flip.apply(end, flip.length, 0.5f);
		assertArrayEquals(rest(), end, 0.02f, "tam tur geri sarılmaz");
	}

	@Test
	void onlyTheSharedRigIsAnEmote() throws IOException {
		JsonObject wings = pack("phoenix-wings");
		assertThrows(IllegalArgumentException.class, () -> new Emote(wings));
	}

	// --- Oynatma ---

	private Wardrobe.Entry owned(String id) {
		site.wardrobe.put("emote", false);
		site.wardrobe.put("dance", false);
		Wardrobe.refreshOwned();
		await(() -> Wardrobe.emotes().size() == 2);
		Cosmetics.sync();
		await(() -> Cosmetics.server() != null);
		for (Wardrobe.Entry e : Wardrobe.emotes()) if (e.id.equals(id)) return e;
		throw new IllegalStateException(id);
	}

	@Test
	void playingIsAnnouncedAndStopsWhenThePlayerWalks() {
		Wardrobe.Entry dance = owned("dance");
		Emotes.play(dance);
		await(() -> Emotes.playing(SELF));
		assertEquals("front", camera);
		String self = SELF.toString().replace("-", "");
		await(() -> site.emotes.equals(Arrays.asList("dance " + self)));
		sleep(300);
		Emotes.tick();
		assertTrue(Emotes.playing(SELF));
		assertTrue(Emotes.pose(SELF, false, rest()));
		assertEquals(1, site.emotes.size(), "duran oyuncunun emote'u sürer");
		camera = "first";
		assertFalse(Emotes.pose(SELF, false, rest()), "birinci kişide el oynamaz");
		camera = "front";
		walking = true;
		Emotes.tick();
		assertEquals("first", camera);
		await(() -> site.emotes.equals(Arrays.asList("dance " + self, "stop " + self)));
		sleep(250);
		Emotes.tick();
		assertFalse(Emotes.any());
	}

	@Test
	void emotesAreNotWorn() {
		Wardrobe.Entry wave = owned("emote");
		Wardrobe.wear(wave.id);
		assertFalse(Wardrobe.wears(wave.id));
		assertTrue(site.changes.isEmpty());
	}

	@Test
	void withEmotesOffNothingPlays() throws IOException {
		Wardrobe.Entry wave = owned("emote");
		module.emotes.set(false);
		Emotes.play(wave);
		Emotes.receive(event(OTHER, site.file("dance.json")));
		sleep(200);
		for (Runnable r; (r = mainThread.poll()) != null; ) r.run();
		assertFalse(Emotes.any());
		assertTrue(site.emotes.isEmpty());
	}

	private static String event(UUID id, String pack) {
		return "{\"type\":\"emote\",\"uuid\":\"" + id.toString().replace("-", "") + "\",\"pack\":" + (pack == null ? "null" : '"' + pack + '"') + "}";
	}

	@Test
	void othersAreSeenUntilTheyStopOrMove() throws IOException {
		Emotes.receive(event(OTHER, site.file("dance.json")));
		await(() -> Emotes.playing(OTHER));
		assertFalse(Emotes.pose(SELF, false, rest()));
		Emotes.receive(event(OTHER, null));
		sleep(250);
		assertFalse(Emotes.playing(OTHER));
		Emotes.receive(event(OTHER, site.file("dance.json")));
		await(() -> Emotes.playing(OTHER));
		sleep(650);
		Emotes.pose(OTHER, true, rest());
		sleep(250);
		assertFalse(Emotes.playing(OTHER), "yürüyen oyuncunun emote'u durur");
		// Anlaşılmayan ve kendine ait olaylar yok sayılır.
		Emotes.receive("{}");
		Emotes.receive("[1]");
		Emotes.receive(event(SELF, site.file("dance.json")));
		sleep(150);
		for (Runnable r; (r = mainThread.poll()) != null; ) r.run();
		assertFalse(Emotes.playing(SELF));
	}

	// --- Canlı bağlantı ---

	private static byte[] frame(int first, String text) {
		byte[] data = text.getBytes(StandardCharsets.UTF_8), out;
		int head = data.length < 126 ? 2 : 4;
		out = new byte[head + data.length];
		out[0] = (byte) first;
		out[1] = (byte) (head == 2 ? data.length : 126);
		if (head == 4) {
			out[2] = (byte) (data.length >> 8);
			out[3] = (byte) data.length;
		}
		System.arraycopy(data, 0, out, head, data.length);
		return out;
	}

	@Test
	void theLiveSocketSpeaksWebSocket() throws Exception {
		assertEquals("s3pPLMBiTxaQ9kYGzzhZRbK+xOo=", LiveSocket.expected("dGhlIHNhbXBsZSBub25jZQ=="));
		final List<String> got = new CopyOnWriteArrayList<>(), seen = new CopyOnWriteArrayList<>();
		final StringBuilder big = new StringBuilder();
		for (int i = 0; i < 300; i++) big.append('é');
		try (ServerSocket server = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))) {
			Thread t = new Thread(() -> {
				try (Socket s = server.accept()) {
					BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.ISO_8859_1));
					String key = null;
					for (String l; !(l = in.readLine()).isEmpty(); ) {
						seen.add(l);
						if (l.startsWith("Sec-WebSocket-Key: ")) key = l.substring(19);
					}
					OutputStream out = s.getOutputStream();
					out.write(("HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nsec-websocket-accept: " + LiveSocket.expected(key) + "\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
					out.write(frame(0x81, "bir"));
					out.write(frame(0x01, "iki "));
					out.write(frame(0x89, "p"));
					out.write(frame(0x80, "parça"));
					out.write(frame(0x81, big.toString()));
					out.flush();
					// Ping'in yanıtı maskeli pong'dur.
					int a = in.read(), b = in.read(), m0 = in.read();
					in.read();
					in.read();
					in.read();
					seen.add((a & 15) + " " + (b & 128) + " " + (char) (in.read() ^ m0));
					out.write(frame(0x88, ""));
					out.flush();
				} catch (IOException e) {
					seen.add(e.toString());
				}
			});
			t.start();
			LiveSocket live = new LiveSocket(URI.create("http://127.0.0.1:" + server.getLocalPort() + "/live?at=ab"), got::add);
			live.run();
			t.join(5000);
			assertTrue(live.opened());
		}
		assertEquals(Arrays.asList("bir", "iki parça", big.toString()), got);
		assertEquals("GET /live?at=ab HTTP/1.1", seen.get(0));
		assertEquals("10 128 p", seen.get(seen.size() - 1));
	}

	@Test
	void aRefusedSocketFails() {
		LiveSocket live = new LiveSocket(URI.create(site.url + "/none"), t -> {});
		assertThrows(IOException.class, live::run);
		assertFalse(live.opened());
	}
}
