package com.patron.pclient.bridge;

import com.patron.pclient.util.Lists;
import com.patron.pclient.util.Strings;
import com.patron.pclient.platform.Async;
import com.patron.pclient.platform.Http;
import com.patron.pclient.platform.Platform;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.patron.pclient.L;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Oyun içinden Modrinth: arama ve kaynak/shader paketi kurulumu. Dosyalar yalnızca Modrinth CDN'inden
 * iner, SHA-512 özeti doğrulanmadan paket klasörüne taşınmaz.
 */
public final class Modrinth {
	public enum Kind {
		RESOURCE("resourcepack", "resourcepacks", "[\"minecraft\"]"), SHADER("shader", "shaderpacks", "[\"iris\",\"optifine\"]"),
		/** Fabric modları: dosyaları launcher kurar (sürüm başına ayrı depo), burada yalnızca aranır. */
		MOD("mod", "mods", "[\"fabric\"]");

		final String type, folder, loaders;

		Kind(String type, String folder, String loaders) {
			this.type = type;
			this.folder = folder;
			this.loaders = loaders;
		}
	}

	/** 1.13.2 ve öncesi Legacy Fabric'tir: Modrinth o modları "legacy-fabric" diye etiketler. */
	static boolean legacyFabric(String mc) { return mc != null && mc.matches("1\\.([0-9]|1[0-3])(\\..*)?"); }

	/** Sürümde aranacak yükleyiciler (Modrinth "loaders" parametresi). */
	static String loaders(Kind kind, String mc) {
		return kind == Kind.MOD && legacyFabric(mc) ? "[\"legacy-fabric\",\"fabric\"]" : kind.loaders;
	}

	/** Arama filtresindeki mod yükleyici kategorisi. */
	static String modCategory(String mc) { return legacyFabric(mc) ? "legacy-fabric" : "fabric"; }

	public static final class Hit {
		private final String id;
		private final String title;
		private final String author;
		private final String description;
		private final String icon;
		private final long downloads;
		private final long follows;
		private final List<String> categories;
		private final Kind kind;
		private final String slug;

		public Hit(String id, String title, String author, String description, String icon, long downloads, long follows, List<String> categories, Kind kind) {
			this(id, title, author, description, icon, downloads, follows, categories, kind, "");
		}

		public Hit(String id, String title, String author, String description, String icon, long downloads, long follows, List<String> categories, Kind kind, String slug) {
			this.slug = slug == null ? "" : slug;
			this.id = id;
			this.title = title;
			this.author = author;
			this.description = description;
			this.icon = icon;
			this.downloads = downloads;
			this.follows = follows;
			this.categories = categories;
			this.kind = kind;
		}

		public String id() { return id; }

		/** Modrinth kısa adı (ör. "zoomify"); bilinmiyorsa boş. */
		public String slug() { return slug; }

		public String title() { return title; }

		public String author() { return author; }

		public String description() { return description; }

		public String icon() { return icon; }

		public long downloads() { return downloads; }

		public long follows() { return follows; }

		public List<String> categories() { return categories; }

		public Kind kind() { return kind; }

		@Override public boolean equals(Object o) {
			if (this == o) return true;
			if (!(o instanceof Hit)) return false;
			Hit other = (Hit) o;
			return java.util.Objects.equals(id, other.id) && java.util.Objects.equals(title, other.title) && java.util.Objects.equals(author, other.author) && java.util.Objects.equals(description, other.description) && java.util.Objects.equals(icon, other.icon) && java.util.Objects.equals(downloads, other.downloads) && java.util.Objects.equals(follows, other.follows) && java.util.Objects.equals(categories, other.categories) && java.util.Objects.equals(kind, other.kind);
		}

		@Override public int hashCode() { return java.util.Objects.hash(id, title, author, description, icon, downloads, follows, categories, kind); }

		@Override public String toString() { return "Hit[" + "id=" + id + ", " + "title=" + title + ", " + "author=" + author + ", " + "description=" + description + ", " + "icon=" + icon + ", " + "downloads=" + downloads + ", " + "follows=" + follows + ", " + "categories=" + categories + ", " + "kind=" + kind + "]"; }
	}

	public static final class Page {
		private final List<Hit> hits;
		private final int total;

		public Page(List<Hit> hits, int total) {
			this.hits = hits;
			this.total = total;
		}

		public List<Hit> hits() { return hits; }

		public int total() { return total; }

