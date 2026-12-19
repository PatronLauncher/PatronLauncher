package com.patron.pclient.bridge;

import com.patron.pclient.util.Lists;
import com.patron.pclient.util.Strings;
import com.patron.pclient.cosmetics.Cosmetics;
import com.patron.pclient.cosmetics.Wardrobe;
import com.patron.pclient.platform.Async;
import com.patron.pclient.platform.Http;
import com.patron.pclient.platform.Platform;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.patron.pclient.L;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * Arkadaşlar ve mesajlar (oyun içi). Veriler PatronLauncher sitesindedir; oyun launcher köprüsü üzerinden ister
 * ({@code /v1/social/api}) ve launcher'ın açık tuttuğu anlık bağlantının olaylarını uzun sorguyla dinler
 * ({@code /v1/social/events}). Site ve launcher'la aynı kutu: bir yerde okunan her yerde okunur.
 */
public final class Social {
	public static final class Presence {
		private final boolean online;
		private final String version;
		private final String server;

		public Presence(boolean online, String version, String server) {
			this.online = online;
			this.version = version;
			this.server = server;
		}

		public boolean online() { return online; }

		public String version() { return version; }

		public String server() { return server; }

		@Override public boolean equals(Object o) {
			if (this == o) return true;
			if (!(o instanceof Presence)) return false;
			Presence other = (Presence) o;
			return java.util.Objects.equals(online, other.online) && java.util.Objects.equals(version, other.version) && java.util.Objects.equals(server, other.server);
		}

		@Override public int hashCode() { return java.util.Objects.hash(online, version, server); }

		@Override public String toString() { return "Presence[" + "online=" + online + ", " + "version=" + version + ", " + "server=" + server + "]"; }

		public boolean playing() { return version != null || server != null; }
	
	}
	/** blocked: bu kişiyi ben engelledim (arkadaşlık sürer, mesaj ve durum kapalı). muted: bildirimleri sessizde. */
	public static final class Person {
		private final String id;
		private final String username;
		private final String display;
		private final Presence presence;
		private final boolean blocked;
		private final boolean muted;

		public Person(String id, String username, String display, Presence presence, boolean blocked, boolean muted) {
			this.id = id;
			this.username = username;
			this.display = display;
			this.presence = presence;
			this.blocked = blocked;
			this.muted = muted;
		}

		public String id() { return id; }

		public String username() { return username; }

		public String display() { return display; }

		public Presence presence() { return presence; }

		public boolean blocked() { return blocked; }

		public boolean muted() { return muted; }

		@Override public boolean equals(Object o) {
			if (this == o) return true;
			if (!(o instanceof Person)) return false;
			Person other = (Person) o;
			return java.util.Objects.equals(id, other.id) && java.util.Objects.equals(username, other.username) && java.util.Objects.equals(display, other.display) && java.util.Objects.equals(presence, other.presence) && java.util.Objects.equals(blocked, other.blocked) && java.util.Objects.equals(muted, other.muted);
		}

		@Override public int hashCode() { return java.util.Objects.hash(id, username, display, presence, blocked, muted); }

		@Override public String toString() { return "Person[" + "id=" + id + ", " + "username=" + username + ", " + "display=" + display + ", " + "presence=" + presence + ", " + "blocked=" + blocked + ", " + "muted=" + muted + "]"; }
	}
	/** Yanıtlanan mesajın kısa alıntısı (silindiyse metin boş gelir). */
	public static final class Quote {
		private final long id;
		private final String from;
		private final String body;
		private final boolean deleted;

		public Quote(long id, String from, String body, boolean deleted) {
			this.id = id;
			this.from = from;
			this.body = body;
			this.deleted = deleted;
		}

		public long id() { return id; }

		public String from() { return from; }

		public String body() { return body; }

		public boolean deleted() { return deleted; }

		public boolean mine() { return "me".equals(from); }
	}

	public static final class Message {
		private final long id;
		private final String from;
		private final String body;
		private final long at;
		private final boolean deleted;
		private final Quote reply;
		/** GIF mesajında görselin adresi (sitenin GIF vekili üzerinden); değilse null. */
		private final String gifUrl;

		public Message(long id, String from, String body, long at) {
			this(id, from, body, at, false, null, null);
		}

		public Message(long id, String from, String body, long at, boolean deleted, Quote reply, String gifUrl) {
			this.id = id;
			this.from = from;
			this.body = body;
			this.at = at;
			this.deleted = deleted;
			this.reply = reply;
			this.gifUrl = gifUrl;
		}

