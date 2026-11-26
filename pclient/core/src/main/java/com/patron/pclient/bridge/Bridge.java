package com.patron.pclient.bridge;

import com.patron.pclient.platform.Async;
import com.patron.pclient.platform.Http;
import com.patron.pclient.platform.Platform;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;

/**
 * Launcher köprüsü istemcisi. Launcher, oyun klasörüne her açılışta yeni bir port ve parola yazar;
 * dosya her istekte okunur, böylece launcher yeniden açılsa da oyun bağlantıyı kendiliğinden bulur.
 * Tüm istekler arka plan iş parçacığında çalışır.
 */
public final class Bridge {
	public static final class BridgeException extends RuntimeException {
		public final boolean unreachable;

		BridgeException(String message, boolean unreachable) {
			super(message);
			this.unreachable = unreachable;
		}
	}

	private static final class Endpoint {
		private final int port;
		private final String token;

		public Endpoint(int port, String token) {
			this.port = port;
			this.token = token;
		}

		public int port() { return port; }

		public String token() { return token; }

		@Override public boolean equals(Object o) {
			if (this == o) return true;
			if (!(o instanceof Endpoint)) return false;
			Endpoint other = (Endpoint) o;
			return java.util.Objects.equals(port, other.port) && java.util.Objects.equals(token, other.token);
		}

		@Override public int hashCode() { return java.util.Objects.hash(port, token); }

		@Override public String toString() { return "Endpoint[" + "port=" + port + ", " + "token=" + token + "]"; }
	}

	private Bridge() {}

	private static Path file() {
		return Platform.game().gameDir().resolve("pclient").resolve("bridge.json");
	}

	private static Endpoint endpoint() {
		try {
			JsonObject o = new JsonParser().parse(new String(Files.readAllBytes(file()), StandardCharsets.UTF_8)).getAsJsonObject();
			return new Endpoint(o.get("port").getAsInt(), o.get("token").getAsString());
		} catch (IOException | RuntimeException e) {
			throw new BridgeException("launcher", true);
		}
	}

	private static JsonElement request(String method, String path, JsonObject body, int timeoutMs) {
		Endpoint endpoint = endpoint();
		HttpURLConnection c = null;
		try {
			c = (HttpURLConnection) URI.create("http://127.0.0.1:" + endpoint.port + path).toURL().openConnection();
			c.setRequestMethod(method);
			c.setConnectTimeout(1500);
			c.setReadTimeout(timeoutMs);
			c.setUseCaches(false);
			c.setRequestProperty("Authorization", "Bearer " + endpoint.token);
			if (body != null) {
				byte[] bytes = body.toString().getBytes(StandardCharsets.UTF_8);
				c.setDoOutput(true);
				c.setFixedLengthStreamingMode(bytes.length);
				c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
				try (OutputStream out = c.getOutputStream()) {
					out.write(bytes);
				}
			}
			int status = c.getResponseCode();
			try (InputStream in = status < 400 ? c.getInputStream() : c.getErrorStream()) {
				String text = in == null ? "" : new String(Http.readAll(in), StandardCharsets.UTF_8);
				JsonElement json = text.isEmpty() ? JsonNull.INSTANCE : new JsonParser().parse(text);
				if (status >= 400) {
					boolean withMessage = json.isJsonObject() && json.getAsJsonObject().has("error");
					throw new BridgeException(withMessage ? json.getAsJsonObject().get("error").getAsString() : "HTTP " + status, status == 403);
				}
				return json;
			}
		} catch (IOException | IllegalStateException e) {
			throw new BridgeException("launcher", true);
		} finally {
			if (c != null) c.disconnect();
		}
	}

	public static CompletableFuture<JsonElement> get(String path) {
		return CompletableFuture.supplyAsync(() -> request("GET", path, null, 15_000), Async.io());
	}

	public static CompletableFuture<JsonElement> post(String path, JsonObject body, int timeoutMs) {
		return CompletableFuture.supplyAsync(() -> request("POST", path, body == null ? new JsonObject() : body, timeoutMs), Async.io());
	}

	/** Bir iş zincirinden çıkan hatanın oyuncuya gösterilecek metni; launcher kapalıysa null. */
	public static String message(Throwable t) {
		while (t.getCause() != null && !(t instanceof BridgeException)) t = t.getCause();
		return t instanceof BridgeException && ((BridgeException) t).unreachable ? null : t.getMessage();
	}
}
