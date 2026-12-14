package com.patron.pclient.bridge;

import com.patron.pclient.platform.Platform;
import com.sun.net.httpserver.HttpServer;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/** Testlerde launcher köprüsü: her yol için sabit bir yanıt verir, gelen gövdeleri ve istek sayısını tutar. */
final class FakeBridge implements AutoCloseable {
	final Map<String, String> bodies = new ConcurrentHashMap<>();
	final Map<String, AtomicInteger> hits = new ConcurrentHashMap<>();
	private final HttpServer server;

	FakeBridge() throws IOException {
		server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.start();
		Path dir = Platform.game().gameDir().resolve("pclient");
		Files.createDirectories(dir);
		Files.write(dir.resolve("bridge.json"),
			("{\"port\":" + server.getAddress().getPort() + ",\"token\":\"t\"}").getBytes(StandardCharsets.UTF_8));
	}

	/** path isteğine status koduyla reply gönderir. */
	FakeBridge on(String path, int status, String reply) {
		hits.put(path, new AtomicInteger());
		server.createContext(path, ex -> {
			hits.get(path).incrementAndGet();
			bodies.put(path, read(ex.getRequestBody()));
			byte[] body = replies.getOrDefault(path, reply).getBytes(StandardCharsets.UTF_8);
			ex.sendResponseHeaders(status, body.length);
			try (OutputStream out = ex.getResponseBody()) {
				out.write(body);
			}
		});
		return this;
	}

	private final Map<String, String> replies = new ConcurrentHashMap<>();

	/** path'in bundan sonraki yanıtını değiştirir. */
	void reply(String path, String reply) { replies.put(path, reply); }

	int hits(String path) { return hits.get(path).get(); }

	private static String read(InputStream in) throws IOException {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		byte[] buf = new byte[1024];
		for (int n; (n = in.read(buf)) > 0;) out.write(buf, 0, n);
		return new String(out.toByteArray(), StandardCharsets.UTF_8);
	}

	/** Koşul gerçekleşene kadar (en çok 5 sn) bekler. */
	static void await(java.util.function.BooleanSupplier done) throws InterruptedException {
		for (int i = 0; i < 500 && !done.getAsBoolean(); i++) Thread.sleep(10);
	}

	@Override public void close() { server.stop(0); }
}
