package com.patron.pclient.cosmetics;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.patron.pclient.bridge.Bridge;
import com.patron.pclient.platform.Async;
import com.patron.pclient.platform.Http;
import com.patron.pclient.platform.Platform;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

/**
 * Oyun içi market ve gardırop: sitenin kataloğu ile PatronLauncher hesabının kozmetikleri. Takma ve çıkarma önce oyunda
 * uygulanır, sonra siteye yazılır; site reddederse gerçek durum geri yüklenir. Site ya da ekip bir şey değiştirince canlı
 * bağlantıdan gelen olayla {@link #changed} çağrılır. Genel yöntemler ana iş parçacığında çağrılır.
 */
public final class Wardrobe {
	public static final class Entry {
		public final String id, slot, rarity, name, description;
		/** free: oyuncu kendisi alır, sale: satılacak, grant: yalnızca ekip verir. */
		public final String acquire;
		public final boolean animated, glows, isNew;
		/** En çok takılanlar sırası; hiç takılmamışsa en sonda. */
		public final int popular;
		final JsonObject json;

		Entry(JsonObject o) {
			json = o;
			id = text(o, "id", "");
			slot = text(o, "slot", "");
			rarity = text(o, "rarity", "common");
			name = text(o, "name", id);
			description = text(o, "description", "");
			acquire = text(o, "acquire", "grant");
			animated = flag(o, "animated");
			glows = slot.equals("aura") || text(o, "emissive", null) != null;
			isNew = flag(o, "isNew");
			JsonElement p = o.get("popular");
			popular = p == null || p.isJsonNull() ? Integer.MAX_VALUE : p.getAsInt();
		}

		/** Takılmaz: sahip olununca emote çarkında çıkar. */
		public boolean emote() { return slot.equals("emote"); }

		String pack() { return text(json, "pack", null); }

		/** Kartta ve vitrinde kullanılan dosyalar değişince değişir. */
		public String version() { return id + text(json, "pack", "") + text(json, "texture", "") + text(json, "emissive", ""); }
	}

	private static final class Owned {
		boolean equipped;
		Entry entry;
	}

	/** Dress yüklenene kadar ya da yüklenemediğinde yerinde duran kayıt. */
	private static final class Loading {
		Dress dress;
		long retryAt;
		boolean running;
	}

	private static final long RETRY_MS = 15_000;

	private static List<Entry> catalog = Collections.emptyList();
	private static Map<String, Owned> owned = new LinkedHashMap<>();
	private static final Map<String, Loading> DRESSES = new HashMap<>();
	private static boolean catalogLoading, catalogFailed, catalogKnown, ownedKnown, signedOut, unreachable, used;
	private static String language;
	/** Siteye yazılmayı bekleyen değişiklikler: bitene kadar gelen yanıtlar ekrandaki durumu geri almaz. */
	private static int pending;
	private static CompletableFuture<?> queue = CompletableFuture.completedFuture(null);
	private static String claiming, error;
	private static int loads;

	private Wardrobe() {}

	// --- Durum ---

	/** Marketin bütün ürünleri ve oyuncuda olup katalogdan kalkmış olanlar. */
	public static List<Entry> entries() {
		List<Entry> out = new ArrayList<>(catalog);
		for (Map.Entry<String, Owned> o : owned.entrySet()) if (find(o.getKey()) == null) out.add(o.getValue().entry);
		return out;
	}

	private static Entry find(String id) {
		for (Entry e : catalog) if (e.id.equals(id)) return e;
		return null;
	}

	public static boolean owns(String id) { return owned.containsKey(id); }

	public static boolean wears(String id) { return owned.containsKey(id) && owned.get(id).equipped; }

	public static int ownedCount() { return owned.size(); }

	/** Sahip olunan emote'lar, katalogdaki sırayla: oyundaki çarkta çıkarlar. */
	public static List<Entry> emotes() {
		List<Entry> out = new ArrayList<>();
		for (Entry e : entries()) if (e.emote() && owns(e.id)) out.add(e);
		return out;
	}

	/** Takılı olanlar. */
	public static List<Entry> worn() {
		List<Entry> out = new ArrayList<>();
		for (Map.Entry<String, Owned> o : owned.entrySet()) if (o.getValue().equipped) out.add(o.getValue().entry);
		return out;
	}

	public static boolean loading() { return !catalogKnown && catalogLoading; }

	/** Katalog hiç gelmediyse ve son deneme başarısızsa true. */
	public static boolean failed() { return !catalogKnown && catalogFailed; }

