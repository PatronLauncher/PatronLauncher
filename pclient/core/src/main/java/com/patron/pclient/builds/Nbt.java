package com.patron.pclient.builds;

import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;

/**
 * Yapı dosyalarının NBT okuyucusu. Dosya internetten gelmiş olabilir: açılmış boyut ve iç içelik sınırlıdır, dizi boyu
 * dosyada yazana güvenilmeden parça parça ayrılır. Sonuç: Map, List, byte[], int[], long[], Number ya da String.
 */
final class Nbt {
	private static final int MAX_BYTES = 192 << 20, MAX_DEPTH = 64, CHUNK = 1 << 16;
	private final DataInputStream in;
	private long left = MAX_BYTES;

	private Nbt(InputStream in) { this.in = new DataInputStream(in); }

	/** Sıkıştırılmış ya da düz NBT; kök bir bileşik (compound) olmalı. */
	static Map<String, Object> read(byte[] file) throws IOException {
		InputStream raw = new ByteArrayInputStream(file);
		if (file.length > 2 && (file[0] & 255) == 0x1f && (file[1] & 255) == 0x8b) raw = new GZIPInputStream(raw);
		try (InputStream in = new BufferedInputStream(raw, CHUNK)) {
			Nbt n = new Nbt(in);
			if (n.in.read() != 10) throw new IOException("NBT değil");
			n.text();
			@SuppressWarnings("unchecked")
			Map<String, Object> root = (Map<String, Object>) n.value(10, 0);
			return root;
		} catch (EOFException e) {
			throw new IOException("Dosya eksik", e);
		}
	}

	private void take(long bytes) throws IOException {
		if (bytes < 0 || (left -= bytes) < 0) throw new IOException("Dosya çok büyük");
	}

	private String text() throws IOException {
		String s = in.readUTF();
		take(s.length() + 2L);
		return s;
	}

	private Object value(int type, int depth) throws IOException {
		if (depth > MAX_DEPTH) throw new IOException("NBT çok derin");
		take(8);
		switch (type) {
			case 1: return in.readByte();
			case 2: return in.readShort();
			case 3: return in.readInt();
			case 4: return in.readLong();
			case 5: return in.readFloat();
			case 6: return in.readDouble();
			case 7: return bytes(in.readInt());
			case 8: return text();
			case 9: {
				int of = in.readUnsignedByte(), n = in.readInt();
				List<Object> out = new ArrayList<>(Math.max(0, Math.min(n, 4096)));
				for (int i = 0; i < n; i++) out.add(value(of, depth + 1));
				return out;
			}
			case 10: {
				Map<String, Object> out = new LinkedHashMap<>();
				for (int t = in.readUnsignedByte(); t != 0; t = in.readUnsignedByte()) {
					String key = text();
					out.put(key, value(t, depth + 1));
				}
				return out;
			}
			case 11: {
				int n = in.readInt();
				take(n * 4L);
				int[] out = new int[n];
				for (int i = 0; i < n; i++) out[i] = in.readInt();
				return out;
			}
			case 12: {
				int n = in.readInt();
				take(n * 8L);
				long[] out = new long[n];
				for (int i = 0; i < n; i++) out[i] = in.readLong();
				return out;
			}
			default: throw new IOException("Bilinmeyen NBT türü " + type);
		}
	}

	private byte[] bytes(int n) throws IOException {
		take(n);
		byte[] out = new byte[Math.min(n, CHUNK)];
		for (int at = 0; at < n; ) {
			if (at == out.length) out = java.util.Arrays.copyOf(out, (int) Math.min(n, out.length * 2L));
			int got = in.read(out, at, out.length - at);
			if (got < 0) throw new EOFException();
			at += got;
		}
		return out;
	}

	@SuppressWarnings("unchecked")
	static Map<String, Object> map(Object o) { return o instanceof Map ? (Map<String, Object>) o : java.util.Collections.<String, Object>emptyMap(); }

	@SuppressWarnings("unchecked")
	static List<Object> list(Object o) { return o instanceof List ? (List<Object>) o : java.util.Collections.<Object>emptyList(); }

	static int num(Object o) { return o instanceof Number ? ((Number) o).intValue() : 0; }
}
