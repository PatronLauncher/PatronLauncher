package com.patron.pclient.builds;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Yapı dosyası okuyucusu: .litematic (Litematica), .schem (Sponge 1–3), .schematic (MCEdit) ve .nbt (Minecraft yapı bloğu).
 * Biçim uzantıya değil içeriğe göre anlaşılır. Sandık içerikleri, varlıklar ve tabela yazıları alınmaz.
 */
public final class BuildFile {
	private BuildFile() {}

	public static Blueprint read(byte[] file) throws IOException {
		Map<String, Object> root = Nbt.read(file);
		try {
			if (root.containsKey("Regions")) return litematic(root);
			if (root.get("Schematic") instanceof Map) return sponge(Nbt.map(root.get("Schematic")));
			if (root.containsKey("BlockData") || root.containsKey("Palette") && root.containsKey("Width")) return sponge(root);
			if (root.containsKey("Blocks") && root.containsKey("Width")) return mcedit(root);
			if (root.containsKey("blocks") && root.containsKey("size")) return structure(root);
		} catch (IllegalArgumentException | ClassCastException | IndexOutOfBoundsException e) {
			throw new IOException(e instanceof IllegalArgumentException && e.getMessage() != null ? e.getMessage() : "Yapı dosyası bozuk", e);
		}
		throw new IOException("Tanınmayan yapı dosyası");
	}

	private static BlockDef state(Object tag) {
		Map<String, Object> m = Nbt.map(tag);
		Object name = m.containsKey("Name") ? m.get("Name") : m.get("name");
		Map<String, String> props = new TreeMap<>();
		for (Map.Entry<String, Object> e : Nbt.map(m.containsKey("Properties") ? m.get("Properties") : m.get("properties")).entrySet())
			props.put(e.getKey(), String.valueOf(e.getValue()));
		return name == null ? BlockDef.AIR : new BlockDef(String.valueOf(name), props);
	}

	/** Birden çok bölge tek yapıda birleşir. Boyut eksi olabilir: bölge o yöne uzanır. */
	private static Blueprint litematic(Map<String, Object> root) {
		List<Object> regions = new java.util.ArrayList<>(Nbt.map(root.get("Regions")).values());
		long[] min = { Long.MAX_VALUE, Long.MAX_VALUE, Long.MAX_VALUE }, max = { Long.MIN_VALUE, Long.MIN_VALUE, Long.MIN_VALUE };
		long[][] from = new long[regions.size()][3];
		String[] axes = { "x", "y", "z" };
		for (int r = 0; r < regions.size(); r++) {
			Map<String, Object> region = Nbt.map(regions.get(r)), pos = Nbt.map(region.get("Position")), size = Nbt.map(region.get("Size"));
			for (int a = 0; a < 3; a++) {
				long s = Nbt.num(size.get(axes[a])), p = Nbt.num(pos.get(axes[a]));
				from[r][a] = s < 0 ? p + s + 1 : p;
				min[a] = Math.min(min[a], from[r][a]);
				max[a] = Math.max(max[a], from[r][a] + Math.abs(s));
			}
		}
		if (regions.isEmpty()) throw new IllegalArgumentException("Yapı dosyası boş");
		Blueprint.Builder out = new Blueprint.Builder(side(max[0] - min[0]), side(max[1] - min[1]), side(max[2] - min[2]));
		for (int r = 0; r < regions.size(); r++) {
			Map<String, Object> region = Nbt.map(regions.get(r)), size = Nbt.map(region.get("Size"));
			int w = Math.abs(Nbt.num(size.get("x"))), h = Math.abs(Nbt.num(size.get("y"))), l = Math.abs(Nbt.num(size.get("z")));
			List<Object> tags = Nbt.list(region.get("BlockStatePalette"));
			int[] map = new int[tags.size()];
			for (int i = 0; i < map.length; i++) map[i] = out.add(state(tags.get(i)));
			long[] data = (long[]) region.get("BlockStates");
			int bits = Math.max(2, 32 - Integer.numberOfLeadingZeros(Math.max(1, map.length) - 1)), ox = (int) (from[r][0] - min[0]), oy = (int) (from[r][1] - min[1]), oz = (int) (from[r][2] - min[2]);
			long mask = (1L << bits) - 1, at = 0;
			for (int y = 0; y < h; y++)
				for (int z = 0; z < l; z++)
					for (int x = 0; x < w; x++, at += bits) {
						int i = (int) (at >>> 6), shift = (int) (at & 63);
						long v = data[i] >>> shift;
						if (shift + bits > 64) v |= data[i + 1] << 64 - shift;
						int block = map[(int) (v & mask)];
						if (block != 0) out.set(ox + x, oy + y, oz + z, block);
					}
		}
		return out.build();
	}

