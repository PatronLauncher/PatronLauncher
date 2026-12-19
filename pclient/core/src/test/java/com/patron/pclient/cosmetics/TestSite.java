package com.patron.pclient.cosmetics;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.patron.pclient.platform.Http;
import com.patron.pclient.platform.Platform;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentSkipListMap;
import java.util.concurrent.CopyOnWriteArrayList;
import javax.imageio.ImageIO;

/** Sitenin kozmetik adreslerinin küçük taklidi: aynı yollar, içerik özetiyle adlandırılan dosyalar. */
final class TestSite implements AutoCloseable {
	final String url;
	/** Sorulan UUID'ler, sırasıyla. */
	final List<String> asked = new CopyOnWriteArrayList<>();
	/** Son sorguda bildirilen sunucu özetleri. */
	volatile String at;
	/** Launcher'a gelen son bildirim (yol ve gövde); signedIn false iken launcher'da PatronLauncher oturumu yoktur. */
	volatile JsonObject report;
	volatile boolean signedIn = true;
	/** true: dosyalar bozuk gönderilir. */
	volatile boolean damage;
	/** Hesabın gardırobu: kozmetik → takılı mı. Katalog her zaman cape, wings ve hat'tir; wings satılıktır. */
	final Map<String, Boolean> wardrobe = new ConcurrentSkipListMap<>();
	/** Gardıroba gelen değişiklikler ("equip hat"), sırasıyla. */
	final List<String> changes = new CopyOnWriteArrayList<>();
	/** Bildirilen emote'lar ("friendly-wave <uuid>", "stop <uuid>"), sırasıyla. */
	final List<String> emotes = new CopyOnWriteArrayList<>();
	/** true: site gardırop değişikliklerini reddeder. */
	volatile boolean refuse;
	private final Map<String, String> worn = new ConcurrentHashMap<>();
	private final Map<String, byte[]> files = new ConcurrentHashMap<>();
	private final HttpServer server;

	TestSite() throws IOException {
		server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.createContext("/api/cosmetics/players", ex -> {
			String[] query = ex.getRequestURI().getQuery().split("&at=", -1);
			String[] ids = query[0].substring("uuids=".length()).split(",");
			at = query[1];
			asks++;
			asked.addAll(Arrays.asList(ids));
			StringBuilder out = new StringBuilder();
			for (String id : ids) if (worn.containsKey(id)) out.append(out.length() == 0 ? "" : ",").append('"').append(id).append("\":").append(worn.get(id));
			send(ex, ("{\"players\":{" + out + "}}").getBytes(StandardCharsets.UTF_8));
		});
		server.createContext("/api/cosmetics/file/", ex -> {
			byte[] bytes = files.get(ex.getRequestURI().getPath()).clone();
			if (damage) bytes[0]++;
			send(ex, bytes);
		});
		// Launcher köprüsü: hesabın kendi kozmetikleri ("own").
		server.createContext("/v1/social/api", ex -> {
			JsonObject request = new JsonParser().parse(new String(Http.readAll(ex.getRequestBody()), StandardCharsets.UTF_8)).getAsJsonObject();
			if (signedIn && request.get("path").getAsString().startsWith("/api/cosmetics/me")) {
				me(ex, request);
				return;
			}
			if (signedIn && request.get("path").getAsString().equals("/api/cosmetics/emote")) {
				JsonObject body = request.getAsJsonObject("body");
				emotes.add((body.get("id").isJsonNull() ? "stop" : body.get("id").getAsString()) + " " + body.get("uuid").getAsString());
				send(ex, "{\"ok\":true}".getBytes(StandardCharsets.UTF_8));
				return;
			}
			report = request;
			send(ex, signedIn ? 200 : 400, (signedIn ? "{\"items\":" + worn.getOrDefault("own", "[]") + "}" : "{\"error\":\"NOT_SIGNED_IN\"}").getBytes(StandardCharsets.UTF_8));
		});
		server.createContext("/api/cosmetics/catalog", ex -> send(ex, ("{\"items\":[" + item("cape") + "," + item("wings") + "," + item("hat") + "]}").getBytes(StandardCharsets.UTF_8)));
		server.start();
		Path dir = Platform.game().gameDir().resolve("pclient");
		Files.createDirectories(dir);
		Files.write(dir.resolve("bridge.json"), ("{\"port\":" + server.getAddress().getPort() + ",\"token\":\"t\"}").getBytes(StandardCharsets.UTF_8));
		url = "http://127.0.0.1:" + server.getAddress().getPort();
	}

