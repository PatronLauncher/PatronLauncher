package com.patron.pclient.cosmetics;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.patron.pclient.bridge.Bridge;
import com.patron.pclient.bridge.Support;
import com.patron.pclient.modules.CosmeticsModule;
import com.patron.pclient.platform.Async;
import com.patron.pclient.platform.Http;
import com.patron.pclient.platform.Platform;
import com.patron.pclient.platform.Texture;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
import javax.imageio.ImageIO;

/**
 * Oyuncuların takılı kozmetikleri. Kozmetikler yalnızca PatronLauncher hesabına bağlıdır: hesabıyla giriş yapmış oyuncunun
 * launcher'ı, hesabın şu an hangi karakterle oynadığını siteye bildirir ve oyuncunun kendi kozmetiklerini getirir. Diğer
 * oyuncular siteye topluca sorulur (UUID'ler ve sunucunun özeti gider); bunun için hesap gerekmez. Modeller ve dokular bir kez indirilip oyun klasöründe saklanır. Çizim her sürümde aynı veriyi kullanır: sürüm katmanı
 * yalnızca {@link #draw} çağrısının verdiği dörtgenleri çizer. Bütün genel yöntemler ana iş parçacığında çağrılır.
 */
public final class Cosmetics {
	/** Sürüm katmanı: gövde parçasına bağlı dörtgenleri çizer. Köşe başına 8 sayı: x, y, z (blok), u, v, normal. */
	public interface Sink {
		/** part: head, body, rightArm, leftArm, rightLeg, leftLeg ya da root (oyuncunun kendisi; parça dönüşü uygulanmaz). glow: ışıktan bağımsız, tam parlak çizilir. */
		void mesh(String part, Texture texture, float[] vertices, boolean glow);
	}

	/** Dizideki bir köşenin uzunluğu. */
	public static final int STRIDE = CosmeticPack.STRIDE;

	/** Değişiklikleri canlı bağlantı duyurur; yenileme yalnızca kaçan bir olay içindir. Bağlantı yokken daha sık sorulur. */
	private static final long LIVE_REFRESH_MS = 300_000, REFRESH_MS = 90_000, RETRY_MS = 30_000, FORGET_MS = 300_000;
	/** Yeni görülen oyuncu kendini siteye henüz bildirmemiş olabilir: kozmetiği çıkmazsa ilk birkaç sefer erken sorulur. */
	private static final long SOON_MS = 20_000;
	private static final int SOON_TRIES = 3;
	/** Bildirim aralığı; site 10 dakika yenilenmeyen bildirimi düşürür. */
	private static final long REPORT_MS = 240_000;
	/** Soru hakkı: kalabalıkta sürekli yeni oyuncu görünse de saatte en çok 180 kez sorulur, ilk onu beklemeden. */
	private static final int ASKS = 10;
	private static final long ASK_EVERY_MS = 20_000;
	private static final int BATCH = 50, MAX_BYTES = 4 * 1024 * 1024;
	private static final float BLEND_SECONDS = 0.2f;
	private static final String FILES = "/api/cosmetics/file/";
	private static final Pattern FILE = Pattern.compile("[0-9a-f]{32}\\.(json|png)");

	/** Bir kozmetiğin yüklenen dosyaları; hazır olana kadar çizilmez. */
	static final class Item {
		final String slot;
		CosmeticPack pack;
		Texture texture, emissive;
		private List<CosmeticPack.Mesh> still;

		Item(String slot) { this.slot = slot; }

		boolean aura() { return slot.equals("aura"); }

		boolean ready() { return texture != null && (pack != null || slot.equals("cape")); }
	}

	static final class Wearer {
		List<Item> items = Collections.emptyList();
		long seen, askAt;
		int empty;
		/** Sırası öne alınmaz: kozmetiği yakında çıkabilir diye beklenir. */
		boolean soon;
		CosmeticPack.State from = CosmeticPack.State.IDLE, state = CosmeticPack.State.IDLE;
		double since;
		/** Petinin dünyadaki hali; peti yoksa null. */
		Pets.Follower pet;
	}