		@Override public boolean equals(Object o) {
			if (this == o) return true;
			if (!(o instanceof Page)) return false;
			Page other = (Page) o;
			return java.util.Objects.equals(hits, other.hits) && java.util.Objects.equals(total, other.total);
		}

		@Override public int hashCode() { return java.util.Objects.hash(hits, total); }

		@Override public String toString() { return "Page[" + "hits=" + hits + ", " + "total=" + total + "]"; }
	}

	static final class Remote {
		private final String url;
		private final String file;
		private final String sha512;
		private final long size;

		public Remote(String url, String file, String sha512, long size) {
			this.url = url;
			this.file = file;
			this.sha512 = sha512;
			this.size = size;
		}

		public String url() { return url; }

		public String file() { return file; }

		public String sha512() { return sha512; }

		public long size() { return size; }

		@Override public boolean equals(Object o) {
			if (this == o) return true;
			if (!(o instanceof Remote)) return false;
			Remote other = (Remote) o;
			return java.util.Objects.equals(url, other.url) && java.util.Objects.equals(file, other.file) && java.util.Objects.equals(sha512, other.sha512) && java.util.Objects.equals(size, other.size);
		}

		@Override public int hashCode() { return java.util.Objects.hash(url, file, sha512, size); }

		@Override public String toString() { return "Remote[" + "url=" + url + ", " + "file=" + file + ", " + "sha512=" + sha512 + ", " + "size=" + size + "]"; }
	}

	/** Projenin Minecraft sürümüne uyan bir dosyası. */
	public static final class Release {
		private final String id;
		private final String name;
		private final String number;
		private final String type;
		private final String date;
		private final long downloads;
		private final Remote file;

		public Release(String id, String name, String number, String type, String date, long downloads, Remote file) {
			this.id = id;
			this.name = name;
			this.number = number;
			this.type = type;
			this.date = date;
			this.downloads = downloads;
			this.file = file;
		}

		public String id() { return id; }

		public String name() { return name; }

		public String number() { return number; }

		public String type() { return type; }

		public String date() { return date; }

		public long downloads() { return downloads; }

		public Remote file() { return file; }

		@Override public boolean equals(Object o) {
			if (this == o) return true;
			if (!(o instanceof Release)) return false;
			Release other = (Release) o;
			return java.util.Objects.equals(id, other.id) && java.util.Objects.equals(name, other.name) && java.util.Objects.equals(number, other.number) && java.util.Objects.equals(type, other.type) && java.util.Objects.equals(date, other.date) && java.util.Objects.equals(downloads, other.downloads) && java.util.Objects.equals(file, other.file);
		}

		@Override public int hashCode() { return java.util.Objects.hash(id, name, number, type, date, downloads, file); }

		@Override public String toString() { return "Release[" + "id=" + id + ", " + "name=" + name + ", " + "number=" + number + ", " + "type=" + type + ", " + "date=" + date + ", " + "downloads=" + downloads + ", " + "file=" + file + "]"; }
	}

	public static final class Shot {
		private final String url;
		private final String full;
		private final String title;

		public Shot(String url, String full, String title) {
			this.url = url;
			this.full = full;
			this.title = title;
		}

		public String url() { return url; }

		public String full() { return full; }

		public String title() { return title; }

		@Override public boolean equals(Object o) {
			if (this == o) return true;
			if (!(o instanceof Shot)) return false;
			Shot other = (Shot) o;
			return java.util.Objects.equals(url, other.url) && java.util.Objects.equals(full, other.full) && java.util.Objects.equals(title, other.title);
		}

		@Override public int hashCode() { return java.util.Objects.hash(url, full, title); }

		@Override public String toString() { return "Shot[" + "url=" + url + ", " + "full=" + full + ", " + "title=" + title + "]"; }
	}

	public static final class Project {
		private final String body;
		private final List<Shot> gallery;
		private final String license;
		private final String published;
		private final String updated;
		private final long followers;
		private final String source;
		private final String issues;
		private final String wiki;
		private final String discord;
		private final List<Release> releases;

		public Project(String body, List<Shot> gallery, String license, String published, String updated, long followers, String source, String issues, String wiki, String discord, List<Release> releases) {
			this.body = body;
			this.gallery = gallery;
			this.license = license;
			this.published = published;
			this.updated = updated;
			this.followers = followers;
			this.source = source;
			this.issues = issues;
			this.wiki = wiki;
			this.discord = discord;
			this.releases = releases;
		}

		public String body() { return body; }