	/** Launcher'da PatronLauncher hesabına giriş yok. */
	public static boolean signedOut() { return signedOut; }

	/** Launcher açık değil ya da siteye ulaşamıyor: oyuncunun kozmetikleri bilinmiyor. */
	public static boolean unreachable() { return unreachable && !ownedKnown; }

	public static boolean ready() { return ownedKnown; }

	/** Alınmakta olan ücretsiz kozmetik. */
	public static boolean claiming(String id) { return id.equals(claiming); }

	/** Son işlem başarısızsa çeviri anahtarı; okununca silinir. */
	public static String takeError() {
		String e = error;
		error = null;
		return e;
	}

	/** Siteye yazılmamış bir değişiklik var mı. */
	static boolean busy() { return pending > 0; }

	// --- Yükleme ---

	/** Ekran açılınca: kataloğu ve oyuncunun kozmetiklerini yeniler; eldekiler o sırada görünür kalır. */
	public static void refresh() {
		used = true;
		catalog();
		loadOwned();
	}

	/** Emote çarkı açılınca: yalnızca oyuncunun kozmetikleri yenilenir; katalog bir kez alınır. */
	public static void refreshOwned() {
		used = true;
		if (!catalogKnown) catalog();
		loadOwned();
	}

	private static String lang() {
		String code = Platform.game().languageCode();
		return code == null || code.length() < 2 ? "en" : code.substring(0, 2).toLowerCase(java.util.Locale.ROOT);
	}

	private static void catalog() {
		final String site = Cosmetics.site(), lang = lang();
		if (catalogLoading || site.isEmpty()) {
			catalogFailed |= site.isEmpty();
			return;
		}
		catalogLoading = true;
		Async.io(() -> {
			Http.Response r = Http.get(site + "/api/cosmetics/catalog?lang=" + lang, null, 10_000);
			if (r.status != 200) throw new IOException("katalog: " + r.status);
			List<Entry> out = new ArrayList<>();
			for (JsonObject o : Cosmetics.objects(new JsonParser().parse(r.body).getAsJsonObject().get("items"))) out.add(new Entry(o));
			return out;
		}).whenComplete((list, failure) -> Platform.game().execute(() -> {
			catalogLoading = false;
			catalogFailed = list == null;
			if (list == null) return;
			catalogKnown = true;
			catalog = list;
			language = lang;
		}));
	}

	/** Oyunun dili değiştiyse adlar yeniden alınır. */
	public static void checkLanguage() {
		if (language != null && !language.equals(lang())) refresh();
	}

	private static void loadOwned() {
		final int turn = ++loads;
		send("GET", null).whenComplete((list, failure) -> Platform.game().execute(() -> {
			// Bu arada başlayan değişiklik ya da daha yeni bir istek varsa bu yanıt eskidir.
			if (turn == loads && pending == 0) receive(list, failure);
		}));
	}

	private static CompletableFuture<List<JsonObject>> send(String method, JsonObject body) {
		JsonObject request = new JsonObject();
		request.addProperty("method", method);
		request.addProperty("path", "/api/cosmetics/me?lang=" + lang());
		if (body != null) request.add("body", body);
		return Bridge.post("/v1/social/api", request, 15_000).thenApply(r -> Cosmetics.objects(r.getAsJsonObject().get("owned")));
	}

	private static void receive(List<JsonObject> list, Throwable failure) {
		if (list == null) {
			signedOut = "NOT_SIGNED_IN".equals(Bridge.message(failure));
			unreachable = !signedOut;
			if (signedOut) {
				ownedKnown = false;
				owned = new LinkedHashMap<>();
			}
			return;
		}
		signedOut = unreachable = false;
		ownedKnown = true;
		Map<String, Owned> next = new LinkedHashMap<>();
		for (JsonObject o : list) {
			Owned own = new Owned();
			own.entry = new Entry(o);
			own.equipped = flag(o, "equipped");
			next.put(own.entry.id, own);
		}
		owned = next;
		wearNow();
	}

	/** Takılı olanları oyundaki karaktere hemen giydirir. */
	private static void wearNow() {
		List<JsonObject> files = new ArrayList<>();
		for (Entry e : worn()) files.add(e.json);
		Cosmetics.wearOwn(files);
	}

	/** Kozmetikler başka bir yerde (site, ekip) değişti. */
	public static void changed() {
		Cosmetics.refreshOwn();
		if (used) loadOwned();
	}