	private static final Map<UUID, Wearer> WEARERS = new HashMap<>();
	/** Yüklenen kozmetikler, dosya adlarına göre (adres içeriğin özeti olduğundan hiç eskimez). */
	static final Map<String, Item> ITEMS = new HashMap<>();
	private static boolean asking;
	private static int asks = ASKS;
	private static long askEarned;
	/** clear() her çağrıldığında artar: önceden yola çıkmış bir yanıt yeni kayda yazılmaz. */
	private static int generation;

	/** Oyuncunun kendi kozmetikleri (launcher'daki PatronLauncher oturumundan). */
	private static List<Item> own = Collections.emptyList();
	/** Bulunulan sunucunun adresi (kendi dünyasında boş) ve özetleri; özetler hazır olana kadar null. */
	private static String address, server;
	private static String reported;
	private static long reportAt, othersAt;
	private static boolean reporting;
	/** Kendi kozmetikleri değişti: sıradaki bildirim beklenmeden gönderilir. */
	private static boolean stale;

	private Cosmetics() {}

	/** Sitenin adresi; geliştirmede -Dpclient.site ile yerel sunucuya yönlendirilir. Boşsa kozmetik sorulmaz. */
	static String site() {
		String dev = System.getProperty("pclient.site");
		return dev != null ? dev : Support.website().replaceAll("/+$", "");
	}

	/** Oyuncunun kaydı; kozmetikleri gösterilmeyecekse null. Çağrılması oyuncuyu görünür sayar. */
	static Wearer wearer(UUID id) {
		if (id == null) return null;
		boolean self = id.equals(Platform.game().characterUuid());
		// Microsoft hesapları sürüm 4, yerel hesaplar sürüm 3 kimlik taşır; diğerleri sunucu karakterleridir.
		if (!self && id.version() != 4 && id.version() != 3) return null;
		long now = System.currentTimeMillis();
		if (!self) othersAt = now;
		if (!CosmeticsModule.shows(self)) return null;
		Wearer w = WEARERS.get(id);
		if (w == null) WEARERS.put(id, w = new Wearer());
		w.seen = now;
		if (self) w.items = own;
		return w;
	}

	/** Oyuncunun kozmetik pelerini; yoksa null (Minecraft'ın kendi pelerini kalır). */
	public static Texture cape(UUID id) {
		Wearer w = wearer(id);
		if (w != null) for (Item i : w.items) if (i.slot.equals("cape") && i.ready()) return i.texture;
		return null;
	}

	/**
	 * Oyuncunun üstündeki modelli kozmetikleri verir (peti {@link Pets} çizer). elytra: elytra giyiyor (kanat ve sırt kozmetiği çizilmez).
	 * dx, dz: son tikteki yatay yer değiştirme.
	 */
	public static void draw(UUID id, boolean elytra, boolean gliding, boolean sneaking, boolean sprinting, double dx, double dz, Sink sink) {
		Wearer w = wearer(id);
		if (w == null || w.items.isEmpty()) return;
		double now = Platform.devShots() ? 0.75 : System.nanoTime() / 1e9;
		CosmeticPack.State state = state(gliding, sneaking, sprinting, dx, dz);
		if (state != w.state) {
			w.from = w.state;
			w.state = state;
			w.since = now;
		}
		float blend = Platform.devShots() ? 1 : (float) Math.min(1, (now - w.since) / BLEND_SECONDS);
		for (Item i : w.items) {
			if (i.pack == null || !i.ready() || i.slot.equals("pet") || i.aura() && !CosmeticsModule.showsAuras() || elytra && (i.slot.equals("wings") || i.slot.equals("back"))) continue;
			List<CosmeticPack.Mesh> meshes = i.still;
			if (meshes == null) meshes = i.pack.mesh(w.from, state, blend, now);
			if (!i.pack.animated()) i.still = meshes;
			for (CosmeticPack.Mesh m : meshes) {
				// Aura ışıktır: bütünüyle parlak çizilir.
				sink.mesh(m.part.id, i.texture, i.aura() ? CosmeticPack.bright(m.vertices, false) : m.vertices, i.aura());
				if (i.emissive != null) sink.mesh(m.part.id, i.emissive, CosmeticPack.bright(m.vertices, true), true);
			}
		}
	}

