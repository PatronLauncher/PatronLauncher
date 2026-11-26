package com.patron.pclient.platform;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/** Java 8'de çalışan küçük HTTP istemcisi (HttpURLConnection). Ağ hatasında ve zaman aşımında durum -1'dir. */
public final class Http {
	public static final class Response {
		public final int status;
		public final String body;

		public Response(int status, String body) {
			this.status = status;
			this.body = body;
		}

		public boolean ok() { return status >= 200 && status < 300; }
	}

	private Http() {}

	public static Response get(String url, Map<String, String> headers, int timeoutMs) {
		return request("GET", url, null, headers, timeoutMs, timeoutMs);
	}

	public static Response post(String url, String json, Map<String, String> headers, int timeoutMs) {
		return request("POST", url, json, headers, timeoutMs, timeoutMs);
	}

	/** Gövde (varsa) UTF-8 JSON olarak gönderilir; yanıt gövdesi hata kodunda da okunur. */
	public static Response request(String method, String url, String body, Map<String, String> headers, int connectTimeoutMs, int readTimeoutMs) {
		HttpURLConnection c = null;
		try {
			c = (HttpURLConnection) new URL(url).openConnection();
			c.setRequestMethod(method);
			c.setConnectTimeout(connectTimeoutMs);
			c.setReadTimeout(readTimeoutMs);
			c.setUseCaches(false);
			if (headers != null) for (Map.Entry<String, String> h : headers.entrySet()) c.setRequestProperty(h.getKey(), h.getValue());
			if (body != null) {
				byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
				c.setDoOutput(true);
				c.setFixedLengthStreamingMode(bytes.length);
				if (headers == null || !headers.containsKey("Content-Type")) c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
				try (OutputStream out = c.getOutputStream()) {
					out.write(bytes);
				}
			}
			int status = c.getResponseCode();
			try (InputStream in = status < 400 ? c.getInputStream() : c.getErrorStream()) {
				return new Response(status, in == null ? "" : new String(readAll(in), StandardCharsets.UTF_8));
			}
		} catch (IOException | RuntimeException e) {
			return new Response(-1, "");
		} finally {
			if (c != null) c.disconnect();
		}
	}

	/** InputStream.readNBytes(max) (Java 11) karşılığı: en çok max bayt okur. */
	public static byte[] readUpTo(InputStream in, int max) throws IOException {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		byte[] buf = new byte[8192];
		for (int n; out.size() < max && (n = in.read(buf, 0, Math.min(buf.length, max - out.size()))) > 0; ) out.write(buf, 0, n);
		return out.toByteArray();
	}

	/** InputStream.readAllBytes (Java 9) karşılığı. */
	public static byte[] readAll(InputStream in) throws IOException {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		byte[] buf = new byte[8192];
		for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
		return out.toByteArray();
	}
}
