package com.patron.pclient.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.patron.pclient.platform.FakeGame;
import com.patron.pclient.platform.Platform;
import com.sun.net.httpserver.HttpServer;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

/** Köprü, launcher'ın oyun klasörüne yazdığı bridge.json'daki port ve parolayla istek yapar. */
class BridgeTest {
	@Test
	void requestsCarryTheLauncherToken() throws Exception {
		AtomicReference<String> auth = new AtomicReference<>();
		HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.createContext("/v1/ping", ex -> {
			auth.set(ex.getRequestHeaders().getFirst("Authorization"));
			byte[] body = "{\"ok\":true}".getBytes(StandardCharsets.UTF_8);
			ex.sendResponseHeaders(200, body.length);
			try (OutputStream out = ex.getResponseBody()) {
				out.write(body);
			}
		});
		server.start();
		try {
			FakeGame.install();
			Path dir = Platform.game().gameDir().resolve("pclient");
			Files.createDirectories(dir);
			Files.write(dir.resolve("bridge.json"),
				("{\"port\":" + server.getAddress().getPort() + ",\"token\":\"tok123\"}").getBytes(StandardCharsets.UTF_8));
			JsonElement reply = Bridge.get("/v1/ping").get(5, TimeUnit.SECONDS);
			assertTrue(reply.getAsJsonObject().get("ok").getAsBoolean());
			assertEquals("Bearer tok123", auth.get());
		} finally {
			server.stop(0);
		}
	}
}