	static CosmeticPack.State state(boolean gliding, boolean sneaking, boolean sprinting, double dx, double dz) {
		if (gliding) return CosmeticPack.State.FLY;
		if (sneaking) return CosmeticPack.State.SNEAK;
		boolean moving = dx * dx + dz * dz > 1e-4;
		return !moving ? CosmeticPack.State.IDLE : sprinting ? CosmeticPack.State.SPRINT : CosmeticPack.State.WALK;
	}

	/** Saniyede bir (modül tikinden): kendini bildirir, görünen oyuncuları sorar, uzun süredir görünmeyenleri unutur. */
	public static void sync() {
		long now = System.currentTimeMillis();
		WEARERS.values().removeIf(w -> now - w.seen > FORGET_MS);
		final String site = site();
		final UUID self = Platform.game().characterUuid();
		if (self == null || site.isEmpty() || !locate()) return;
		report(site, self, now);
		ask(site, self, now);
		// Görünürde kimse yokken canlı bağlantı açık tutulmaz.
		Emotes.listen(site, now - othersAt < FORGET_MS ? server : "");
	}

	/** Sunucu değiştiyse özetlerini arka planda hazırlar; hazırsa true. Aynı adı orada başkası kullanabildiği için oyuncular unutulur. */
	private static boolean locate() {
		String current = Platform.game().isLocalServer() ? null : Platform.game().currentServer();
		final String now = current == null ? "" : current;
		if (now.equals(address)) return server != null;
		address = now;
		server = null;
		forgetOthers();
		Async.io(() -> ServerKey.of(now)).whenComplete((key, error) -> Platform.game().execute(() -> {
			if (now.equals(address)) server = key == null ? "" : key;
		}));
		return false;
	}

	/**
	 * Hesabın bu karakterle oynadığını launcher üzerinden siteye bildirir; yanıt oyuncunun kendi kozmetikleridir. Kendi
	 * dünyasında yalnızsa karakter bildirilmez. Launcher'da PatronLauncher oturumu yoksa oyuncunun kozmetiği olmaz.
	 */
	private static void report(final String site, UUID self, long now) {
		boolean alone = server.isEmpty() && now - othersAt > FORGET_MS;
		final String state = alone ? "" : plain(self) + " " + server;
		if (reporting || !stale && state.equals(reported) && now < reportAt) return;
		reporting = true;
		stale = false;
		final int started = generation;
		JsonObject body = new JsonObject(), request = new JsonObject();
		if (!alone) body.addProperty("uuid", plain(self));
		body.addProperty("at", server);
		request.addProperty("method", "POST");
		request.addProperty("path", "/api/cosmetics/wear");
		request.add("body", body);
		Bridge.post("/v1/social/api", request, 15_000).thenApply(r -> objects(r.getAsJsonObject().get("items"))).whenComplete((worn, error) -> Platform.game().execute(() -> {
			if (started != generation) return;
			reporting = false;
			reported = state;
			reportAt = System.currentTimeMillis() + (error == null ? REPORT_MS : RETRY_MS);
			if (error != null) {
				// Launcher ya da site o an yanıt vermezse son bilinen kozmetikler kalır.
				if ("NOT_SIGNED_IN".equals(Bridge.message(error))) own = Collections.emptyList();
				return;
			}
			// Gardıroptan yapılan değişiklik siteye yazılmadan gelen yanıt eski olabilir.
			if (!Wardrobe.busy()) own = items(site, worn);
		}));
	}

	/** Gardırop: oyuncunun takılı kozmetikleri hemen değişir (siteye Wardrobe yazar). */
	static void wearOwn(List<JsonObject> worn) { own = items(site(), worn); }

	/** Kendi kozmetikleri değişti: bir saniye içinde siteden yenilenir, böylece başkaları da yeni hali görür. */
	static void refreshOwn() { stale = true; }

	/** Oynayan bir arkadaşın görünümü değişti ya da olay kaçmış olabilir: görünen oyuncular hemen yeniden sorulur. */
	public static void refreshOthers() {
		for (Wearer w : WEARERS.values()) w.askAt = 0;
	}

