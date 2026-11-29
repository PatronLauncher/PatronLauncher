package com.patron.pclient.bridge;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * Oyun içinden kurulan modlar. Dosyaları launcher yönetir (sürüm başına ayrı depo); burada yalnızca
 * son liste ve yeniden başlatınca uygulanacak değişiklik sayısı tutulur.
 */
public final class ModStore {
	/** Depodaki bir mod. */
	public static final class Item {
		public final String id, filename;
		public final boolean enabled;

		Item(String id, String filename, boolean enabled) {
			this.id = id;
			this.filename = filename;
			this.enabled = enabled;
		}
	}

	/** Kurulum bağımlılıkları indirip denetlediği için uzun sürebilir. */
	private static final int INSTALL_TIMEOUT = 180_000;
	private static volatile List<Item> mods = Collections.emptyList();
	private static volatile int pending;
	private static volatile boolean reachable = true;

	private ModStore() {}

	public static List<Item> mods() { return mods; }

	/** Yeniden başlatınca uygulanacak değişiklik sayısı. */
	public static int pending() { return pending; }

	/** Son istekte launcher'a ulaşıldı mı (kapalıysa yeniden başlatma yapılamaz). */
	public static boolean reachable() { return reachable; }

	public static boolean installed(String project) { return find(project) != null; }

	public static boolean enabled(String project) {
		Item item = find(project);
		return item != null && item.enabled;
	}

	private static Item find(String project) {
		for (Item item : mods) if (item.id.equals(project)) return item;
		return null;
	}

	public static CompletableFuture<Void> refresh() { return track(Bridge.get("/v1/mods")); }

	/** Modu (ve gerekli kütüphanelerini) kurar; version null ise en uygun sürüm seçilir. */
	public static CompletableFuture<Void> install(String project, String version) {
		JsonObject body = new JsonObject();
		body.addProperty("project", project);
		if (version != null) body.addProperty("version", version);
		body.addProperty("java", javaMajor());
		return track(Bridge.post("/v1/mods/install", body, INSTALL_TIMEOUT));
	}

	public static CompletableFuture<Void> remove(String project) {
		JsonObject body = new JsonObject();
		body.addProperty("id", project);
		return track(Bridge.post("/v1/mods/remove", body, 30_000));
	}

	public static CompletableFuture<Void> toggle(String project, boolean on) {
		JsonObject body = new JsonObject();
		body.addProperty("id", project);
		body.addProperty("enabled", on);
		return track(Bridge.post("/v1/mods/toggle", body, 30_000));
	}

	private static CompletableFuture<Void> track(CompletableFuture<JsonElement> request) {
		return request.handle((json, error) -> {
			reachable = error == null || Bridge.message(error) != null;
			if (error != null) throw new IllegalStateException(error);
			read(json.getAsJsonObject());
			return null;
		});
	}

	private static void read(JsonObject o) {
		List<Item> out = new ArrayList<>();
		for (JsonElement e : o.getAsJsonArray("mods")) {
			JsonObject m = e.getAsJsonObject();
			out.add(new Item(m.get("id").getAsString(), m.get("filename").getAsString(), m.get("enabled").getAsBoolean()));
		}
		mods = Collections.unmodifiableList(out);
		pending = o.has("pending") ? o.get("pending").getAsInt() : 0;
	}

	/** Oyunu çalıştıran Java'nın ana sürümü (1.8 → 8). */
	static int javaMajor() {
		String spec = System.getProperty("java.specification.version", "8");
		try {
			return Integer.parseInt(spec.startsWith("1.") ? spec.substring(2) : spec);
		} catch (NumberFormatException e) {
			return 8;
		}
	}
}