		public List<Shot> gallery() { return gallery; }

		public String license() { return license; }

		public String published() { return published; }

		public String updated() { return updated; }

		public long followers() { return followers; }

		public String source() { return source; }

		public String issues() { return issues; }

		public String wiki() { return wiki; }

		public String discord() { return discord; }

		public List<Release> releases() { return releases; }

		@Override public boolean equals(Object o) {
			if (this == o) return true;
			if (!(o instanceof Project)) return false;
			Project other = (Project) o;
			return java.util.Objects.equals(body, other.body) && java.util.Objects.equals(gallery, other.gallery) && java.util.Objects.equals(license, other.license) && java.util.Objects.equals(published, other.published) && java.util.Objects.equals(updated, other.updated) && java.util.Objects.equals(followers, other.followers) && java.util.Objects.equals(source, other.source) && java.util.Objects.equals(issues, other.issues) && java.util.Objects.equals(wiki, other.wiki) && java.util.Objects.equals(discord, other.discord) && java.util.Objects.equals(releases, other.releases);
		}

		@Override public int hashCode() { return java.util.Objects.hash(body, gallery, license, published, updated, followers, source, issues, wiki, discord, releases); }

		@Override public String toString() { return "Project[" + "body=" + body + ", " + "gallery=" + gallery + ", " + "license=" + license + ", " + "published=" + published + ", " + "updated=" + updated + ", " + "followers=" + followers + ", " + "source=" + source + ", " + "issues=" + issues + ", " + "wiki=" + wiki + ", " + "discord=" + discord + ", " + "releases=" + releases + "]"; }
	}

	private static final String API = "https://api.modrinth.com/v2/";
	private static final long MAX_FILE = 1024L * 1024 * 1024;
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Map<String, Integer> PROGRESS = new ConcurrentHashMap<>();
	private static Map<String, JsonObject> installed;
	private static volatile String error;
	private static volatile boolean irisInstalled;

	private Modrinth() {}

	public static String error() { return error; }

	public static void clearError() { error = null; }

	/** Durum satırında gösterilecek hata (ör. launcher'ın reddettiği mod kurulumu). */
	public static void fail(String message) { error = message; }

	/** İndirme yüzdesi; indirilmiyorsa -1. */
	public static int progress(String id) { return PROGRESS.getOrDefault(id, -1); }

	private static String gameVersion() { return Platform.game().minecraftVersion(); }

	private static String enc(String s) { return Strings.urlEncode(s); }

	private static String userAgent() { return "PatronLauncher-PClient/" + Platform.game().modVersion(); }

	private static JsonElement getJson(String url) throws IOException {
		HttpURLConnection c = (HttpURLConnection) URI.create(url).toURL().openConnection();
		c.setConnectTimeout(8000);
		c.setReadTimeout(15_000);
		c.setRequestProperty("User-Agent", userAgent());
		try (InputStream in = c.getInputStream()) {
			return new JsonParser().parse(new String(Http.readUpTo(in, 8 * 1024 * 1024), StandardCharsets.UTF_8));
		} finally {
			c.disconnect();
		}
	}

	public static CompletableFuture<Page> search(Kind kind, String query, int offset) {
		return search(kind, query, offset, Strings.isBlank(query) ? "downloads" : "relevance", Lists.of());
	}

	private static JsonArray facet(String... values) {
		JsonArray group = new JsonArray();
		for (String value : values) group.add(new com.google.gson.JsonPrimitive(value));
		return group;
	}

	/** Her filtre grubunun içinde "herhangi biri", gruplar arasında "hepsi" geçerlidir (Modrinth facet kuralı). */
	public static CompletableFuture<Page> search(Kind kind, String query, int offset, String index, List<List<String>> filters) {
		return CompletableFuture.supplyAsync(() -> {
			try {
				JsonArray facets = new JsonArray();
				facets.add(facet("project_type:" + kind.type));
				facets.add(facet("versions:" + gameVersion()));
				if (kind == Kind.MOD) facets.add(facet("categories:" + modCategory(gameVersion())));
				for (List<String> group : filters) facets.add(facet(group.stream().map(c -> "categories:" + c).toArray(String[]::new)));
				JsonObject o = getJson(API + "search?limit=20&offset=" + offset + "&index=" + enc(index)
					+ "&query=" + enc(query) + "&facets=" + enc(facets.toString())).getAsJsonObject();
				List<Hit> hits = new ArrayList<>();
				for (JsonElement e : o.getAsJsonArray("hits")) {
					JsonObject h = e.getAsJsonObject();
					hits.add(new Hit(h.get("project_id").getAsString(), text(h, "title"), text(h, "author"), text(h, "description"), text(h, "icon_url"),
						number(h, "downloads"), number(h, "follows"), strings(h, h.has("display_categories") ? "display_categories" : "categories"), kind, text(h, "slug")));
				}
				return new Page(hits, o.get("total_hits").getAsInt());
			} catch (IOException e) {
				throw new IllegalStateException(e);
			}
		}, Async.io());
	}

