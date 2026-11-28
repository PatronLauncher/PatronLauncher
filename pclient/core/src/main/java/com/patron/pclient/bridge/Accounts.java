package com.patron.pclient.bridge;

import com.patron.pclient.util.Lists;
import com.patron.pclient.platform.Async;
import com.patron.pclient.platform.Http;
import com.patron.pclient.platform.Platform;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * Oyun içi hesap menüsünün verisi. Hesap listesi ve Microsoft girişi launcher'dadır; burası yalnızca
 * köprü üzerinden ister ve seçilen hesabın oturumunu çalışan oyuna uygular.
 */
public final class Accounts {
	public static final class Entry {
		private final String id;
		private final String name;
		private final UUID uuid;
		private final boolean microsoft;
		private final boolean hidden;

		public Entry(String id, String name, UUID uuid, boolean microsoft) { this(id, name, uuid, microsoft, false); }

		public Entry(String id, String name, UUID uuid, boolean microsoft, boolean hidden) {
			this.id = id;
			this.name = name;
			this.uuid = uuid;
			this.microsoft = microsoft;
			this.hidden = hidden;
		}

		public String id() { return id; }

		public String name() { return name; }

		public UUID uuid() { return uuid; }

		public boolean microsoft() { return microsoft; }

		/** Menüde gösterilmez; hesap yönetiminin "Gizli" sekmesinde kalır. */
		public boolean hidden() { return hidden; }

		@Override public boolean equals(Object o) {
			if (this == o) return true;
			if (!(o instanceof Entry)) return false;
			Entry other = (Entry) o;
			return java.util.Objects.equals(id, other.id) && java.util.Objects.equals(name, other.name) && java.util.Objects.equals(uuid, other.uuid) && java.util.Objects.equals(microsoft, other.microsoft) && hidden == other.hidden;
		}

		@Override public int hashCode() { return java.util.Objects.hash(id, name, uuid, microsoft, hidden); }

		@Override public String toString() { return "Entry[" + "id=" + id + ", " + "name=" + name + ", " + "uuid=" + uuid + ", " + "microsoft=" + microsoft + ", hidden=" + hidden + "]"; }
	}

	private static volatile List<Entry> list = Lists.of();
	private static volatile String selected;
	private static volatile boolean reachable = true, busy, loginActive;
	private static volatile String error, loginCode, loginUrl;

	/** Launcher'ın izin verdiği en çok yerel hesap. */
	public static final int LOCAL_LIMIT = 50;

	private Accounts() {}

	public static List<Entry> list() { return list; }

	public static boolean reachable() { return reachable; }

	public static boolean busy() { return busy || loginActive; }

	public static String error() { return error; }

	public static boolean loginActive() { return loginActive; }

	public static String loginCode() { return loginCode; }

	public static String loginUrl() { return loginUrl; }

	public static void clearError() { error = null; }

	private static UUID parseUuid(String text) {
		if (text.contains("-")) return UUID.fromString(text);
		// Tiresiz 32 karakterlik UUID (Mojang biçimi).
		if (text.length() != 32) return UUID.fromString(text);
		return UUID.fromString(text.substring(0, 8) + "-" + text.substring(8, 12) + "-" + text.substring(12, 16) + "-" + text.substring(16, 20) + "-" + text.substring(20));
	}

	private static void read(JsonElement json) {
		JsonObject o = json.getAsJsonObject();
		List<Entry> out = new ArrayList<>();
		for (JsonElement e : o.getAsJsonArray("accounts")) {
			JsonObject a = e.getAsJsonObject();
			try {
				out.add(new Entry(a.get("id").getAsString(), a.get("name").getAsString(), parseUuid(a.get("uuid").getAsString()),
					"Microsoft".equals(a.get("kind").getAsString()), a.has("hidden") && a.get("hidden").getAsBoolean()));
			} catch (RuntimeException skip) {
				Platform.log().warn("Hesap kaydı atlandı: {}", a.has("name") ? a.get("name") : "?");
			}
		}
		list = Lists.copyOf(out);
		selected = o.get("selected").isJsonNull() ? null : o.get("selected").getAsString();
		reachable = true;
	}

	private static Void failed(Throwable t) {
		String message = Bridge.message(t);
		if (message == null) reachable = false;
		else error = message;
		busy = false;
		return null;
	}