		public long id() { return id; }

		public String from() { return from; }

		public String body() { return body; }

		public long at() { return at; }

		public boolean deleted() { return deleted; }

		public Quote reply() { return reply; }

		public String gifUrl() { return gifUrl; }

		/** Silinmiş hali: metin ve GIF boşalır, alıntı kalır. */
		public Message asDeleted() { return new Message(id, from, "", at, true, reply, null); }

		@Override public boolean equals(Object o) {
			if (this == o) return true;
			if (!(o instanceof Message)) return false;
			Message other = (Message) o;
			return java.util.Objects.equals(id, other.id) && java.util.Objects.equals(from, other.from) && java.util.Objects.equals(body, other.body) && java.util.Objects.equals(at, other.at);
		}

		@Override public int hashCode() { return java.util.Objects.hash(id, from, body, at); }

		@Override public String toString() { return "Message[" + "id=" + id + ", " + "from=" + from + ", " + "body=" + body + ", " + "at=" + at + "]"; }

		public boolean mine() { return "me".equals(from); }
	
	}
	public static final class Chat {
		private final String username;
		private final String display;
		private final String preview;
		private final int unread;
		private final boolean muted;

		public Chat(String username, String display, String preview, int unread, boolean muted) {
			this.username = username;
			this.display = display;
			this.preview = preview;
			this.unread = unread;
			this.muted = muted;
		}

		public String username() { return username; }

		public String display() { return display; }

		public String preview() { return preview; }

		public int unread() { return unread; }

		public boolean muted() { return muted; }

		@Override public boolean equals(Object o) {
			if (this == o) return true;
			if (!(o instanceof Chat)) return false;
			Chat other = (Chat) o;
			return java.util.Objects.equals(username, other.username) && java.util.Objects.equals(display, other.display) && java.util.Objects.equals(preview, other.preview) && java.util.Objects.equals(unread, other.unread) && java.util.Objects.equals(muted, other.muted);
		}

		@Override public int hashCode() { return java.util.Objects.hash(username, display, preview, unread, muted); }

		@Override public String toString() { return "Chat[" + "username=" + username + ", " + "display=" + display + ", " + "preview=" + preview + ", " + "unread=" + unread + ", " + "muted=" + muted + "]"; }
	}

	private static volatile List<Person> friends = Lists.of(), incoming = Lists.of(), outgoing = Lists.of(), blocked = Lists.of();
	private static volatile List<Chat> chats = Lists.of();
	private static volatile List<Message> messages = Lists.of();
	private static volatile String active, activeDisplay, note;
	private static volatile boolean canSend, iBlocked, signedIn = true, live, started;
	private static volatile String dmPolicy = "friends", presencePolicy = "friends", friendPolicy = "everyone";
	private static volatile long seq;
	/** Yanıtlanan mesaj (yazma kutusunun üstünde gösterilir); yoksa null. */
	private static volatile Message replyTo;
	/** Görülmemiş sistem bildirimleri (uyarı, mesaj yasağı, şikâyet sonucu). */
	private static volatile List<Notice> notices = Lists.of();
	/** Süren mesaj yasağının bitişi (saniye); yoksa 0. */
	private static volatile long mutedUntil;
	/** Arkadaşlar ekranı açıkken gelen mesajlar sohbete ayrıca yazılmaz. */
	public static volatile boolean screenOpen;

	private Social() {}