	private static long number(JsonObject o, String key) {
		JsonElement e = o.get(key);
		return e == null || e.isJsonNull() ? 0 : e.getAsLong();
	}

	private static List<String> strings(JsonObject o, String key) {
		List<String> out = new ArrayList<>();
		JsonElement value = o.get(key);
		if (value instanceof JsonArray) for (JsonElement e : (JsonArray) value) out.add(e.getAsString());
		return out;
	}

	private static List<Release> releases(String project, String loaders, String extension) throws IOException {
		String url = API + "project/" + enc(project) + "/version?loaders=" + enc(loaders) + "&game_versions=" + enc("[\"" + gameVersion() + "\"]");
		List<Release> out = new ArrayList<>();
		for (JsonElement v : getJson(url).getAsJsonArray()) {
			JsonObject version = v.getAsJsonObject();
			JsonObject chosen = null;
			for (JsonElement f : version.getAsJsonArray("files")) {
				JsonObject o = f.getAsJsonObject();
				if (!text(o, "filename").endsWith(extension)) continue;
				if (chosen == null || o.get("primary").getAsBoolean()) chosen = o;
			}
			if (chosen == null) continue;
			Remote file = new Remote(text(chosen, "url"), text(chosen, "filename"), chosen.getAsJsonObject("hashes").get("sha512").getAsString(), chosen.get("size").getAsLong());
			out.add(new Release(text(version, "id"), text(version, "name"), text(version, "version_number"), text(version, "version_type"),
				shortDate(text(version, "date_published")), number(version, "downloads"), file));
		}
		return out;
	}

	private static String shortDate(String date) { return date.length() >= 10 ? date.substring(0, 10) : date; }

	/** Kimlikleri verilen modların liste bilgisi (İndirilenler sekmesi için; yazar bilgisi gelmez). */
	public static CompletableFuture<List<Hit>> projects(List<String> ids) {
		return CompletableFuture.supplyAsync(() -> {
			List<Hit> out = new ArrayList<>();
			if (ids.isEmpty()) return out;
			try {
				JsonArray query = new JsonArray();
				for (String id : ids) query.add(new com.google.gson.JsonPrimitive(id));
				for (JsonElement e : getJson(API + "projects?ids=" + enc(query.toString())).getAsJsonArray()) {
					JsonObject o = e.getAsJsonObject();
					out.add(new Hit(text(o, "id"), text(o, "title"), "", text(o, "description"), text(o, "icon_url"),
						number(o, "downloads"), number(o, "followers"), strings(o, "categories"), Kind.MOD, text(o, "slug")));
				}
				return out;
			} catch (IOException e) {
				throw new IllegalStateException(e);
			}
		}, Async.io());
	}

	/** Proje sayfası: açıklama, galeri, bağlantılar ve bu Minecraft sürümüne uyan dosyalar. */
	public static CompletableFuture<Project> project(Hit hit) {
		return CompletableFuture.supplyAsync(() -> {
			try {
				JsonObject o = getJson(API + "project/" + enc(hit.id)).getAsJsonObject();
				List<Shot> gallery = new ArrayList<>();
				for (JsonElement e : o.getAsJsonArray("gallery")) {
					JsonObject g = e.getAsJsonObject();
					gallery.add(new Shot(text(g, "url"), g.has("raw_url") ? text(g, "raw_url") : text(g, "url"), text(g, "title")));
				}
				JsonElement licenseJson = o.get("license");
				JsonObject l = licenseJson instanceof JsonObject ? (JsonObject) licenseJson : null;
				String license = l != null ? (text(l, "name").isEmpty() ? text(l, "id") : text(l, "name")) : "";
				return new Project(text(o, "body"), gallery, license, shortDate(text(o, "published")), shortDate(text(o, "updated")), number(o, "followers"),
					text(o, "source_url"), text(o, "issues_url"), text(o, "wiki_url"), text(o, "discord_url"), releases(hit.id, loaders(hit.kind, gameVersion()), hit.kind == Kind.MOD ? ".jar" : ".zip"));
			} catch (IOException e) {
				throw new IllegalStateException(e);
			}
		}, Async.io());
	}

