package com.patron.pclient.bridge;

import com.patron.pclient.util.Lists;
import com.patron.pclient.platform.Async;
import com.patron.pclient.platform.Http;
import com.patron.pclient.platform.Platform;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Sunucudaki hangi oyuncuların PClient kullandığını öğrenir. Servise yalnızca oyuncu UUID'leri gider;
 * sunucu adresi veya kullanıcı adı gönderilmez. support.json'da adres yoksa hiç ağ isteği yapılmaz.
 */
public final class Presence {
	private static final AtomicBoolean BUSY = new AtomicBoolean();
	private static volatile Set<UUID> online = Lists.setOf();

	private Presence() {}

	public static boolean isOnline(UUID id) { return online.contains(id); }

	public static void clear() { online = Lists.setOf(); }

	public static void sync(UUID self, Collection<UUID> players) {
		String url = Support.presence();
		if (url.isEmpty() || !BUSY.compareAndSet(false, true)) return;
		exchange(url, self, players).whenComplete((found, error) -> {
			if (found != null) online = found;
			BUSY.set(false);
		});
	}

	/** Kendi varlığını bildirir, aynı yanıtta verilen oyunculardan PClient kullananları alır. */
	public static CompletableFuture<Set<UUID>> exchange(String url, UUID self, Collection<UUID> players) {
		JsonObject body = new JsonObject();
		body.addProperty("self", self.toString());
		JsonArray list = new JsonArray();
		players.forEach(p -> list.add(new com.google.gson.JsonPrimitive(p.toString())));
		body.add("players", list);
		Set<UUID> asked = new HashSet<>(players);
		String json = body.toString();
		return Async.io(() -> Http.request("POST", url + "/v1/presence", json, null, 5_000, 8_000)).thenApply(response -> {
			Set<UUID> found = new HashSet<>();
			// Ağ hatası (status -1) sorguyu düşürür: sync son bilinen listeyi korur, rozetler kesintide kaybolmaz.
			if (response.status < 0) throw new IllegalStateException("varlık sunucusuna ulaşılamadı");
			if (response.status != 200) return found;
			for (JsonElement e : new JsonParser().parse(response.body).getAsJsonObject().getAsJsonArray("online")) {
				UUID id = UUID.fromString(e.getAsString());
				if (asked.contains(id)) found.add(id);
			}
			return found;
		});
	}
}
