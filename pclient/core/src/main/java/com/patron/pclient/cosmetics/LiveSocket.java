package com.patron.pclient.cosmetics;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Locale;
import java.util.function.Consumer;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

/** Yalnızca dinleyen küçük WebSocket istemcisi (RFC 6455); Java 8'de hazırı yoktur. */
final class LiveSocket {
	private static final String MAGIC = "258EAFA5-E914-47DA-95CA-C5AB0DC85B11";
	private static final int TIMEOUT_MS = 10_000, MAX_MESSAGE = 16 * 1024, MAX_LINE = 4096;
	private static final long PING_MS = 30_000, SILENCE_MS = 75_000;
	private static final int TEXT = 1, CLOSE = 8, PING = 9, PONG = 10;

	private final URI uri;
	private final Consumer<String> onText;
	private final SecureRandom random = new SecureRandom();
	private volatile Socket socket;
	private volatile boolean closed, opened;
	private volatile long heard, pinged;

	/** uri: http(s) adresi; https ise bağlantı şifrelidir ve sunucunun sertifikası adıyla doğrulanır. */
	LiveSocket(URI uri, Consumer<String> onText) {
		this.uri = uri;
		this.onText = onText;
	}

	/** Bağlantı en az bir kez kuruldu mu. */
	boolean opened() { return opened; }

	/** Bağlanır ve kapanana kadar dinler (çağıran iş parçacığını tutar). */
	void run() throws IOException {
		boolean secure = "https".equals(uri.getScheme());
		int port = uri.getPort() > 0 ? uri.getPort() : secure ? 443 : 80;
		Socket plain = new Socket();
		socket = plain;
		try {
			// URI, IPv6 adresini köşeli ayraçla verir.
			String host = uri.getHost().replaceAll("[\\[\\]]", "");
			plain.connect(new InetSocketAddress(host, port), TIMEOUT_MS);
			plain.setSoTimeout(TIMEOUT_MS);
			if (secure) {
				SSLSocket ssl = (SSLSocket) ((SSLSocketFactory) SSLSocketFactory.getDefault()).createSocket(plain, host, port, true);
				SSLParameters rules = ssl.getSSLParameters();
				rules.setEndpointIdentificationAlgorithm("HTTPS");
				ssl.setSSLParameters(rules);
				socket = ssl;
				ssl.startHandshake();
			}
			DataInputStream in = new DataInputStream(new BufferedInputStream(socket.getInputStream()));
			handshake(in);
			// Bundan sonra sessizlik olağandır; kopan bağlantıyı keepAlive kapatır.
			socket.setSoTimeout(0);
			heard = pinged = System.currentTimeMillis();
			opened = true;
			if (closed) return;
			listen(in);
		} finally {
			close();
		}
	}

	private void handshake(DataInputStream in) throws IOException {
		byte[] nonce = new byte[16];
		random.nextBytes(nonce);
		String key = Base64.getEncoder().encodeToString(nonce);
		String request = "GET " + uri.getRawPath() + (uri.getRawQuery() == null ? "" : "?" + uri.getRawQuery()) + " HTTP/1.1\r\nHost: " + uri.getRawAuthority()
			+ "\r\nUser-Agent: PClient\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Version: 13\r\nSec-WebSocket-Key: " + key + "\r\n\r\n";
		socket.getOutputStream().write(request.getBytes(StandardCharsets.US_ASCII));
		socket.getOutputStream().flush();
		String status = line(in), accept = null;
		for (int i = 0; i < 100; i++) {
			String header = line(in);
			if (header.isEmpty()) break;
			int colon = header.indexOf(':');
			if (colon > 0 && header.substring(0, colon).toLowerCase(Locale.ROOT).equals("sec-websocket-accept")) accept = header.substring(colon + 1).trim();
		}
		if (!status.startsWith("HTTP/1.1 101") || !expected(key).equals(accept)) throw new IOException("canlı bağlantı reddedildi: " + status);
	}

	static String expected(String key) {
		try {
			return Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-1").digest((key + MAGIC).getBytes(StandardCharsets.US_ASCII)));
		} catch (GeneralSecurityException e) {
			throw new IllegalStateException(e);
		}
	}

	private static String line(DataInputStream in) throws IOException {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		for (int b; (b = in.read()) != '\n'; ) {
			if (b < 0) throw new EOFException();
			if (out.size() > MAX_LINE) throw new IOException("yanıt başlığı çok uzun");
			if (b != '\r') out.write(b);
		}
		return new String(out.toByteArray(), StandardCharsets.ISO_8859_1);
	}

	private void listen(DataInputStream in) throws IOException {
		ByteArrayOutputStream message = new ByteArrayOutputStream();
		while (!closed) {
			int first = in.readUnsignedByte(), second = in.readUnsignedByte(), code = first & 15;
			heard = System.currentTimeMillis();
			long length = second & 127;
			if (length == 126) length = in.readUnsignedShort();
			else if (length == 127) length = in.readLong();
			// Sunucunun çerçeveleri maskesizdir.
			if ((second & 128) != 0 || length < 0 || length + message.size() > MAX_MESSAGE) throw new IOException("beklenmeyen çerçeve");
			byte[] data = new byte[(int) length];
			in.readFully(data);
			if (code == CLOSE) return;
			if (code == PING) send(PONG, data);
			if (code > TEXT) continue;
			message.write(data);
			if ((first & 128) == 0) continue;
			onText.accept(new String(message.toByteArray(), StandardCharsets.UTF_8));
			message.reset();
		}
	}

	/** İstemcinin çerçeveleri maskelenir; yalnızca kısa denetim çerçeveleri gönderilir. */
	private synchronized void send(int code, byte[] data) throws IOException {
		byte[] frame = new byte[6 + data.length], mask = new byte[4];
		random.nextBytes(mask);
		frame[0] = (byte) (128 | code);
		frame[1] = (byte) (128 | data.length);
		System.arraycopy(mask, 0, frame, 2, 4);
		for (int i = 0; i < data.length; i++) frame[6 + i] = (byte) (data[i] ^ mask[i & 3]);
		socket.getOutputStream().write(frame);
		socket.getOutputStream().flush();
	}

	/** Arada bir çağrılır (arka planda): bağlantıyı açık tutar, yanıt vermeyeni kapatır. */
	void keepAlive() {
		long now = System.currentTimeMillis();
		if (!opened || closed || now - pinged < PING_MS) return;
		pinged = now;
		try {
			if (now - heard > SILENCE_MS) close();
			else send(PING, new byte[0]);
		} catch (IOException e) {
			close();
		}
	}

	void close() {
		closed = true;
		Socket s = socket;
		try {
			if (s != null) s.close();
		} catch (IOException ignored) {
			// zaten kapalı
		}
	}
}