	private static String text(JsonObject o, String key) {
		JsonElement e = o.get(key);
		return e == null || e.isJsonNull() ? "" : e.getAsString();
	}

	public static byte[] icon(String url) { return image(url, 64); }

	/** Görseller WebP olduğu için launcher PNG'ye çevirir; launcher kapalıysa gösterilmez. */
	public static byte[] image(String url, int size) {
		JsonObject body = new JsonObject();
		body.addProperty("url", url);
		body.addProperty("size", size);
		return Base64.getDecoder().decode(Bridge.post("/v1/image", body, 30_000).join().getAsJsonObject().get("png").getAsString());
	}

	/** Kararlı dosya varsa o, yoksa en yenisi. */
	private static Release latest(String project, String loaders, String extension) throws IOException {
		List<Release> list = releases(project, loaders, extension);
		if (list.isEmpty()) throw new IOException("Bu Minecraft sürümü için yayımlanmış dosya yok.");
		return list.stream().filter(r -> r.type.equals("release")).findFirst().orElse(list.get(0));
	}

	private static void download(Remote r, Path dir, String id) throws IOException, NoSuchAlgorithmException {
		URI uri = URI.create(r.url);
		if (!"https".equals(uri.getScheme()) || !"cdn.modrinth.com".equals(uri.getHost())) throw new IOException("Güvenilmeyen indirme adresi.");
		if (!r.file.matches("[^\\\\/:*?\"<>|]+") || r.file.startsWith(".")) throw new IOException("Geçersiz dosya adı.");
		if (r.size <= 0 || r.size > MAX_FILE) throw new IOException("Dosya boyutu geçersiz.");
		Files.createDirectories(dir);
		Path target = dir.resolve(r.file), temp = dir.resolve(r.file + ".part");
		MessageDigest digest = MessageDigest.getInstance("SHA-512");
		// Aynı dosya zaten duruyorsa (ör. silinmeyi bekliyordu) yeniden indirilmez.
		if (Files.isRegularFile(target) && Files.size(target) == r.size
			&& Strings.hex(digest.digest(Files.readAllBytes(target))).equalsIgnoreCase(r.sha512)) return;
		HttpURLConnection c = (HttpURLConnection) uri.toURL().openConnection();
		c.setConnectTimeout(10_000);
		c.setReadTimeout(30_000);
		c.setRequestProperty("User-Agent", userAgent());
		try (InputStream in = c.getInputStream(); OutputStream out = Files.newOutputStream(temp)) {
			byte[] buffer = new byte[64 * 1024];
			long total = 0;
			for (int n; (n = in.read(buffer)) > 0; ) {
				total += n;
				if (total > r.size) throw new IOException("Dosya beklenenden büyük.");
				digest.update(buffer, 0, n);
				out.write(buffer, 0, n);
				PROGRESS.put(id, (int) (total * 100 / r.size));
			}
		} catch (IOException e) {
			Files.deleteIfExists(temp);
			throw e;
		} finally {
			c.disconnect();
		}
		if (!Strings.hex(digest.digest()).equalsIgnoreCase(r.sha512)) {
			Files.deleteIfExists(temp);
			throw new IOException("Dosya doğrulanamadı (SHA-512 eşleşmiyor).");
		}
		Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
	}

	// ---------------- Kurulu paketler ----------------

	private static Path registry() { return Platform.configDir().resolve("pclient").resolve("modrinth.json"); }

	private static Path folder(Kind kind) { return Platform.game().gameDir().resolve(kind.folder); }

	private static synchronized Map<String, JsonObject> records() {
		if (installed != null) return installed;
		installed = new LinkedHashMap<>();
		try {
			if (Files.isRegularFile(registry()))
				for (java.util.Map.Entry<String, JsonElement> e : new JsonParser().parse(new String(Files.readAllBytes(registry()), StandardCharsets.UTF_8)).getAsJsonObject().entrySet())
					if (e.getValue() instanceof JsonObject) installed.put(e.getKey(), (JsonObject) e.getValue());
		} catch (IOException | RuntimeException e) {
			Platform.log().warn("modrinth.json okunamadı", e);
		}
		return installed;
	}