	/** Bu sunucudaki bir oyuncunun görünümü değişti (canlı bağlantıdan). */
	static void refresh(UUID id) {
		Wearer w = WEARERS.get(id);
		if (w != null) w.askAt = 0;
	}

	/** Sırası gelen görünen oyuncuları topluca sorar; yakında sırası gelecekler de aynı istekle gider. */
	private static void ask(final String site, UUID self, long now) {
		if (asking) return;
		final boolean live = Emotes.connected();
		final List<UUID> ids = new ArrayList<>();
		for (long until : new long[] { now, now + (live ? LIVE_REFRESH_MS : REFRESH_MS) / 2 }) {
			for (Map.Entry<UUID, Wearer> e : WEARERS.entrySet()) {
				Wearer w = e.getValue();
				// Artık görünmeyen oyuncu yeniden sorulmaz.
				boolean due = until == now ? w.askAt <= now : w.askAt > now && w.askAt <= until && !w.soon;
				if (due && ids.size() < BATCH && !e.getKey().equals(self) && now - w.seen < 5_000) ids.add(e.getKey());
			}
			if (ids.isEmpty()) return;
		}
		int earned = (int) Math.min(ASKS, (now - askEarned) / ASK_EVERY_MS);
		if (earned > 0) {
			asks = Math.min(ASKS, asks + earned);
			askEarned = now;
		}
		if (asks == 0) return;
		asks--;
		asking = true;
		final int started = generation;
		final String at = server;
		for (UUID id : ids) WEARERS.get(id).askAt = now + RETRY_MS;
		Async.io(() -> worn(site, ids, at)).whenComplete((found, error) -> Platform.game().execute(() -> {
			if (started != generation) return;
			asking = false;
			// Ağ hatasında son bilinen kozmetikler kalır, kısa süre sonra yeniden sorulur.
			if (found == null) return;
			for (UUID id : ids) {
				Wearer w = WEARERS.get(id);
				if (w == null) continue;
				w.items = found.containsKey(id) ? items(site, found.get(id)) : Collections.<Item>emptyList();
				w.soon = !live && w.items.isEmpty() && ++w.empty <= SOON_TRIES;
				w.askAt = System.currentTimeMillis() + (w.soon ? SOON_MS : live ? LIVE_REFRESH_MS : REFRESH_MS);
			}
		}));
	}

	private static List<Item> items(String site, List<JsonObject> worn) {
		List<Item> out = new ArrayList<>();
		for (JsonObject o : worn) {
			Item i = item(site, o);
			if (i != null) out.add(i);
		}
		return out;
	}

	/** Bütün oyuncuları unutur (modül kapanınca). Yüklenen dosyalar kalır. */
	public static void clear() {
		forgetOthers();
		reported = address = server = null;
		own = Collections.emptyList();
		asks = ASKS;
	}

	private static void forgetOthers() {
		WEARERS.clear();
		generation++;
		asking = reporting = false;
		othersAt = 0;
		Emotes.clear();
	}

	/** Bulunulan sunucunun özetleri; kendi dünyasında boş, hazır değilken null. */
	static String server() { return server; }

	static String plain(UUID id) { return id.toString().replace("-", ""); }

	/** Siteye sorar: oyuncu başına takılı kozmetikler. Ağ hatasında IOException. */
	private static Map<UUID, List<JsonObject>> worn(String site, List<UUID> ids, String at) throws IOException {
		List<String> sorted = new ArrayList<>();
		for (UUID id : ids) sorted.add(plain(id));
		Collections.sort(sorted);
		StringBuilder list = new StringBuilder();
		for (String s : sorted) list.append(list.length() == 0 ? "" : ",").append(s);
		Http.Response r = Http.get(site + "/api/cosmetics/players?uuids=" + list + "&at=" + at, null, 8_000);
		if (r.status != 200) throw new IOException("kozmetik sorgusu: " + r.status);
		Map<UUID, List<JsonObject>> out = new HashMap<>();
		JsonObject players = new JsonParser().parse(r.body).getAsJsonObject().getAsJsonObject("players");
		for (UUID id : ids) {
			JsonElement worn = players.get(plain(id));
			if (worn != null) out.put(id, objects(worn));
		}
		return out;
	}

