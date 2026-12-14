package com.patron.pclient.bridge;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.util.Base64;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Oyun içi müzik durumu. Launcher, bilgisayarda çalan oynatıcıyı (Spotify, YouTube Music, Deezer…)
 * Windows medya oturumundan okur; hesap bağlamak gerekmez. Tek bir sorgu sürer; müzik ekranı ve
 * HUD aynı durumu okur.
 */
public final class Media {
	public static final class Track {
		private final String title;
		private final String artists;
		private final String image;
		private final long durationMs;
		private final long progressMs;
		private final boolean playing;
		private final boolean shuffle;
		private final String device;
		private final int volume;
		private final long receivedAt;

		public Track(String title, String artists, String image, long durationMs, long progressMs, boolean playing, boolean shuffle, String device, int volume, long receivedAt) {
			this.title = title;
			this.artists = artists;
			this.image = image;
			this.durationMs = durationMs;
			this.progressMs = progressMs;
			this.playing = playing;
			this.shuffle = shuffle;
			this.device = device;
			this.volume = volume;
			this.receivedAt = receivedAt;
		}

		public String title() { return title; }

		public String artists() { return artists; }

		public String image() { return image; }

		public long durationMs() { return durationMs; }

		public long progressMs() { return progressMs; }

		public boolean playing() { return playing; }

		public boolean shuffle() { return shuffle; }

		public String device() { return device; }

		public int volume() { return volume; }

		public long receivedAt() { return receivedAt; }

		@Override public boolean equals(Object o) {
			if (this == o) return true;
			if (!(o instanceof Track)) return false;
			Track other = (Track) o;
			return java.util.Objects.equals(title, other.title) && java.util.Objects.equals(artists, other.artists) && java.util.Objects.equals(image, other.image) && java.util.Objects.equals(durationMs, other.durationMs) && java.util.Objects.equals(progressMs, other.progressMs) && java.util.Objects.equals(playing, other.playing) && java.util.Objects.equals(shuffle, other.shuffle) && java.util.Objects.equals(device, other.device) && java.util.Objects.equals(volume, other.volume) && java.util.Objects.equals(receivedAt, other.receivedAt);
		}

		@Override public int hashCode() { return java.util.Objects.hash(title, artists, image, durationMs, progressMs, playing, shuffle, device, volume, receivedAt); }

		@Override public String toString() { return "Track[" + "title=" + title + ", " + "artists=" + artists + ", " + "image=" + image + ", " + "durationMs=" + durationMs + ", " + "progressMs=" + progressMs + ", " + "playing=" + playing + ", " + "shuffle=" + shuffle + ", " + "device=" + device + ", " + "volume=" + volume + ", " + "receivedAt=" + receivedAt + "]"; }

		/** İki sorgu arasında ilerleme çubuğu akıcı kalsın diye tahmini konum. */
		public long position() {
			long p = progressMs + (playing ? System.currentTimeMillis() - receivedAt : 0);
			return durationMs > 0 ? Math.min(p, durationMs) : p;
		}
	
	}

	private static final AtomicBoolean POLLING = new AtomicBoolean();
	private static volatile boolean reachable = true, known;
	private static volatile String error;
	private static volatile Track track;
	private static volatile long lastPoll;

	private Media() {}

	public static boolean reachable() { return reachable; }

	/** İlk yanıt geldi mi. */
	public static boolean known() { return known; }

	public static String error() { return error; }

	public static Track track() { return track; }

	private static String text(JsonObject o, String key) {
		JsonElement e = o.get(key);
		return e == null || e.isJsonNull() ? "" : e.getAsString();
	}

	private static long number(JsonObject o, String key) {
		JsonElement e = o.get(key);
		return e == null || e.isJsonNull() ? 0 : e.getAsLong();
	}

	private static Track parse(JsonElement json) {
		if (json == null || !json.isJsonObject()) return null;
		JsonObject o = json.getAsJsonObject();
		JsonElement volume = o.get("volume");
		return new Track(text(o, "title"), text(o, "artists"), text(o, "image"), number(o, "duration_ms"), number(o, "progress_ms"),
			o.get("is_playing").getAsBoolean(), o.get("shuffle").getAsBoolean(), text(o, "device"),
			volume == null || volume.isJsonNull() ? -1 : volume.getAsInt(), System.currentTimeMillis());
	}

	/** Oynatıcı bir düğmeyi bu süre içinde uygulamazsa onun bildirdiği durum geçerli olur. */
	private static final long CONFIRM_MS = 8000;
	/** Onay beklenirken durum bu sıklıkta sorulur. */
	private static final long CONFIRM_POLL_MS = 300;

	/** Basılan düğmenin beklenen sonucu; oynatıcı aynısını bildirene kadar ekranda bu gösterilir. */
	private static final class Expect {
		final long value, at;

		Expect(long value) {
			this.value = value;
			this.at = System.currentTimeMillis();
		}

		boolean over() { return System.currentTimeMillis() - at > CONFIRM_MS; }
	}

	private static final Object LOCK = new Object();
	/** Onay bekleyen sonuçlar (LOCK altında); "track": sonraki/önceki şarkı bekleniyor. */
	private static final java.util.Map<String, Expect> EXPECTED = new java.util.HashMap<>();
	private static volatile boolean confirming;
	/** Son düğmeden önce başlamış sorgunun yanıtı eskidir: sayaç değiştiyse atılır. */
	private static int generation;

