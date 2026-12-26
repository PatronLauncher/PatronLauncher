package com.patron.pclient.builds;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.patron.pclient.bridge.Support;
import com.patron.pclient.platform.Async;
import com.patron.pclient.platform.Http;
import com.patron.pclient.platform.Platform;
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
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Hazır yapı kataloğu: liste, küçük yapılar, kart resimleri ve lisans metinleri tek bir zip'tedir. Siteden bir kez indirilir ve
 * launcher'ın bütün kurulumlarıyla paylaşılır. Büyük yapılar ayrı dosyadır: ilk açılışta iner, sonra internet gerekmez.
 * İnen her dosya yalnızca özeti tutuyorsa kullanılır.
 */
public final class Catalog {
	public enum State { LOADING, READY, FAILED }

	/** Katalogdaki yapı ve künyesi. */
	public static final class Entry {
		public final String id, name, category, author, pack, license, slug, url;
		public final int w, h, l, blocks;
		public final boolean top;
		/** Bu sürümde benzeriyle değişen ve atlanan blok sayısı. */
		public final int adapted, left;
		/** Zip'te olmayan büyük yapının dosya özeti; zip'tekilerde null. */
		public final String sha;

		Entry(JsonObject o, String version) {
			id = o.get("id").getAsString();
			name = o.get("name").getAsString();
			category = o.get("cat").getAsString();
			author = o.get("author").getAsString();
			pack = o.get("pack").getAsString();
			license = o.get("license").getAsString();
			slug = o.get("slug").getAsString();
			url = o.get("url").getAsString();
			JsonArray size = o.getAsJsonArray("size");
			w = size.get(0).getAsInt();
			h = size.get(1).getAsInt();
			l = size.get(2).getAsInt();
			blocks = o.get("blocks").getAsInt();
			top = o.get("top").getAsBoolean();
			JsonElement fit = o.getAsJsonObject("fit").get(version);
			adapted = fit == null ? 0 : fit.getAsJsonArray().get(0).getAsInt();
			left = fit == null ? 0 : fit.getAsJsonArray().get(1).getAsInt();
			sha = o.has("sha256") ? o.get("sha256").getAsString() : null;
			if (sha != null && !HASH.matcher(sha).matches()) throw new IllegalArgumentException("Katalog kaydı geçersiz: " + id);
			if (!SAFE.matcher(id).matches() || !SAFE.matcher(slug).matches() || !url.startsWith("https://")) throw new IllegalArgumentException("Katalog kaydı geçersiz: " + id);
		}

		/** Bu sürümde aynen duran blokların yüzdesi; tam uyanlarda 100. */
		public int fit() { return percent(blocks, adapted + left); }
	}

	private static final Pattern SAFE = Pattern.compile("[A-Za-z0-9_.-]{1,80}");
	private static final Pattern HASH = Pattern.compile("[0-9a-f]{64}");
	private static final Pattern FILE = Pattern.compile("catalog-[0-9a-f]{16}\\.zip");
	private static final String FOLDER = "/build-catalog/";
	private static final int MAX_BYTES = 64 * 1024 * 1024;

	private static State state;
	private static List<Entry> entries = Collections.emptyList();
	private static Path zip;

	private Catalog() {}

	/** Değişen blok varsa yüzde hiçbir zaman 100 görünmez. */
	static int percent(int blocks, int changed) {
		return changed == 0 ? 100 : Math.min(99, (int) (100L * (blocks - changed) / Math.max(1, blocks)));
	}

	public static State state() { return state == null ? State.LOADING : state; }

	public static List<Entry> entries() { return entries; }

	public static Entry byId(String id) {
		for (Entry e : entries) if (e.id.equals(id)) return e;
		return null;
	}

	/** Ana iş parçacığında: listeyi hazırlar (gerekirse indirir); hazırsa ya da sürüyorsa bir şey yapmaz. */
	public static void load() {
		if (state == State.LOADING || state == State.READY) return;
		state = State.LOADING;
		final String version = Platform.game().minecraftVersion();
		final Path dir = dir();
		Async.io(() -> {
			Path file = fetch(dir);
			return new Object[] { file, parse(new String(read(file, "list.json"), StandardCharsets.UTF_8), version) };
		}).whenComplete((result, failure) -> Platform.game().execute(() -> {
			if (failure != null) {
				Platform.log().warn("Yapı kataloğu açılamadı", failure);
				state = State.FAILED;
				return;
			}
			@SuppressWarnings("unchecked")
			List<Entry> list = (List<Entry>) result[1];
			zip = (Path) result[0];
			entries = list;
			state = State.READY;
		}));
	}

	/** PClient'ın bütün sürümleri aynı oyun klasöründe çalışır: katalog bir kez iner. */
	static Path dir() { return Platform.game().gameDir().resolve("pclient").resolve("builds"); }

	private static String site() { return System.getProperty("pclient.site", Support.website()).replaceAll("/+$", ""); }