	static List<JsonObject> objects(JsonElement array) {
		List<JsonObject> out = new ArrayList<>();
		for (JsonElement e : array.getAsJsonArray()) out.add(e.getAsJsonObject());
		return out;
	}

	private static String text(JsonObject o, String key) {
		JsonElement e = o.get(key);
		return e == null || !e.isJsonPrimitive() ? null : e.getAsString();
	}

	/** Kozmetiği bir kez yükler; bilgileri eksikse null. Yüklenemeyen kozmetik çizilmez, diğerlerini etkilemez. */
	private static Item item(final String site, JsonObject o) {
		String slot = text(o, "slot"), texture = text(o, "texture");
		final String pack = text(o, "pack"), emissive = text(o, "emissive");
		if (slot == null || texture == null || texture.isEmpty()) return null;
		final String key = slot + " " + pack + " " + texture + " " + emissive;
		Item known = ITEMS.get(key);
		if (known != null) return known;
		final Item item = new Item(slot);
		ITEMS.put(key, item);
		Async.io(() -> new Object[] {
			pack == null ? null : new CosmeticPack(new JsonParser().parse(new String(file(site, pack), StandardCharsets.UTF_8)).getAsJsonObject()),
			image(file(site, texture)),
			emissive == null ? null : image(file(site, emissive)),
		}).whenComplete((loaded, error) -> Platform.game().execute(() -> {
			if (loaded == null) {
				Platform.log().warn("Kozmetik yüklenemedi", error);
				// Sonraki sorguda yeniden denenir.
				ITEMS.remove(key);
				return;
			}
			item.pack = (CosmeticPack) loaded[0];
			if (loaded[2] != null) item.emissive = Platform.textures().dynamic("cosmetic-glow:" + key, loaded[2], false);
			item.texture = Platform.textures().dynamic("cosmetic:" + key, loaded[1], false);
		}));
		return item;
	}

	private static Object image(byte[] png) throws IOException {
		BufferedImage image = ImageIO.read(new ByteArrayInputStream(png));
		if (image == null || image.getWidth() > 1024 || image.getHeight() > 1024) throw new IOException("doku okunamadı");
		return Platform.textures().prepare(image);
	}

	/** Dosyayı önbellekten okur, yoksa indirir. Dosya adı içeriğin SHA-256 özetidir: bozuk dosya kullanılmaz. */
	static byte[] file(String site, String path) throws IOException {
		String name = path.startsWith(FILES) ? path.substring(FILES.length()) : "";
		if (!FILE.matcher(name).matches()) throw new IOException("beklenmeyen kozmetik adresi");
		Path cached = Platform.game().gameDir().resolve("pclient").resolve("cosmetics").resolve(name);
		if (Files.isRegularFile(cached)) {
			byte[] bytes = Files.readAllBytes(cached);
			if (matches(name, bytes)) return bytes;
		}
		HttpURLConnection c = (HttpURLConnection) new URL(site + path).openConnection();
		c.setConnectTimeout(5_000);
		c.setReadTimeout(10_000);
		byte[] bytes;
		try (InputStream in = c.getInputStream()) {
			bytes = Http.readUpTo(in, MAX_BYTES);
		} finally {
			c.disconnect();
		}
		if (!matches(name, bytes)) throw new IOException("kozmetik dosyası bozuk: " + name);
		Files.createDirectories(cached.getParent());
		Path part = Files.createTempFile(cached.getParent(), "dl", ".part");
		Files.write(part, bytes);
		Files.move(part, cached, StandardCopyOption.REPLACE_EXISTING);
		return bytes;
	}

	private static boolean matches(String name, byte[] bytes) {
		try {
			byte[] hash = MessageDigest.getInstance("SHA-256").digest(bytes);
			StringBuilder hex = new StringBuilder();
			for (int i = 0; i < 16; i++) hex.append(String.format("%02x", hash[i]));
			return name.startsWith(hex.toString());
		} catch (GeneralSecurityException e) {
			return false;
		}
	}
}