	/**
	 * Gelen durumu ekrana uygular. Windows oynatıcının yeni durumunu biraz geç bildirir; o arada gelen eski değer
	 * düğmeyi geri çevirmesin diye beklenen değer korunur.
	 */
	private static void accept(Track t) {
		Track old = track;
		if (t == null || old == null || !t.title.equals(old.title)) {
			// Şarkı değişti ya da kapandı: eski şarkının konumu artık beklenmez.
			EXPECTED.remove("seek");
			EXPECTED.remove("track");
		}
		EXPECTED.values().removeIf(Expect::over);
		if (t != null) {
			boolean playing = t.playing, shuffle = t.shuffle;
			long position = t.progressMs;
			int volume = t.volume;
			Expect e = EXPECTED.get("playing");
			if (e != null && (e.value == 1) == playing) EXPECTED.remove("playing");
			else if (e != null) {
				playing = e.value == 1;
				if (old != null) position = old.position();
			}
			e = EXPECTED.get("seek");
			if (e != null) {
				long wanted = e.value + (playing ? System.currentTimeMillis() - e.at : 0);
				if (Math.abs(t.progressMs - wanted) < 1500) EXPECTED.remove("seek");
				else position = wanted;
			}
			e = EXPECTED.get("shuffle");
			if (e != null && (e.value == 1) == shuffle) EXPECTED.remove("shuffle");
			else if (e != null) shuffle = e.value == 1;
			e = EXPECTED.get("volume");
			if (e != null && Math.abs(e.value - volume) <= 1) EXPECTED.remove("volume");
			else if (e != null) volume = (int) e.value;
			t = new Track(t.title, t.artists, t.image, t.durationMs, position, playing, shuffle, t.device, volume, t.receivedAt);
		}
		confirming = !EXPECTED.isEmpty();
		track = t;
	}

	private static void fail(Throwable t) {
		String message = Bridge.message(t);
		if (message == null) reachable = false;
		else error = message;
		known = true;
		POLLING.set(false);
	}

	/** Çağrı sıklığından bağımsız olarak en fazla intervalMs'de bir sorgular. */
	public static void poll(long intervalMs) {
		long now = System.currentTimeMillis();
		if (now - lastPoll < (confirming ? Math.min(CONFIRM_POLL_MS, intervalMs) : intervalMs) || !POLLING.compareAndSet(false, true)) return;
		lastPoll = now;
		final int asked;
		synchronized (LOCK) {
			asked = generation;
		}
		Bridge.get("/v1/media/now").thenAccept(json -> {
			Track found = parse(json);
			synchronized (LOCK) {
				if (asked == generation) accept(found);
				else lastPoll = 0;
			}
			reachable = true;
			known = true;
			error = null;
			POLLING.set(false);
		}).exceptionally(t -> {
			fail(t);
			return null;
		});
	}

	/** Kapak resmi (PNG). Şarkı o arada değiştiyse hata verir; bir sonraki şarkıda yeni anahtar gelir. */
	public static byte[] cover(String key) throws IOException {
		JsonObject body = new JsonObject();
		body.addProperty("key", key);
		JsonElement png = Bridge.post("/v1/media/cover", body, 15_000).join().getAsJsonObject().get("png");
		if (png == null || png.isJsonNull()) throw new IOException("Kapak resmi yok.");
		return Base64.getDecoder().decode(png.getAsString());
	}

	public static void control(String action, Long value) {
		JsonObject body = new JsonObject();
		body.addProperty("action", action);
		if (value != null) body.addProperty("value", value);
		// Düğme anında tepki versin; oynatıcı onaylayana kadar bu durum korunur (accept).
		final String expected = "play".equals(action) || "pause".equals(action) ? "playing"
			: "next".equals(action) || "previous".equals(action) ? "track" : action;
		synchronized (LOCK) {
			generation++;
			EXPECTED.put(expected, new Expect("playing".equals(expected) ? ("play".equals(action) ? 1 : 0) : value == null ? 0 : value));
			confirming = true;
			show(action, value);
		}
		error = null;
		Bridge.post("/v1/media/control", body, 15_000).thenRun(() -> {
			synchronized (LOCK) {
				// İşlem sürerken başlamış sorgu da eskidir.
				generation++;
				lastPoll = 0;
			}
		}).exceptionally(e -> {
			synchronized (LOCK) {
				// Oynatıcı kabul etmedi: gerçek durum hemen sorulup gösterilir.
				EXPECTED.remove(expected);
				confirming = !EXPECTED.isEmpty();
				lastPoll = 0;
			}
			String message = Bridge.message(e);
			if (message == null) reachable = false;
			else error = message;
			return null;
		});
	}

	private static void show(String action, Long value) {
		Track t = track;
		if (t != null) {
			long now = System.currentTimeMillis();
			switch (action) {
				case "play": track = new Track(t.title, t.artists, t.image, t.durationMs, t.position(), true, t.shuffle, t.device, t.volume, now); break;
				case "pause": track = new Track(t.title, t.artists, t.image, t.durationMs, t.position(), false, t.shuffle, t.device, t.volume, now); break;
				case "shuffle": track = new Track(t.title, t.artists, t.image, t.durationMs, t.position(), t.playing, value != null && value == 1, t.device, t.volume, now); break;
				case "volume": track = new Track(t.title, t.artists, t.image, t.durationMs, t.position(), t.playing, t.shuffle, t.device, value == null ? t.volume : value.intValue(), now); break;
				case "seek": track = new Track(t.title, t.artists, t.image, t.durationMs, value == null ? t.position() : value, t.playing, t.shuffle, t.device, t.volume, now); break;
				default: track = t; break;
			}
		}
	}

	public static String time(long ms) {
		long s = Math.max(0, ms) / 1000;
		return s / 60 + ":" + String.format("%02d", s % 60);
	}
}