	/** En yeni katalog dosyası. Site yanıt vermezse daha önce inen kullanılır. */
	private static Path fetch(Path dir) throws IOException {
		String site = site();
		JsonObject latest = null;
		if (!site.isEmpty()) {
			Http.Response r = Http.get(site + FOLDER + "catalog.json", null, 5_000);
			if (r.ok()) try {
				latest = new JsonParser().parse(r.body).getAsJsonObject();
			} catch (RuntimeException e) {
				Platform.log().warn("Katalog bilgisi okunamadı", e);
			}
		}
		if (latest != null) {
			String name = latest.get("file").getAsString(), hash = latest.get("sha256").getAsString();
			if (!FILE.matcher(name).matches() || !hash.startsWith(name.substring(8, 24))) throw new IOException("beklenmeyen katalog adresi");
			Path file = dir.resolve(name);
			if (Files.isRegularFile(file)) return file;
			try {
				download(site + FOLDER + name, hash, file);
				clean(dir, file);
				return file;
			} catch (IOException e) {
				Platform.log().warn("Yapı kataloğu indirilemedi", e);
			}
		}
		Path best = null;
		if (Files.isDirectory(dir)) try (java.util.stream.Stream<Path> s = Files.list(dir)) {
			for (Path p : (Iterable<Path>) s::iterator)
				if (FILE.matcher(p.getFileName().toString()).matches() && (best == null || Files.getLastModifiedTime(p).compareTo(Files.getLastModifiedTime(best)) > 0)) best = p;
		}
		if (best == null) throw new IOException("katalog yok");
		return best;
	}

	private static void download(String url, String hash, Path to) throws IOException {
		HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
		c.setConnectTimeout(5_000);
		c.setReadTimeout(20_000);
		byte[] bytes;
		try (InputStream in = c.getInputStream()) {
			bytes = Http.readUpTo(in, MAX_BYTES);
		} finally {
			c.disconnect();
		}
		if (!hash.equals(sha256(bytes))) throw new IOException("katalog dosyası bozuk");
		Files.createDirectories(to.getParent());
		Path part = Files.createTempFile(to.getParent(), "dl", ".part");
		Files.write(part, bytes);
		Files.move(part, to, StandardCopyOption.REPLACE_EXISTING);
	}

	/** Eski kataloglar silinir; başka bir oyun açık tutuyorsa sonraki sefere kalır. */
	private static void clean(Path dir, Path keep) throws IOException {
		try (java.util.stream.Stream<Path> s = Files.list(dir)) {
			for (Path p : (Iterable<Path>) s::iterator)
				if (FILE.matcher(p.getFileName().toString()).matches() && !p.equals(keep)) try {
					Files.delete(p);
				} catch (IOException ignored) {
					// Windows'ta açık dosya silinemez.
				}
		}
	}

	static String sha256(byte[] bytes) {
		try {
			StringBuilder hex = new StringBuilder();
			for (byte b : MessageDigest.getInstance("SHA-256").digest(bytes)) hex.append(String.format("%02x", b));
			return hex.toString();
		} catch (GeneralSecurityException e) {
			throw new IllegalStateException(e);
		}
	}

	static List<Entry> parse(String json, String version) {
		List<Entry> out = new ArrayList<>();
		Set<String> ids = new HashSet<>();
		for (JsonElement e : new JsonParser().parse(json).getAsJsonArray()) {
			Entry entry = new Entry(e.getAsJsonObject(), version);
			if (ids.add(entry.id)) out.add(entry);
		}
		// Öne çıkanlar önce; aynı gruptakiler katalogdaki sırasıyla.
		out.sort((a, b) -> Boolean.compare(b.top, a.top));
		return out;
	}

	private static byte[] read(Path file, String name) throws IOException {
		try (ZipFile z = new ZipFile(file.toFile())) {
			ZipEntry e = z.getEntry(name);
			if (e == null) throw new IOException("katalogda yok: " + name);
			try (InputStream in = z.getInputStream(e)) {
				return Http.readUpTo(in, MAX_BYTES);
			}
		}
	}

	/** Yapının kendisi (arka planda çağrılır). */
	public static Blueprint build(Entry e) throws IOException {
		return BuildFile.read(e.sha == null ? read(zip, "build/" + e.id + ".litematic") : Files.readAllBytes(large(dir().resolve("files"), site(), e.sha)));
	}

	/** Büyük yapının dosyası; daha önce indiyse diskteki kullanılır, bozulmuşsa yeniden iner. */
	static Path large(Path dir, String site, String sha) throws IOException {
		Path file = dir.resolve(sha + ".litematic");
		if (Files.isRegularFile(file) && sha.equals(sha256(Files.readAllBytes(file)))) return file;
		if (site.isEmpty()) throw new IOException("site adresi yok");
		download(site + FOLDER + "build/" + sha + ".litematic", sha, file);
		return file;
	}

	/** Kart resmi, JPEG (arka planda çağrılır). */
	public static byte[] picture(Entry e) throws IOException { return read(zip, "img/" + e.id + ".jpg"); }

	/** Lisans metnini bir dosyaya çıkarır (arka planda çağrılır). */
	public static Path license(Entry e) throws IOException {
		Path out = dir().resolve("licenses").resolve(e.slug + ".txt");
		Files.createDirectories(out.getParent());
		Files.write(out, read(zip, "license/" + e.slug + ".txt"));
		return out;
	}

	/** Kategoriler menüdeki sırasıyla, her birindeki yapı sayısıyla. */
	public static Map<String, Integer> categories() {
		Map<String, Integer> out = new java.util.LinkedHashMap<>();
		for (String c : CATEGORIES) out.put(c, 0);
		for (Entry e : entries) out.merge(e.category, 1, Integer::sum);
		return out;
	}

	private static final String[] CATEGORIES = { "house", "mansion", "hub", "arena", "castle", "tower", "village", "city", "asian", "temple", "ship", "island", "nature", "treehouse", "nether" };
}