	/** Sitenin /api/cosmetics/me adresi: listeler, takar, çıkarır, ücretsiz olanı ekler. */
	private void me(HttpExchange ex, JsonObject request) throws IOException {
		if (request.get("method").getAsString().equals("POST")) {
			JsonObject body = request.getAsJsonObject("body");
			String action = body.get("action").getAsString(), id = body.get("id").getAsString();
			changes.add(action + " " + id);
			if (refuse) {
				send(ex, 400, "{\"error\":\"UNAVAILABLE\"}".getBytes(StandardCharsets.UTF_8));
				return;
			}
			wardrobe.put(id, action.equals("equip"));
		}
		StringBuilder out = new StringBuilder();
		for (Map.Entry<String, Boolean> e : wardrobe.entrySet()) {
			String json = item(e.getKey());
			out.append(out.length() == 0 ? "" : ",").append(json, 0, json.length() - 1).append(",\"equipped\":").append(e.getValue()).append('}');
		}
		send(ex, ("{\"owned\":[" + out + "]}").getBytes(StandardCharsets.UTF_8));
	}

	private static void send(HttpExchange ex, byte[] body) throws IOException { send(ex, 200, body); }

	private static void send(HttpExchange ex, int status, byte[] body) throws IOException {
		ex.sendResponseHeaders(status, body.length);
		try (OutputStream out = ex.getResponseBody()) {
			out.write(body);
		}
	}

	/** "hat.json", "wings.json" ya da bir dokunun adresi. */
	String file(String name) throws IOException {
		byte[] bytes;
		if (name.endsWith(".json")) {
			try (InputStream in = TestSite.class.getResourceAsStream("/cosmetics/" + (name.equals("hat.json") ? "star-crown" : name.equals("aura.json") ? "rune-circle" : name.equals("pet.json") ? "ember-fox" : name.equals("emote.json") ? "friendly-wave" : name.equals("dance.json") ? "victory-dance" : "phoenix-wings") + ".json")) {
				bytes = Http.readAll(in);
			}
		} else {
			BufferedImage image = new BufferedImage(64, 32, BufferedImage.TYPE_INT_ARGB);
			image.setRGB(0, 0, name.hashCode());
			ByteArrayOutputStream out = new ByteArrayOutputStream();
			ImageIO.write(image, "png", out);
			bytes = out.toByteArray();
		}
		try {
			StringBuilder path = new StringBuilder("/api/cosmetics/file/");
			byte[] hash = MessageDigest.getInstance("SHA-256").digest(bytes);
			for (int i = 0; i < 16; i++) path.append(String.format("%02x", hash[i]));
			path.append(name.substring(name.lastIndexOf('.')));
			files.put(path.toString(), bytes);
			return path.toString();
		} catch (GeneralSecurityException e) {
			throw new IOException(e);
		}
	}

	/** Launcher'daki PatronLauncher hesabına kozmetik takar. */
	void wearOwn(String... slots) { wear("own", slots); }

	/** Oyuncu sorgularının sayısı. */
	volatile int asks;

	/** Oyuncuya kozmetik takar. Slotlar: cape (yalnızca doku), wings, hat (parlayan katmanlı), aura, pet. */
	void wear(UUID id, String... slots) { wear(id.toString().replace("-", ""), slots); }

	private void wear(String id, String... slots) {
		StringBuilder out = new StringBuilder();
		try {
			for (String slot : slots) out.append(out.length() == 0 ? "" : ",").append(item(slot));
		} catch (IOException e) {
			throw new IllegalStateException(e);
		}
		worn.put(id, "[" + out + "]");
	}

	/** Katalog kaydı; kimliği yuvasıyla aynıdır. */
	private String item(String slot) throws IOException {
		if (slot.equals("emote") || slot.equals("dance")) return "{\"id\":\"" + slot + "\",\"slot\":\"emote\",\"name\":\"The " + slot + "\",\"acquire\":\"free\",\"popular\":null,\"pack\":\"" + file(slot + ".json") + "\",\"texture\":\"\",\"emissive\":null}";
		String pack = slot.equals("cape") ? "null" : '"' + file(slot + ".json") + '"';
		String glow = slot.equals("hat") ? '"' + file("glow.png") + '"' : "null";
		return "{\"id\":\"" + slot + "\",\"slot\":\"" + slot + "\",\"name\":\"The " + slot + "\",\"rarity\":\"epic\",\"acquire\":\"" + (slot.equals("wings") ? "sale" : "free")
			+ "\",\"popular\":null,\"pack\":" + pack + ",\"texture\":\"" + file(slot + ".png") + "\",\"emissive\":" + glow + "}";
	}

	@Override public void close() { server.stop(0); }
}
