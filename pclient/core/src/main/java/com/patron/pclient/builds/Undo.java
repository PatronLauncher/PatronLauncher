package com.patron.pclient.builds;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * "Hemen kur"dan önce alanın eski hali: değişecek her blok, varsa sandık gibi blokların içeriğiyle. Bloklara dokunulmadan önce
 * diske yazılır; oyun yarıda kapansa da geri alınabilir. Dünya başına son {@value #KEEP} kurulum saklanır.
 */
final class Undo {
	private static final int VERSION = 1, KEEP = 10;

	/** Kaydın başı: listede göstermek için bütün dosya okunmaz. */
	static final class Info {
		final Path file;
		final String name;
		final int count;

		Info(Path file, String name, int count) {
			this.file = file;
			this.name = name;
			this.count = count;
		}
	}

	/** Dünyadaki yerler ve eski blokları (words içindeki sıra). */
	static final class Cells {
		int count;
		int[] x = new int[1024], y = new int[1024], z = new int[1024], block = new int[1024];
		final List<String> words = new ArrayList<>();
		private final Map<String, Integer> index = new HashMap<>();
		final Map<Integer, byte[]> contents = new HashMap<>();

		int word(String text) {
			Integer at = index.get(text);
			if (at != null) return at;
			words.add(text);
			index.put(text, words.size() - 1);
			return words.size() - 1;
		}

		void add(int x, int y, int z, int word, byte[] inside) {
			if (count == block.length) {
				this.x = Arrays.copyOf(this.x, count * 2);
				this.y = Arrays.copyOf(this.y, count * 2);
				this.z = Arrays.copyOf(this.z, count * 2);
				block = Arrays.copyOf(block, count * 2);
			}
			this.x[count] = x;
			this.y[count] = y;
			this.z[count] = z;
			block[count] = word;
			if (inside != null) contents.put(count, inside);
			count++;
		}
	}

	private Undo() {}

	/** Dünyanın ve boyutun kayıtlarının klasörü. */
	static Path dir(Path root, String world) { return root.resolve("undo").resolve(Catalog.sha256(world.getBytes(StandardCharsets.UTF_8)).substring(0, 16)); }

	static Info write(Path dir, String name, Cells c, long time) throws IOException {
		Files.createDirectories(dir);
		Path part = Files.createTempFile(dir, "undo", ".part"), file = dir.resolve(time + ".undo");
		try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(new GZIPOutputStream(Files.newOutputStream(part))))) {
			out.writeInt(VERSION);
			out.writeUTF(name);
			out.writeInt(c.count);
			out.writeInt(c.words.size());
			for (String w : c.words) out.writeUTF(w);
			for (int i = 0; i < c.count; i++) {
				out.writeInt(c.x[i]);
				out.writeInt(c.y[i]);
				out.writeInt(c.z[i]);
				out.writeInt(c.block[i]);
			}
			out.writeInt(c.contents.size());
			for (Map.Entry<Integer, byte[]> e : c.contents.entrySet()) {
				out.writeInt(e.getKey());
				out.writeInt(e.getValue().length);
				out.write(e.getValue());
			}
		}
		Files.move(part, file, StandardCopyOption.REPLACE_EXISTING);
		List<Path> all = files(dir);
		for (int i = KEEP; i < all.size(); i++) Files.deleteIfExists(all.get(i));
		return new Info(file, name, c.count);
	}

	private static DataInputStream open(Path file) throws IOException {
		DataInputStream in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(Files.newInputStream(file))));
		if (in.readInt() == VERSION) return in;
		in.close();
		throw new IOException("Geri alma kaydı tanınmıyor");
	}

	static Cells read(Path file) throws IOException {
		try (DataInputStream in = open(file)) {
			in.readUTF();
			int count = in.readInt(), words = in.readInt();
			Cells c = new Cells();
			for (int i = 0; i < words; i++) c.words.add(in.readUTF());
			for (int i = 0; i < count; i++) {
				int x = in.readInt(), y = in.readInt(), z = in.readInt();
				c.add(x, y, z, in.readInt(), null);
			}
			for (int n = in.readInt(); n > 0; n--) {
				int at = in.readInt();
				byte[] inside = new byte[in.readInt()];
				in.readFully(inside);
				c.contents.put(at, inside);
			}
			return c;
		}
	}

	/** En yeni kayıt; yoksa null. Okunamayan kayıt atlanır. */
	static Info latest(Path dir) throws IOException {
		for (Path p : files(dir))
			try (DataInputStream in = open(p)) {
				return new Info(p, in.readUTF(), in.readInt());
			} catch (IOException e) {
				com.patron.pclient.platform.Platform.log().warn("Geri alma kaydı okunamadı: {}", p, e);
			}
		return null;
	}

	/** Yeniden eskiye. */
	private static List<Path> files(Path dir) throws IOException {
		List<Path> out = new ArrayList<>();
		if (!Files.isDirectory(dir)) return out;
		try (java.util.stream.Stream<Path> s = Files.list(dir)) {
			for (Path p : (Iterable<Path>) s::iterator) if (p.getFileName().toString().matches("\\d+\\.undo")) out.add(p);
		}
		out.sort((a, b) -> Long.compare(stamp(b), stamp(a)));
		return out;
	}

	private static long stamp(Path p) { return Long.parseLong(p.getFileName().toString().replace(".undo", "")); }
}