	public static List<Person> friends() { return friends; }
	public static List<Person> incoming() { return incoming; }
	public static List<Person> outgoing() { return outgoing; }
	public static List<Person> blocked() { return blocked; }
	public static List<Chat> chats() { return chats; }
	public static List<Message> messages() { return messages; }
	public static Message replyTo() { return replyTo; }
	public static void reply(Message m) { replyTo = m == null || m.deleted() ? null : m; }
	public static List<Notice> notices() { return notices; }
	public static long mutedUntil() { return mutedUntil; }
	/** Panelden verilen mesaj yasağı sürüyor mu. */
	public static boolean muted() { return mutedUntil * 1000 > System.currentTimeMillis(); }
	public static String active() { return active; }
	public static String activeDisplay() { return activeDisplay; }
	public static boolean canSend() { return canSend; }
	/** Açık sohbetteki kişiyi ben engelledim (yazma kutusu yerine "engeli kaldır" gösterilir). */
	public static boolean iBlocked() { return iBlocked; }
	public static Person friend(String username) {
		for (Person p : friends) if (p.username().equals(username)) return p;
		return null;
	}
	public static Chat chat(String username) {
		for (Chat c : chats) if (c.username().equals(username)) return c;
		return null;
	}
	public static boolean isBlocked(String username) {
		Person f = friend(username);
		if (f != null) return f.blocked();
		for (Person p : blocked) if (p.username().equals(username)) return true;
		return false;
	}
	public static boolean isMuted(String username) {
		Person f = friend(username);
		if (f != null) return f.muted();
		Chat c = chat(username);
		return c != null && c.muted();
	}
	public static boolean signedIn() { return signedIn; }
	public static boolean live() { return live; }
	public static String note() { return note; }
	public static void clearNote() { note = null; }
	public static String dmPolicy() { return dmPolicy; }
	public static String presencePolicy() { return presencePolicy; }
	public static String friendPolicy() { return friendPolicy; }
	public static int unread() { return chats.stream().mapToInt(Chat::unread).sum(); }

	private static String str(JsonObject o, String key) {
		JsonElement e = o.get(key);
		return e == null || e.isJsonNull() ? null : e.getAsString();
	}

	/** Sitenin sosyal ucuna launcher üzerinden istek. */
	private static CompletableFuture<JsonElement> call(String method, String path, JsonObject body) {
		JsonObject req = new JsonObject();
		req.addProperty("method", method);
		req.addProperty("path", path);
		if (body != null) req.add("body", body);
		return Bridge.post("/v1/social/api", req, 15_000).whenComplete((r, t) -> {
			if (t == null) {
				signedIn = true;
				return;
			}
			String m = Bridge.message(t);
			if (m != null && m.contains("NOT_SIGNED_IN")) signedIn = false;
		});
	}

	private static String errorText(Throwable t) {
		String m = Bridge.message(t);
		if (m == null) return L.t("account.launcher");
		for (String code : new String[] { "NOT_FOUND", "SELF", "BLOCKED", "ALREADY_FRIENDS", "REQUESTS_CLOSED", "DM_CLOSED", "RATE_LIMITED", "ALREADY", "DELETED", "MUTED" })
			if (m.contains(code)) return L.t("friends.err." + code);
		return L.t("friends.err.generic");
	}

	private static Presence presence(JsonElement e) {
		if (e == null || e.isJsonNull()) return null;
		JsonObject p = e.getAsJsonObject();
		JsonElement playing = p.get("playing");
		if (playing != null && !playing.isJsonNull()) {
			JsonObject pl = playing.getAsJsonObject();
			return new Presence(true, str(pl, "version"), str(pl, "server"));
		}
		return new Presence(p.has("online") && p.get("online").getAsBoolean(), null, null);
	}

	private static String orEmpty(String s) { return s == null ? "" : s; }

	private static boolean bool(JsonObject o, String key) {
		JsonElement e = o.get(key);
		return e != null && !e.isJsonNull() && e.getAsBoolean();
	}

	private static List<Person> people(JsonArray arr, boolean withPresence) {
		List<Person> out = new ArrayList<>();
		for (JsonElement e : arr) {
			JsonObject o = e.getAsJsonObject();
			out.add(new Person(str(o, "id"), str(o, "username"), str(o, "displayUsername"), withPresence ? presence(o.get("presence")) : null,
				bool(o, "blocked"), bool(o, "muted")));
		}
		return Lists.copyOf(out);
	}

	public static void refreshFriends() {
		call("GET", "/api/social/friends", null).thenAccept(json -> applyFriends(json.getAsJsonObject())).exceptionally(t -> null);
	}

	/** Sitenin /api/social/friends yanıtını listelere yazar. */
	static void applyFriends(JsonObject o) {
		friends = people(o.getAsJsonArray("friends"), true);
		incoming = people(o.getAsJsonArray("incoming"), false);
		outgoing = people(o.getAsJsonArray("outgoing"), false);
		blocked = people(o.getAsJsonArray("blocked"), false);
	}

