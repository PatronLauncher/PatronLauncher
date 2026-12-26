package com.patron.pclient.builds;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 1.13 öncesinin sayısal blokları (kimlik:veri) ile bugünkü blok adları arasındaki karşılık (builds/legacy.txt). Eski .schematic
 * dosyalarını okumak ve bugünün yapılarını 1.8.9/1.12.2'de göstermek için.
 */
public final class LegacyBlocks {
	private static final Map<Integer, BlockDef> BY_ID = new HashMap<>();
	private static final Map<String, List<Entry>> BY_NAME = new HashMap<>();

	private static final class Entry {
		final int id;
		final BlockDef def;

		Entry(int id, BlockDef def) {
			this.id = id;
			this.def = def;
		}
	}

	static {
		for (String line : lines("legacy.txt")) {
			int sep = line.indexOf(' '), colon = line.indexOf(':');
			int id = Integer.parseInt(line.substring(0, colon)) << 4 | Integer.parseInt(line.substring(colon + 1, sep));
			BlockDef def = BlockDef.parse(line.substring(sep + 1));
			if (!BY_ID.containsKey(id)) BY_ID.put(id, def);
			BY_NAME.computeIfAbsent(def.name, k -> new ArrayList<>()).add(new Entry(id, def));
		}
	}

	private LegacyBlocks() {}

	/** builds/ altındaki metin kaynağı; boş satırlar ve # ile başlayanlar atlanır. */
	static List<String> lines(String file) {
		List<String> out = new ArrayList<>();
		try (InputStream in = LegacyBlocks.class.getResourceAsStream("/assets/pclient/builds/" + file);
			BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
			for (String l = r.readLine(); l != null; l = r.readLine()) if (!l.trim().isEmpty() && l.charAt(0) != '#') out.add(l.trim());
		} catch (IOException e) {
			throw new IllegalStateException(file, e);
		}
		return out;
	}

	/** Sayısal blok; bilinmeyen veri değeri bloğun 0 hali sayılır, bilinmeyen kimlik hava. */
	public static BlockDef state(int id, int meta) {
		id = twin(id);
		BlockDef def = BY_ID.get(id << 4 | meta);
		if (def == null) def = BY_ID.get(id << 4);
		return def == null ? BlockDef.AIR : def;
	}

	/** Bugün tek ad taşıyan çiftler tabloda bir kez yazar: durgun su ve lav, eski çalı, açık karşılaştırıcı. */
	private static int twin(int id) { return id == 9 ? 8 : id == 11 ? 10 : id == 32 ? 31 : id == 150 ? 149 : id; }

	/** Bu adın sayısal karşılığı var mı; maxId: sürümün en büyük blok kimliği (1.8.9'da 197, 1.12.2'de 255). */
	public static boolean has(String name, int maxId) {
		for (Entry e : BY_NAME.getOrDefault(name, new ArrayList<>())) if (e.id >> 4 <= maxId) return true;
		return false;
	}

	/** Özellikleri en çok uyan sayısal durum (kimlik << 4 | veri); yoksa -1. */
	public static int id(BlockDef def, int maxId) {
		int best = -1, score = -1;
		for (Entry e : BY_NAME.getOrDefault(def.name, new ArrayList<>())) {
			if (e.id >> 4 > maxId) continue;
			int s = 0;
			for (Map.Entry<String, String> p : e.def.props.entrySet()) if (p.getValue().equals(def.get(p.getKey()))) s += weight(p.getKey());
			if (s > score) {
				score = s;
				best = e.id;
			}
		}
		return best;
	}

	/** Parçanın hangi yarı olduğu ve yönü, açık/kapalı gibi ayrıntılardan önemlidir. */
	private static int weight(String key) {
		switch (key) {
			case "half": case "part": case "type": return 100;
			case "facing": case "axis": case "face": case "shape": return 10;
			default: return 3;
		}
	}
}