	// --- Değişiklikler ---

	public static void wear(String id) {
		Owned own = owned.get(id);
		if (own == null || own.equipped || own.entry.emote()) return;
		for (Owned o : owned.values()) if (o.entry.slot.equals(own.entry.slot)) o.equipped = false;
		own.equipped = true;
		wearNow();
		change("equip", id, ok -> {});
	}

	public static void takeOff(String id) {
		Owned own = owned.get(id);
		if (own == null || !own.equipped) return;
		own.equipped = false;
		wearNow();
		change("unequip", id, ok -> {});
	}

	/** Ücretsiz kozmetiği hesaba ekler; sonuç done'a verilir. */
	public static void claim(final String id, final Consumer<Boolean> done) {
		if (claiming != null || owns(id)) return;
		claiming = id;
		change("claim", id, ok -> {
			claiming = null;
			done.accept(ok);
		});
	}

	/** Değişiklikler siteye yapıldıkları sırayla gider; son yanıt ekrandaki durumu kesinleştirir. */
	private static void change(String action, String id, final Consumer<Boolean> done) {
		final JsonObject body = new JsonObject();
		body.add("action", new JsonPrimitive(action));
		body.add("id", new JsonPrimitive(id));
		pending++;
		loads++;
		CompletableFuture<List<JsonObject>> sent = queue.handle((r, t) -> null).thenCompose(x -> send("POST", body));
		queue = sent;
		sent.whenComplete((list, failure) -> Platform.game().execute(() -> {
			pending--;
			if (failure != null) {
				String code = Bridge.message(failure);
				error = "NOT_SIGNED_IN".equals(code) ? "wardrobe.err.signin" : "UNAVAILABLE".equals(code) ? "wardrobe.err.unavailable" : "wardrobe.err.offline";
			}
			if (pending == 0) {
				if (list != null) receive(list, null);
				else loadOwned();
				// Diğer oyuncuların göreceği kayıt da tazelenir.
				Cosmetics.refreshOwn();
			}
			done.accept(failure == null);
		}));
	}

	// --- Vitrin dosyaları ---

	/** Kozmetiğin vitrinde giyilecek hali; ilk çağrıda yüklenmeye başlar, hazır olana kadar null. */
	public static Dress dress(final Entry e) {
		final String key = e.version();
		Loading known = DRESSES.get(key);
		if (known == null) DRESSES.put(key, known = new Loading());
		final Loading slot = known;
		if (slot.dress != null || slot.running || System.currentTimeMillis() < slot.retryAt) return slot.dress;
		slot.running = true;
		final String site = Cosmetics.site(), pack = e.pack(), texture = text(e.json, "texture", null), glow = text(e.json, "emissive", null);
		Async.io(() -> e.emote() ? new Dress(e.id, new Emote(new JsonParser().parse(new String(Cosmetics.file(site, pack), StandardCharsets.UTF_8)).getAsJsonObject())) : new Dress(e.id, e.slot,
			pack == null ? null : new CosmeticPack(new JsonParser().parse(new String(Cosmetics.file(site, pack), StandardCharsets.UTF_8)).getAsJsonObject()),
			Pixels.of(Cosmetics.file(site, texture)), glow == null ? null : Pixels.of(Cosmetics.file(site, glow))))
			.whenComplete((dress, failure) -> Platform.game().execute(() -> {
				slot.running = false;
				slot.dress = dress;
				if (dress != null) return;
				slot.retryAt = System.currentTimeMillis() + RETRY_MS;
				Platform.log().warn("Kozmetik vitrine yüklenemedi", failure);
			}));
		return null;
	}

	private static String text(JsonObject o, String key, String fallback) {
		JsonElement e = o.get(key);
		return e == null || !e.isJsonPrimitive() ? fallback : e.getAsString();
	}

	private static boolean flag(JsonObject o, String key) {
		JsonElement e = o.get(key);
		return e != null && e.isJsonPrimitive() && e.getAsBoolean();
	}

	/** Testler için: her şeyi unutur. */
	static void reset() {
		catalog = Collections.emptyList();
		owned = new LinkedHashMap<>();
		DRESSES.clear();
		Cosmetics.ITEMS.clear();
		catalogLoading = catalogFailed = catalogKnown = ownedKnown = signedOut = unreachable = used = false;
		pending = 0;
		loads++;
		language = claiming = error = null;
		queue = CompletableFuture.completedFuture(null);
	}
}