	private static synchronized void saveRecords() {
		JsonObject root = new JsonObject();
		records().forEach(root::add);
		try {
			Files.createDirectories(registry().getParent());
			Files.write(registry(), (GSON.toJson(root)).getBytes(StandardCharsets.UTF_8));
		} catch (IOException e) {
			Platform.log().warn("modrinth.json yazılamadı", e);
		}
	}

	/** Paket hâlâ klasördeyse dosya adını döner. */
	/** Oyuncunun klasöre kendisi koyduğu paketlerin kimlik öneki (Modrinth'te karşılığı bilinmez). */
	private static final String LOCAL = "local:";

	/** Modrinth'ten indirilmemiş, klasöre elle konmuş paket mi. */
	public static boolean local(String id) { return id.startsWith(LOCAL); }

	/** Kaynak paketi ve shader klasörlerindeki, buradan indirilmemiş paketler; İndirilenler listesinde onlar da görünür. */
	public static synchronized List<Hit> localHits() {
		List<Hit> out = new ArrayList<>();
		for (Kind kind : new Kind[] { Kind.SHADER, Kind.RESOURCE }) {
			java.util.Set<String> known = new java.util.HashSet<>();
			for (JsonObject o : records().values()) if (text(o, "kind").equals(kind.name())) known.add(text(o, "file"));
			try (java.util.stream.Stream<Path> files = Files.list(folder(kind))) {
				files.sorted().forEach(p -> {
					String name = p.getFileName().toString();
					boolean zip = name.toLowerCase(java.util.Locale.ROOT).endsWith(".zip");
					if (known.contains(name) || !(zip || Files.isDirectory(p) && Files.exists(p.resolve(kind == Kind.SHADER ? "shaders" : "pack.mcmeta")))) return;
					out.add(new Hit(LOCAL + kind.name() + ":" + name, zip ? name.substring(0, name.length() - 4) : name, "", "", "", 0, 0, Lists.of(), kind));
				});
			} catch (IOException missing) {
				// Klasör henüz yok: elle eklenmiş paket de yok.
			}
		}
		return out;
	}

	public static synchronized String installedFile(String id) {
		if (local(id)) {
			String[] parts = id.split(":", 3);
			return Files.exists(folder(Kind.valueOf(parts[1])).resolve(parts[2])) ? parts[2] : null;
		}
		JsonObject o = records().get(id);
		if (o == null || id.startsWith(DELETED)) return null;
		String file = text(o, "file");
		Kind kind = Kind.valueOf(text(o, "kind"));
		return Files.isRegularFile(folder(kind).resolve(file)) ? file : null;
	}

	public static synchronized List<Hit> installedHits() {
		List<Hit> out = new ArrayList<>();
		for (Map.Entry<String, JsonObject> e : records().entrySet()) {
			if (installedFile(e.getKey()) == null) continue;
			JsonObject o = e.getValue();
			out.add(new Hit(e.getKey(), text(o, "title"), text(o, "author"), text(o, "description"), text(o, "icon"), 0, 0, Lists.of(), Kind.valueOf(text(o, "kind"))));
		}
		return out;
	}

	/** Kurulu dosyanın Modrinth sürüm kimliği; eski kayıtlarda boş. */
	public static synchronized String installedVersion(String id) {
		JsonObject o = records().get(id);
		return o == null || installedFile(id) == null ? "" : text(o, "version");
	}

	/** Kurulu dosyanın okunabilir sürüm numarası (ör. "1.4.2"); eski kayıtlarda boş. */
	public static synchronized String installedNumber(String id) {
		JsonObject o = records().get(id);
		return o == null ? "" : text(o, "number");
	}

	/** Paketin indirildiği an (epoch ms). Eski kayıtlarda dosyanın değişme zamanı kullanılır. */
	public static synchronized long installedAt(String id) {
		JsonObject o = records().get(id);
		if (o == null) return 0;
		long at = number(o, "installed");
		if (at > 0) return at;
		try {
			return Files.getLastModifiedTime(folder(Kind.valueOf(text(o, "kind"))).resolve(text(o, "file"))).toMillis();
		} catch (IOException | RuntimeException e) {
			return 0;
		}
	}

	public static synchronized boolean favorite(String id) {
		JsonObject o = records().get(id);
		return o != null && o.has("favorite") && o.get("favorite").getAsBoolean();
	}

	/** Yalnızca indirilmiş paketler favorilenebilir; durum modrinth.json'a yazılır. */
	public static synchronized void toggleFavorite(String id) {
		JsonObject o = records().get(id);
		if (o == null) return;
		if (favorite(id)) o.remove("favorite");
		else o.addProperty("favorite", true);
		saveRecords();
	}