	public static void refreshChats() {
		call("GET", "/api/social/conversations", null).thenAccept(json -> {
			List<Chat> out = new ArrayList<>();
			for (JsonElement e : json.getAsJsonObject().getAsJsonArray("conversations")) {
				JsonObject c = e.getAsJsonObject();
				JsonElement last = c.get("last");
				String preview = "";
				if (last != null && !last.isJsonNull()) {
					JsonObject l = last.getAsJsonObject();
					String body = bool(l, "deleted") ? L.t("friends.deleted") : l.has("gif") && !l.get("gif").isJsonNull() ? "GIF" : orEmpty(str(l, "body"));
					preview = ("me".equals(str(l, "from")) ? L.t("friends.you") + ": " : "") + body;
				}
				out.add(new Chat(str(c, "username"), str(c, "displayUsername"), preview, c.get("unread").getAsInt(), bool(c, "muted")));
			}
			chats = Lists.copyOf(out);
		}).exceptionally(t -> null);
	}

	public static void refreshPrivacy() {
		call("GET", "/api/social/privacy", null).thenAccept(json -> {
			JsonObject o = json.getAsJsonObject();
			dmPolicy = str(o, "dmPolicy");
			presencePolicy = str(o, "presencePolicy");
			friendPolicy = str(o, "friendPolicy");
		}).exceptionally(t -> null);
	}

	public static void refreshAll() {
		refreshFriends();
		refreshChats();
		refreshPrivacy();
		refreshNotices();
		refreshGifsEnabled();
	}

	/** Sohbetten çıkıp konuşma listesine döner. */
	public static void close() {
		active = null;
		activeDisplay = null;
		messages = Lists.of();
		replyTo = null;
	}

	public static void open(String username) {
		active = username;
		activeDisplay = username;
		messages = Lists.of();
		replyTo = null;
		call("GET", "/api/social/messages?with=" + username, null).thenAccept(json -> {
			JsonObject o = json.getAsJsonObject();
			List<Message> out = new ArrayList<>();
			for (JsonElement e : o.getAsJsonArray("messages")) out.add(message(e.getAsJsonObject()));
			messages = Lists.copyOf(out);
			canSend = o.get("canSend").getAsBoolean();
			iBlocked = bool(o, "iBlocked");
			activeDisplay = str(o.getAsJsonObject("with"), "displayUsername");
			markRead(username);
		}).exceptionally(t -> {
			note = errorText(t);
			return null;
		});
	}

	private static void markRead(String username) {
		JsonObject b = new JsonObject();
		b.addProperty("with", username);
		call("POST", "/api/social/read", b).thenRun(Social::refreshChats).exceptionally(t -> null);
	}

	private static Message message(JsonObject m) {
		Quote reply = null;
		JsonElement r = m.get("reply");
		if (r != null && r.isJsonObject()) {
			JsonObject q = r.getAsJsonObject();
			reply = new Quote(q.get("id").getAsLong(), str(q, "from"), orEmpty(str(q, "body")), bool(q, "deleted"));
		}
		String gif = null;
		JsonElement g = m.get("gif");
		if (g != null && g.isJsonObject()) gif = str(g.getAsJsonObject(), "src");
		return new Message(m.get("id").getAsLong(), str(m, "from"), orEmpty(str(m, "body")), m.get("at").getAsLong(), bool(m, "deleted"), reply, gif);
	}

	public static void send(String body) {
		String to = active;
		if (to == null || Strings.isBlank(body)) return;
		JsonObject b = new JsonObject();
		b.addProperty("to", to);
		b.addProperty("body", body);
		Message quoted = replyTo;
		if (quoted != null) b.addProperty("replyTo", quoted.id());
		replyTo = null;
		post(to, b);
	}

	// --- GIF (sitenin vekili: arama ve görseller sitemizden geçer, oyuncunun adresi sağlayıcıya gitmez) ---

	public static final class Gif {
		private final String url, preview;
		private final int w, h;

		public Gif(String url, String preview, int w, int h) {
			this.url = url;
			this.preview = preview;
			this.w = w;
			this.h = h;
		}

		/** Sağlayıcının adresi (gönderirken siteye verilir; site doğrular). */
		public String url() { return url; }

		/** Önizleme: sitenin vekil adresi. */
		public String preview() { return preview; }

		public int w() { return w; }

		public int h() { return h; }
	}

	private static volatile List<Gif> gifs = Lists.of();
	private static volatile boolean gifsEnabled, gifsLoading;
	private static volatile int gifSeq;

	public static List<Gif> gifs() { return gifs; }
	public static boolean gifsEnabled() { return gifsEnabled; }
	public static boolean gifsLoading() { return gifsLoading; }

