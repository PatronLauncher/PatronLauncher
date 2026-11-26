package com.patron.pclient.platform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.sun.net.httpserver.HttpServer;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Java 8 HTTP katmanı: UTF-8 gövde, hata kodunda gövde okunur, zaman aşımında durum -1. */
class HttpTest {
	private HttpServer server;
	private String base;

	@BeforeEach
	void start() throws Exception {
		server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.createContext("/echo", ex -> {
			byte[] body = Http.readAll(ex.getRequestBody());
			ex.sendResponseHeaders(200, body.length);
			try (OutputStream out = ex.getResponseBody()) {
				out.write(body);
			}
		});
		server.createContext("/limited", ex -> {
			byte[] body = "{\"code\":\"RATE_LIMITED\"}".getBytes(StandardCharsets.UTF_8);
			ex.sendResponseHeaders(429, body.length);
			try (OutputStream out = ex.getResponseBody()) {
				out.write(body);
			}
		});
		server.createContext("/slow", ex -> {
			try {
				Thread.sleep(2000);
			} catch (InterruptedException ignored) {}
			ex.sendResponseHeaders(200, -1);
			ex.close();
		});
		server.start();
		base = "http://127.0.0.1:" + server.getAddress().getPort();
	}

	@AfterEach
	void stop() { server.stop(0); }

	@Test
	void utf8BodyRoundTrip() {
		Http.Response r = Http.post(base + "/echo", "{\"m\":\"ğüşİ\"}", Collections.<String, String>emptyMap(), 2000);
		assertEquals(200, r.status);
		assertEquals("{\"m\":\"ğüşİ\"}", r.body);
	}

	@Test
	void statusAndBodyOnError() {
		Http.Response r = Http.get(base + "/limited", Collections.<String, String>emptyMap(), 2000);
		assertEquals(429, r.status);
		assertEquals("{\"code\":\"RATE_LIMITED\"}", r.body);
	}

	@Test
	void timeoutGivesMinusOne() {
		Http.Response r = Http.get(base + "/slow", Collections.<String, String>emptyMap(), 300);
		assertEquals(-1, r.status);
	}
}