	public static CompletableFuture<Void> install(Hit hit) { return install(hit, null); }

	/** Belirli bir sürümü (null ise en güncel kararlıyı) kurar; önceki sürümün dosyası kaldırılır. */
	public static CompletableFuture<Void> install(Hit hit, Release release) {
		if (progress(hit.id) >= 0) return CompletableFuture.completedFuture(null);
		PROGRESS.put(hit.id, 0);
		error = null;
		return CompletableFuture.runAsync(() -> {
			try {
				// Shader'ın çalışmadığı sürümde hiçbir dosya indirilmez.
				if (hit.kind == Kind.SHADER && !shadersSupported()) throw new IOException(L.t("modrinth.shadersUnsupported", gameVersion()));
				Release chosen = release != null ? release : latest(hit.id, loaders(hit.kind, gameVersion()), ".zip");
				Remote remote = chosen.file;
				String previous = installedFile(hit.id);
				boolean waiting = forget(hit.kind, remote.file);
				try {
					download(remote, folder(hit.kind), hit.id);
				} catch (IOException e) {
					if (waiting) discard(hit.kind, remote.file);
					throw e;
				}
				if (previous != null && !previous.equals(remote.file)) discard(hit.kind, previous);
				JsonObject o = new JsonObject();
				o.addProperty("file", remote.file);
				o.addProperty("version", chosen.id);
				o.addProperty("number", chosen.number);
				o.addProperty("installed", System.currentTimeMillis());
				o.addProperty("kind", hit.kind.name());
				o.addProperty("title", hit.title);
				o.addProperty("author", hit.author);
				o.addProperty("description", hit.description);
				o.addProperty("icon", hit.icon);
				synchronized (Modrinth.class) {
					// Güncellemede favori işareti korunur.
					if (favorite(hit.id)) o.addProperty("favorite", true);
					records().put(hit.id, o);
					saveRecords();
				}
			} catch (IOException | NoSuchAlgorithmException | RuntimeException e) {
				error = e.getMessage();
				throw new IllegalStateException(e);
			} finally {
				PROGRESS.remove(hit.id);
			}
		}, Async.io());
	}

	/** Silinmeyi bekleyen dosya kayıtlarının öneki. */
	private static final String DELETED = "deleted:";

	private static String deletedKey(Kind kind, String file) { return DELETED + kind.name() + ":" + file; }

	/** Buradan indirilmiş paket kaldırılabilir mi (elle eklenen dosyalara dokunulmaz). */
	public static boolean removable(String id) { return !local(id) && installedFile(id) != null && progress(id) < 0; }

	/**
	 * Paketi kapatır ve dosyasını siler. Oyun dosyayı hâlâ açık tutuyorsa (Windows silmeye izin vermez)
	 * kısa süre yeniden denenir; yine olmazsa oyunun sonraki açılışında silinir. Listeden hemen çıkar.
	 */
	public static CompletableFuture<Void> remove(Hit hit) {
		String file = installedFile(hit.id);
		if (file == null || !removable(hit.id)) return CompletableFuture.completedFuture(null);
		if (hit.kind == Kind.RESOURCE && resourceActive(file)) toggleResource(file);
		else if (hit.kind == Kind.SHADER && shaderActive(file)) toggleShader(file);
		if (hit.kind == Kind.RESOURCE) Platform.game().releaseResourcePack(packId(file));
		synchronized (Modrinth.class) {
			records().remove(hit.id);
			discard(hit.kind, file);
		}
		return CompletableFuture.runAsync(() -> {
			for (int i = 0; i < 20 && !sweep(); i++) {
				try {
					Thread.sleep(500);
				} catch (InterruptedException e) {
					Thread.currentThread().interrupt();
					return;
				}
			}
		}, Async.io());
	}

	/** Dosyayı siler; silinemezse beklemeye alır. */
	private static synchronized void discard(Kind kind, String file) {
		JsonObject o = new JsonObject();
		o.addProperty("file", file);
		o.addProperty("kind", kind.name());
		records().put(deletedKey(kind, file), o);
		if (!sweep()) saveRecords();
	}

	/** Dosya yeniden indiriliyor: silme bekliyorsa vazgeçilir. */
	private static synchronized boolean forget(Kind kind, String file) {
		boolean waiting = records().remove(deletedKey(kind, file)) != null;
		if (waiting) saveRecords();
		return waiting;
	}