	/** Sitede GIF açık mı (anahtar tanımlı mı); sağlayıcıya istek gitmez. */
	public static void refreshGifsEnabled() {
		call("GET", "/api/social/gif?probe=1", null).thenAccept(json -> gifsEnabled = bool(json.getAsJsonObject(), "enabled")).exceptionally(t -> null);
	}

	/** Boş arama popüler GIF'leri getirir. */
	public static void searchGifs(String q) {
		int seq = ++gifSeq;
		gifsLoading = true;
		gifs = Lists.of();
		String lang = L.t("friends.gifLocale");
		String path = "/api/social/gif?locale=" + ("en".equals(lang) ? "en" : "tr") + "&q=" + urlEncode(q == null ? "" : q);
		call("GET", path, null).thenAccept(json -> {
			if (seq != gifSeq) return;
			gifs = parseGifs(json.getAsJsonObject());
			gifsLoading = false;
		}).exceptionally(t -> {
			if (seq == gifSeq) gifsLoading = false;
			return null;
		});
	}

	private static String urlEncode(String s) {
		try {
			return java.net.URLEncoder.encode(s, "UTF-8");
		} catch (java.io.UnsupportedEncodingException e) {
			return "";
		}
	}

	static List<Gif> parseGifs(JsonObject o) {
		List<Gif> out = new ArrayList<>();
		JsonElement arr = o.get("items");
		if (arr != null && arr.isJsonArray()) for (JsonElement e : arr.getAsJsonArray()) {
			JsonObject g = e.getAsJsonObject();
			String url = str(g, "url"), preview = str(g, "preview");
			if (url == null || preview == null) continue;
			out.add(new Gif(url, preview, g.has("w") ? g.get("w").getAsInt() : 1, g.has("h") ? g.get("h").getAsInt() : 1));
		}
		return Lists.copyOf(out);
	}

	/** Seçilen GIF'i açık sohbete gönderir (yanıtlanan mesaj varsa onunla). */
	public static void sendGif(Gif gif) {
		String to = active;
		if (to == null || gif == null) return;
		JsonObject b = new JsonObject();
		b.addProperty("to", to);
		JsonObject g = new JsonObject();
		g.addProperty("url", gif.url());
		g.addProperty("w", gif.w());
		g.addProperty("h", gif.h());
		b.add("gif", g);
		Message quoted = replyTo;
		if (quoted != null) b.addProperty("replyTo", quoted.id());
		replyTo = null;
		post(to, b);
	}

	private static void post(String to, JsonObject b) {
		call("POST", "/api/social/messages", b).thenAccept(json -> addMessage(to, message(json.getAsJsonObject().getAsJsonObject("message"))))
			.exceptionally(t -> {
				note = errorText(t);
				String m = Bridge.message(t);
				if (m != null && m.contains("MUTED")) refreshNotices();
				return null;
			});
	}

	/** Kendi mesajını iki taraftan da siler (metin kalıcı olarak boşaltılır). */
	public static void unsend(long id) {
		JsonObject b = new JsonObject();
		b.addProperty("id", id);
		call("POST", "/api/social/unsend", b).thenRun(() -> markDeleted(id)).exceptionally(t -> {
			note = errorText(t);
			return null;
		});
	}

	/**
	 * Mesajı yetkililere bildirir. Yalnızca bu mesaj ve çevresindeki en fazla 10+10 mesaj (aynı iki kişi) o anki haliyle
	 * gider; mesaj kutusunun geri kalanı paylaşılmaz.
	 */
	public static void report(long id, String reason, String text) {
		JsonObject b = new JsonObject();
		b.addProperty("messageId", id);
		b.addProperty("reason", reason);
		if (!Strings.isBlank(text)) b.addProperty("note", text.trim());
		call("POST", "/api/social/report", b).thenRun(() -> note = L.t("friends.reportDone")).exceptionally(t -> {
			note = errorText(t);
			return null;
		});
	}

	public static void copyText(String text) {
		Platform.game().execute(() -> Platform.game().setClipboard(text));
		note = L.t("friends.textCopied");
	}