	public static void refresh() {
		Bridge.get("/v1/accounts").thenAccept(Accounts::read).exceptionally(Accounts::failed);
	}

	/** Yerel hesap oluşturur ve oyunda ona geçer. */
	public static void addLocal(String name) {
		if (busy) return;
		busy = true;
		error = null;
		JsonObject body = new JsonObject();
		body.addProperty("name", name);
		Bridge.post("/v1/accounts/local", body, 15_000).thenCompose(json -> {
			read(json);
			return selectFuture(selected);
		}).exceptionally(Accounts::failed);
	}

	/** Launcher'da seçili hesabın kimliği. */
	public static String selectedId() { return selected; }

	public static int localCount() {
		int n = 0;
		for (Entry e : list) if (!e.microsoft) n++;
		return n;
	}

	public static void remove(String id) {
		JsonObject body = new JsonObject();
		body.addProperty("id", id);
		manage("/v1/accounts/remove", body);
	}

	public static void setHidden(String id, boolean hidden) {
		JsonObject body = new JsonObject();
		body.addProperty("id", id);
		body.addProperty("hidden", hidden);
		manage("/v1/accounts/hidden", body);
	}

	/** Hesabı tam listedeki to sırasına taşır. */
	public static void move(String id, int to) {
		JsonObject body = new JsonObject();
		body.addProperty("id", id);
		body.addProperty("to", to);
		manage("/v1/accounts/move", body);
	}

	/** Hesapları ada göre (A→Z) sıralar. */
	public static void sort() { manage("/v1/accounts/sort", new JsonObject()); }

	/** Launcher'daki listeyi değiştirir; yanıt yeni listedir. */
	private static void manage(String path, JsonObject body) {
		if (busy) return;
		busy = true;
		error = null;
		Bridge.post(path, body, 15_000).thenAccept(json -> {
			read(json);
			busy = false;
		}).exceptionally(Accounts::failed);
	}

	public static void select(String id) {
		if (busy || id == null) return;
		busy = true;
		error = null;
		selectFuture(id).exceptionally(Accounts::failed);
	}

	private static CompletableFuture<Void> selectFuture(String id) {
		JsonObject body = new JsonObject();
		body.addProperty("id", id);
		return Bridge.post("/v1/accounts/select", body, 45_000).thenAccept(json -> {
			JsonObject reply = json.getAsJsonObject();
			read(reply.get("state"));
			JsonObject session = reply.getAsJsonObject("session");
			// Oturumu oyuna sürüm katmanı uygular (ağ hazırlığı bu iş parçacığında, oyun durumu ana iş parçacığında).
			Platform.game().switchSession(session.get("name").getAsString(), session.get("uuid").getAsString(),
				session.get("access_token").getAsString(), session.get("xuid").getAsString(),
				"Local".equals(session.get("kind").getAsString()), () -> busy = false);
		});
	}

	public static void startMicrosoft() {
		if (loginActive) return;
		loginActive = true;
		loginCode = null;
		error = null;
		Bridge.post("/v1/accounts/microsoft/start", null, 15_000).thenRun(Accounts::pollLogin).exceptionally(t -> {
			loginActive = false;
			return failed(t);
		});
	}

	public static void cancelMicrosoft() {
		Bridge.post("/v1/accounts/microsoft/cancel", null, 5_000).thenRun(() -> {}).exceptionally(Accounts::failed);
	}

	private static void pollLogin() {
		Async.later(1, TimeUnit.SECONDS, () -> Bridge.get("/v1/accounts/microsoft/status").thenAccept(json -> {
			JsonObject o = json.getAsJsonObject();
			if (!o.get("code").isJsonNull()) loginCode = o.get("code").getAsString();
			loginUrl = o.get("url").getAsString();
			if (o.get("active").getAsBoolean()) {
				pollLogin();
				return;
			}
			loginActive = false;
			loginCode = null;
			if (!o.get("error").isJsonNull()) {
				error = o.get("error").getAsString();
				return;
			}
			String name = o.get("done").isJsonNull() ? null : o.get("done").getAsString();
			Bridge.get("/v1/accounts").thenAccept(list -> {
				read(list);
				Accounts.list.stream().filter(a -> a.microsoft && a.name.equals(name)).findFirst().ifPresent(a -> select(a.id));
			}).exceptionally(Accounts::failed);
		}).exceptionally(t -> {
			loginActive = false;
			return failed(t);
		}));
	}
}