	private static int side(long v) { return (int) Math.max(0, Math.min(v, Integer.MAX_VALUE)); }

	private static int unsigned(Object o) { return Nbt.num(o) & 0xFFFF; }

	private static Blueprint sponge(Map<String, Object> root) {
		Map<String, Object> blocks = root.get("Blocks") instanceof Map ? Nbt.map(root.get("Blocks")) : root;
		int w = unsigned(root.get("Width")), h = unsigned(root.get("Height")), l = unsigned(root.get("Length"));
		Blueprint.Builder out = new Blueprint.Builder(w, h, l);
		Map<String, Object> palette = Nbt.map(blocks.get("Palette"));
		int[] map = new int[palette.size()];
		for (Map.Entry<String, Object> e : palette.entrySet()) map[Nbt.num(e.getValue())] = out.add(BlockDef.parse(e.getKey()));
		byte[] data = (byte[]) (blocks.containsKey("Data") ? blocks.get("Data") : blocks.get("BlockData"));
		int at = 0;
		for (int y = 0; y < h; y++)
			for (int z = 0; z < l; z++)
				for (int x = 0; x < w; x++) {
					int v = 0, shift = 0, b;
					do {
						b = data[at++];
						v |= (b & 127) << shift;
						shift += 7;
					} while (b < 0 && shift < 35);
					if (map[v] != 0) out.set(x, y, z, map[v]);
				}
		return out.build();
	}

	/** Eski biçim: sayısal blok kimliği ve 4 bitlik veri. */
	private static Blueprint mcedit(Map<String, Object> root) {
		int w = unsigned(root.get("Width")), h = unsigned(root.get("Height")), l = unsigned(root.get("Length"));
		Blueprint.Builder out = new Blueprint.Builder(w, h, l);
		byte[] ids = (byte[]) root.get("Blocks"), meta = (byte[]) root.get("Data");
		Object more = root.get("AddBlocks");
		byte[] add = more instanceof byte[] ? (byte[]) more : new byte[0];
		for (int y = 0, i = 0; y < h; y++)
			for (int z = 0; z < l; z++)
				for (int x = 0; x < w; x++, i++) {
					int id = ids[i] & 255;
					if (i >> 1 < add.length) id |= ((i & 1) == 0 ? add[i >> 1] & 15 : add[i >> 1] >> 4 & 15) << 8;
					if (id != 0) out.set(x, y, z, out.add(LegacyBlocks.state(id, meta[i] & 15)));
				}
		return out.build();
	}

	private static Blueprint structure(Map<String, Object> root) {
		List<Object> size = Nbt.list(root.get("size")), palette = Nbt.list(root.get("palette"));
		if (palette.isEmpty()) palette = Nbt.list(Nbt.list(root.get("palettes")).get(0));
		Blueprint.Builder out = new Blueprint.Builder(Nbt.num(size.get(0)), Nbt.num(size.get(1)), Nbt.num(size.get(2)));
		int[] map = new int[palette.size()];
		for (int i = 0; i < map.length; i++) map[i] = out.add(state(palette.get(i)));
		for (Object o : Nbt.list(root.get("blocks"))) {
			Map<String, Object> b = Nbt.map(o);
			List<Object> pos = Nbt.list(b.get("pos"));
			out.set(Nbt.num(pos.get(0)), Nbt.num(pos.get(1)), Nbt.num(pos.get(2)), map[Nbt.num(b.get("state"))]);
		}
		return out.build();
	}
}