	private static synchronized void markDeleted(long id) {
		List<Message> next = new ArrayList<>(messages.size());
		boolean changed = false;
		for (Message m : messages) {
			if (m.id() == id && !m.deleted()) {
				next.add(m.asDeleted());
				changed = true;
			} else if (m.reply() != null && m.reply().id() == id && !m.reply().deleted()) {
				Quote q = m.reply();
				next.add(new Message(m.id(), m.from(), m.body(), m.at(), m.deleted(), new Quote(q.id(), q.from(), "", true), m.gifUrl()));
				changed = true;
			} else next.add(m);
		}
		if (changed) messages = Lists.copyOf(next);
		Message r = replyTo;
		if (r != null && r.id() == id) replyTo = null;
	}

	// --- Sistem bildirimleri ---

	public static final class Notice {
		private final String id;
		private final String kind;
		private final String body;
		private final long until;

		public Notice(String id, String kind, String body, long until) {
			this.id = id;
			this.kind = kind;
			this.body = body;
			this.until = until;
		}

		public String id() { return id; }

		/** warn | mute | report_done */
		public String kind() { return kind; }

		public String body() { return body; }

		public long until() { return until; }
	}

	public static void refreshNotices() {
		call("GET", "/api/social/notices", null).thenAccept(json -> {
			JsonObject o = json.getAsJsonObject();
			JsonElement mu = o.get("mutedUntil");
			mutedUntil = mu == null || mu.isJsonNull() ? 0 : mu.getAsLong();
			List<Notice> out = new ArrayList<>();
			JsonElement arr = o.get("notices");
			if (arr != null && arr.isJsonArray()) for (JsonElement e : arr.getAsJsonArray()) {
				JsonObject n = e.getAsJsonObject();
				JsonElement u = n.get("until");
				out.add(new Notice(str(n, "id"), str(n, "kind"), str(n, "body"), u == null || u.isJsonNull() ? 0 : u.getAsLong()));
			}
			notices = Lists.copyOf(out);
			if (muted()) replyTo = null;
		}).exceptionally(t -> null);
	}

	/** Bildirimi görüldü sayar ve listeden kaldırır. */
	public static void dismissNotice(String id) {
		List<Notice> next = new ArrayList<>(notices);
		next.removeIf(n -> n.id().equals(id));
		notices = Lists.copyOf(next);
		JsonObject b = new JsonObject();
		JsonArray ids = new JsonArray();
		ids.add(new com.google.gson.JsonPrimitive(id));
		b.add("ids", ids);
		call("POST", "/api/social/notices", b).exceptionally(t -> null);
	}

	private static synchronized void addMessage(String with, Message m) {
		if (!with.equals(active) || messages.stream().anyMatch(x -> x.id() == m.id())) return;
		List<Message> next = new ArrayList<>(messages);
		next.add(m);
		messages = Lists.copyOf(next);
	}

	/** request | accept | decline | cancel | remove | block | unblock */
	public static void friendAction(String action, String username) {
		note = null;
		JsonObject b = new JsonObject();
		b.addProperty("action", action);
		b.addProperty("username", username);
		call("POST", "/api/social/friends", b).thenAccept(json -> {
			// Engel arkadaşlığı bitirmez: açık sohbet kalır, yazma durumu yenilenir.
			if (username.equals(active)) open(username);
			if ("request".equals(action))
				note = L.t("friends".equals(str(json.getAsJsonObject(), "result")) ? "friends.becameFriends" : "friends.sent");
			refreshFriends();
		}).exceptionally(t -> {
			note = errorText(t);
			return null;
		});
	}

	/** Kişiye özel tercih (Discord gibi): muted = bildirimleri sessize al; closed = sohbeti listeden kapat. */
	public static void setPref(String username, Boolean muted, Boolean closed) {
		JsonObject b = new JsonObject();
		b.addProperty("username", username);
		if (muted != null) b.addProperty("muted", muted);
		if (closed != null) b.addProperty("closed", closed);
		call("POST", "/api/social/prefs", b).thenRun(() -> {
			if (Boolean.TRUE.equals(closed) && username.equals(active)) close();
			refreshFriends();
			refreshChats();
		}).exceptionally(t -> {
			note = errorText(t);
			return null;
		});
	}

	/** Oyuncunun site profilini tarayıcıda açar (launcher açar). */
	public static void openProfile(String username) {
		JsonObject b = new JsonObject();
		b.addProperty("username", username);
		Bridge.post("/v1/patron/player", b, 5_000).exceptionally(t -> {
			note = errorText(t);
			return null;
		});
	}

