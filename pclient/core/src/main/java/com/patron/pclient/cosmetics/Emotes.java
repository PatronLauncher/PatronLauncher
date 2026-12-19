package com.patron.pclient.cosmetics;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.patron.pclient.bridge.Bridge;
import com.patron.pclient.modules.CosmeticsModule;
import com.patron.pclient.platform.Async;
import com.patron.pclient.platform.Game;
import com.patron.pclient.platform.Platform;
import com.patron.pclient.platform.PlayerView;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Oynayan emote'lar. Oyuncunun kendi emote'u hemen başlar ve launcher üzerinden siteye bildirilir; site onu aynı sunucudaki
 * PClient oyuncularına canlı iletir (bunu almak için hesap gerekmez). Sürüm katmanı her oyuncunun duruşunu {@link #pose}
 * ile değiştirir. Genel yöntemler ana iş parçacığında çağrılır.
 */
public final class Emotes {
	private static final double BLEND = 0.2;
	/** Emote başladıktan sonra bu kadar saniye hareket onu durdurmaz: emote'a basarken duran oyuncu biraz daha kayar. */
	private static final double GRACE = 0.6, OWN_GRACE = 0.25;
	private static final long RETRY_MS = 5_000, MAX_RETRY_MS = 300_000;
	/** Oyuncunun kendi emote'unu durduran tuşlar. */
	private static final String[] MOVES = { "forward", "left", "back", "right", "jump", "attack", "use" };

	private static final class Playing {
		final Emote emote;
		final double start;
		/** Durmaya başladığı an. */
		double stop;

		Playing(Emote emote, double start) {
			this.emote = emote;
			this.start = start;
			stop = emote.loop ? Double.MAX_VALUE : start + emote.length;
		}

		float weight(double now) {
			double f = Math.max(0, Math.min(1, Math.min((now - start) / BLEND, 1 - (now - stop) / BLEND)));
			return (float) (f * f * (3 - 2 * f));
		}

		boolean over(double now) { return now >= stop + BLEND; }
	}

	private static final Map<UUID, Playing> PLAYING = new HashMap<>();
	/** Yüklenen emote'lar, dosya adresine göre. */
	private static final Map<String, Emote> LOADED = new HashMap<>();
	/** Karakter başına artar: geç yüklenen bir emote, ondan sonra gelen durdurmayı ya da yenisini ezmez. */
	private static final Map<UUID, Integer> TURNS = new HashMap<>();
	/** Kendi emote'u oynarken öne alınan kameranın eski görünümü; değiştirilmediyse null. */
	private static String camera;
	private static CompletableFuture<?> queue = CompletableFuture.completedFuture(null);

	private static LiveSocket live;
	private static String liveAt;
	private static long retryAt, retryMs = RETRY_MS;
	/** Bağlantı açıldı ve o ana kadar kaçmış olabilecek değişiklikler soruldu. */
	private static boolean caughtUp;

	private Emotes() {}

	private static double now() { return System.nanoTime() / 1e9; }

	// --- Çizim ---

	/** Hiç emote oynamıyorsa sürüm katmanı hiçbir şey yapmadan çıkar. */
	public static boolean any() { return !PLAYING.isEmpty(); }

	/** Oyuncunun emote'u görünüyor mu (pelerin katmanının gövdeye uyması için). */
	public static boolean playing(UUID id) {
		Playing p = PLAYING.get(id);
		return p != null && !p.over(now()) && CosmeticsModule.showsEmotes(id.equals(Platform.game().characterUuid()));
	}

	/**
	 * Oyunun duruşunu oynayan emote'unkine çevirir; oynamıyorsa false döner ve v değişmez. v: {@link Emote#VALUES} sayı.
	 * busy: oyuncu yürüyor, vuruyor, eğiliyor ya da hasar alıyor; emote durur.
	 */
	public static boolean pose(UUID id, boolean busy, float[] v) {
		Playing p = PLAYING.get(id);
		if (p == null) return false;
		double now = now();
		boolean self = id.equals(Platform.game().characterUuid());
		if (busy && now - p.start > GRACE && now < p.stop) {
			if (self) stop();
			else p.stop = now;
		}
		// Birinci kişide eldeki kol da bu modelden çizilir.
		if (p.over(now) || !CosmeticsModule.showsEmotes(self) || self && Platform.game().cameraView().equals("first")) return false;
		p.emote.apply(v, now - p.start, p.weight(now));
		return true;
	}

	// --- Oyuncunun kendisi ---

	/** Sahip olunan emote'u oynatır; oynayan varsa onun yerine geçer. */
	public static void play(final Wardrobe.Entry e) {
		final UUID self = Platform.game().characterUuid();
		final String pack = e.pack();
		if (self == null || pack == null || !CosmeticsModule.showsEmotes(true)) return;
		load(self, pack, emote -> {
			PLAYING.put(self, new Playing(emote, now()));
			Game game = Platform.game();
			if (camera == null && CosmeticsModule.emoteCamera() && game.cameraView().equals("first")) {
				camera = "first";
				game.setCameraView("front");
			}
			send(self, e.id);
		});
	}

	/** Kendi emote'unu durdurur. */
	public static void stop() {
		UUID self = Platform.game().characterUuid();
		Playing p = self == null ? null : PLAYING.get(self);
		if (p == null || now() >= p.stop) return;
		p.stop = now();
		send(self, null);
		restoreCamera();
	}

	private static void restoreCamera() {
		// Oyuncu bu arada görünümü kendisi değiştirdiyse dokunulmaz.
		if (camera != null && Platform.game().cameraView().equals("front")) Platform.game().setCameraView(camera);
		camera = null;
	}

	/** Her oyun tikinde: hareket eden oyuncunun emote'u durur, bitenler silinir. */
	public static void tick() {
		if (PLAYING.isEmpty()) return;
		double now = now();
		Game game = Platform.game();
		UUID self = game.characterUuid();
		Playing own = self == null ? null : PLAYING.get(self);
		if (own != null && now < own.stop && now - own.start > OWN_GRACE && moving(game)) stop();
		// Tekrarlanmayan emote kendiliğinden bitti.
		if (camera != null && (own == null || now >= own.stop)) restoreCamera();
		PLAYING.values().removeIf(p -> p.over(now));
	}

	private static boolean moving(Game game) {
		PlayerView p = game.player();
		if (p == null || p.sneaking() || p.dead() || p.hurtTime() > 0) return true;
		if (game.screenOpen()) return false;
		for (String key : MOVES) if (game.keyDown(key)) return true;
		return false;
	}

	/** Siteye bildirir; kendi dünyasında kimseye iletilmez. Başlatma ve durdurma yapıldıkları sırayla gider. */
	private static void send(UUID self, String id) {
		String at = Cosmetics.server();
		if (at == null || at.isEmpty()) return;
		JsonObject body = new JsonObject();
		final JsonObject request = new JsonObject();
		body.addProperty("id", id);
		body.addProperty("uuid", Cosmetics.plain(self));
		body.addProperty("at", at);
		request.addProperty("method", "POST");
		request.addProperty("path", "/api/cosmetics/emote");
		request.add("body", body);
		queue = queue.handle((r, t) -> null).thenCompose(x -> Bridge.post("/v1/social/api", request, 8_000));
	}

	// --- Dosyalar ---

	private static void load(final UUID id, final String pack, final java.util.function.Consumer<Emote> ready) {
		final int turn = TURNS.merge(id, 1, Integer::sum);
		Emote known = LOADED.get(pack);
		if (known != null) {
			ready.accept(known);
			return;
		}
		final String site = Cosmetics.site();
		Async.io(() -> new Emote(new JsonParser().parse(new String(Cosmetics.file(site, pack), StandardCharsets.UTF_8)).getAsJsonObject()))
			.whenComplete((emote, failure) -> Platform.game().execute(() -> {
				if (emote == null) {
					Platform.log().warn("Emote yüklenemedi", failure);
					return;
				}
				LOADED.put(pack, emote);
				Integer last = TURNS.get(id);
				if (last != null && last == turn) ready.accept(emote);
			}));
	}

	// --- Diğer oyuncular ---

	/** Sitenin canlı olayı: {type: "emote", uuid, pack | null} ya da görünümü değişen oyuncu {type: "look", uuid}. */
	static void receive(String text) {
		try {
			JsonObject o = new JsonParser().parse(text).getAsJsonObject();
			String type = o.has("type") ? o.get("type").getAsString() : "";
			if (!type.equals("emote") && !type.equals("look")) return;
			String hex = o.get("uuid").getAsString();
			JsonElement file = o.get("pack");
			if (!hex.matches("[0-9a-f]{32}")) return;
			final UUID id = new UUID(Long.parseUnsignedLong(hex.substring(0, 16), 16), Long.parseUnsignedLong(hex.substring(16), 16));
			if (type.equals("look")) {
				Cosmetics.refresh(id);
				return;
			}
			final String pack = file == null || file.isJsonNull() ? null : file.getAsString();
			// Kendi emote'u bu oyunda zaten oynuyor.
			if (id.equals(Platform.game().characterUuid()) || !CosmeticsModule.showsEmotes(false)) return;
			if (pack != null) {
				// Dosya inene kadar geçen süre sayılır: herkes aynı anı görür.
				final double start = now();
				load(id, pack, emote -> PLAYING.put(id, new Playing(emote, start)));
				return;
			}
			TURNS.merge(id, 1, Integer::sum);
			Playing p = PLAYING.get(id);
			if (p != null) p.stop = Math.min(p.stop, now());
		} catch (RuntimeException e) {
			Platform.log().warn("Emote olayı okunamadı", e);
		}
	}

	/** Canlı bağlantı açık: başkalarının değişiklikleri kendiliğinden gelir. */
	static boolean connected() { return live != null && live.opened(); }

	/** Saniyede bir: sunucunun canlı bağlantısını açar, değişince yeniler. at boşsa (kendi dünyası, görünen oyuncu yok) kapatır. */
	static void listen(String site, String at) {
		String wanted = site.isEmpty() || at.isEmpty() || !CosmeticsModule.shows(false) ? null : at;
		if (wanted == null ? liveAt != null : !wanted.equals(liveAt)) {
			disconnect();
			liveAt = wanted;
			retryAt = 0;
			retryMs = RETRY_MS;
		}
		if (wanted == null) return;
		final LiveSocket current = live;
		if (current != null) {
			if (current.opened() && !caughtUp) {
				caughtUp = true;
				Cosmetics.refreshOthers();
			}
			Async.io().execute(current::keepAlive);
			return;
		}
		if (System.currentTimeMillis() < retryAt) return;
		caughtUp = false;
		final LiveSocket next = live = new LiveSocket(URI.create(site + "/api/cosmetics/live?at=" + wanted), text -> Platform.game().execute(() -> receive(text)));
		Async.io(() -> {
			next.run();
			return null;
		}).whenComplete((r, failure) -> Platform.game().execute(() -> {
			if (live != next) return;
			live = null;
			if (next.opened()) retryMs = RETRY_MS;
			retryAt = System.currentTimeMillis() + retryMs;
			retryMs = Math.min(MAX_RETRY_MS, retryMs * 2);
		}));
	}

	private static void disconnect() {
		final LiveSocket old = live;
		live = null;
		liveAt = null;
		if (old != null) Async.io().execute(old::close);
	}

	/** Sunucu değişti ya da modül kapandı: oynayan her şey durur. */
	static void clear() {
		PLAYING.clear();
		TURNS.clear();
		if (camera != null) restoreCamera();
		disconnect();
	}
}