	/** Bekleyen silmeleri dener; hepsi bittiyse true. Oyun açılırken de çağrılır. */
	public static synchronized boolean sweep() {
		boolean changed = false, done = true;
		for (java.util.Iterator<Map.Entry<String, JsonObject>> it = records().entrySet().iterator(); it.hasNext(); ) {
			Map.Entry<String, JsonObject> e = it.next();
			if (!e.getKey().startsWith(DELETED)) continue;
			try {
				Files.deleteIfExists(folder(Kind.valueOf(text(e.getValue(), "kind"))).resolve(text(e.getValue(), "file")));
				it.remove();
				changed = true;
			} catch (IOException | RuntimeException locked) {
				done = false;
			}
		}
		if (changed) saveRecords();
		return done;
	}

	/** Testler için: kayıtlar diskten yeniden okunur. */
	static synchronized void reload() { installed = null; }

	// ---------------- Etkinleştirme ----------------

	private static String packId(String file) { return "file/" + file; }

	public static boolean resourceActive(String file) {
		return Platform.game().resourcePackActive(packId(file));
	}

	/** Kaynak paketini açar/kapatır ve kaynakları oyunda hemen yeniden yükler. */
	public static void toggleResource(String file) {
		String id = packId(file);
		if (!Platform.game().toggleResourcePack(id)) error = id;
	}

	/** Bu Minecraft sürümünde shader kullanılabilir mi (Iris 1.16.5'ten eski sürümlere çıkmadı). */
	public static boolean shadersSupported() { return shadersSupported(Platform.game().minecraftVersion()); }

	public static boolean shadersSupported(String minecraft) {
		String[] parts = minecraft.split("\\.");
		return !parts[0].equals("1") || parts.length < 2 || Integer.parseInt(parts[1]) >= 16;
	}

	public static boolean irisLoaded() { return Platform.game().isModLoaded("iris"); }

	public static boolean sodiumLoaded() { return Platform.game().isModLoaded("sodium"); }

	/** Iris indirildi, etkinleşmesi için oyun yeniden başlatılmalı. */
	public static boolean irisInstalled() { return irisInstalled; }

	/**
	 * Iris'i launcher kurar: Iris'in istediği Sodium sürümünü de birlikte getirir ve ikisini doğrular.
	 * Modlar burada doğrudan indirilmez; uyumsuz bir Iris oyunun açılmasını engelliyordu.
	 */
	public static void installIris() {
		if (progress("iris") >= 0) return;
		PROGRESS.put("iris", 0);
		error = null;
		Bridge.post("/v1/iris/install", null, 180_000).whenComplete((reply, failure) -> {
			PROGRESS.remove("iris");
			if (failure == null) irisInstalled = true;
			else error = Bridge.message(failure) == null ? L.t("modrinth.launcherNeeded") : Bridge.message(failure);
		});
	}

	// Iris derleme bağımlılığı değildir; yüklüyse herkese açık API'si yansımayla kullanılır.
	private static Object irisConfig() throws ReflectiveOperationException {
		return Class.forName("net.irisshaders.iris.Iris").getMethod("getIrisConfig").invoke(null);
	}

	public static boolean shaderActive(String file) {
		if (!irisLoaded()) return false;
		try {
			Object config = irisConfig();
			boolean enabled = (boolean) config.getClass().getMethod("areShadersEnabled").invoke(config);
			Optional<?> name = (Optional<?>) config.getClass().getMethod("getShaderPackName").invoke(config);
			return enabled && name.isPresent() && file.equals(name.get());
		} catch (ReflectiveOperationException e) {
			return false;
		}
	}

	/** Shader paketini uygular ya da kapatır; dünya içindeyse de hemen değişir. */
	public static void toggleShader(String file) {
		try {
			boolean active = shaderActive(file);
			Object config = irisConfig();
			if (!active) config.getClass().getMethod("setShaderPackName", String.class).invoke(config, file);
			config.getClass().getMethod("setShadersEnabled", boolean.class).invoke(config, !active);
			config.getClass().getMethod("save").invoke(config);
			Class.forName("net.irisshaders.iris.Iris").getMethod("reload").invoke(null);
		} catch (ReflectiveOperationException e) {
			Platform.log().warn("Shader değiştirilemedi", e);
			error = e.getCause() != null ? e.getCause().getMessage() : e.getMessage();
		}
	}
}