	/** Kullanıcı adını panoya kopyalar. */
	public static void copyName(String username) {
		Platform.game().execute(() -> Platform.game().setClipboard(username));
		note = L.t("friends.copied", username);
	}

	public static void setPrivacy(String key, String value) {
		JsonObject b = new JsonObject();
		b.addProperty(key, value);
		call("POST", "/api/social/privacy", b).thenRun(Social::refreshPrivacy).exceptionally(t -> {
			note = errorText(t);
			return null;
		});
	}

	// --- Anlık olaylar ---

	/** Oyun açılınca bir kez başlar: launcher'ın olay kuyruğunu uzun sorguyla dinler. */
	public static void start() {
		if (started) return;
		started = true;
		Thread t = new Thread(Social::loop, "PClient-Social");
		t.setDaemon(true);
		t.start();
	}

	private static void loop() {
		boolean first = true;
		while (true) {
			try {
				JsonObject r = Bridge.get("/v1/social/events?since=" + seq).get(16, TimeUnit.SECONDS).getAsJsonObject();
				live = r.get("connected").getAsBoolean();
				long next = r.get("seq").getAsLong();
				if (first) refreshAll();
				else for (JsonElement e : r.getAsJsonArray("events")) handle(e.getAsJsonObject());
				first = false;
				seq = next;
			} catch (InterruptedException stop) {
				return;
			} catch (Exception e) {
				live = false;
				try {
					Thread.sleep(15_000);
				} catch (InterruptedException stop) {
					return;
				}
			}
		}
	}

	/** Son mesaj atanın kullanıcı adı (sessize alınmamış, başkasından); arkadaş tuşu o sohbeti açar. */
	private static volatile String lastIncoming;

	/** Son mesaj atanı verir ve unutur; yoksa null. */
	public static String takeLastIncoming() {
		String s = lastIncoming;
		lastIncoming = null;
		return s;
	}

	static void handle(JsonObject ev) {
		String type = str(ev, "type");
		if (type == null) return;
		switch (type) {
			case "message": {
				String with = str(ev, "with");
				if (with == null || !ev.has("message")) return;
				Message m = message(ev.getAsJsonObject("message"));
				if (with.equals(active)) {
					addMessage(with, m);
					if (!m.mine() && screenOpen) markRead(with);
				}
				refreshChats();
				// Sessize alınan kişiden gelen mesaj gelir ama kart/ses gösterilmez.
				boolean muted = ev.has("muted") && !ev.get("muted").isJsonNull() && ev.get("muted").getAsBoolean();
				if (!m.mine() && !muted) lastIncoming = with;
				if (!m.mine() && !screenOpen && !muted) notifyChat(with, m.body());
			} break;
			case "read": refreshChats(); break;
			case "message-deleted": {
				String with = str(ev, "with");
				JsonElement id = ev.get("id");
				if (id == null || id.isJsonNull()) return;
				if (with != null && with.equals(active)) markDeleted(id.getAsLong());
				refreshChats();
			} break;
			case "notice": refreshNotices(); break;
			case "friends": case "presence": {
				refreshFriends();
				if ("friends".equals(type) && active != null) open(active);
			} break;
			case "prefs": {
				refreshFriends();
				refreshChats();
			} break;
			case "privacy": refreshPrivacy(); break;
			case "cosmetics": Platform.game().execute(Wardrobe::changed); break;
			case "friend-cosmetics": Platform.game().execute(Cosmetics::refreshOthers); break;
			case "connection": {
				if (ev.has("online") && ev.get("online").getAsBoolean()) refreshAll();
				// Giriş, çıkış ya da kopan bağlantı: bu arada kaçan kozmetik değişiklikleri de alınır.
				Platform.game().execute(Wardrobe::changed);
			} break;
			default: break;
		}
	}

	/** Gelen mesaj sağ üstte bildirim kartı olarak gösterilir (sohbete yazılmaz). Ayarlardan kapatılabilir. */
	/** Bildirim kartını gösteren (sürüm katmanının ayarladığı) işlev; ayarlanmadıysa bildirim gösterilmez. */
	public static volatile java.util.function.BiConsumer<String, String> toastSink = (from, body) -> {};

	private static void notifyChat(String from, String body) {
		Platform.game().execute(() -> {
			try {
				toastSink.accept(from, body);
			} catch (RuntimeException e) {
				Platform.log().warn("Mesaj bildirimi gösterilemedi: {}", e.toString());
			}
		});
	}
}
