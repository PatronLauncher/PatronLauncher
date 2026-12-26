package com.patron.pclient.builds;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.GZIPOutputStream;

/**
 * Yapıyı Sponge şematiği (.schem, sürüm 2) olarak yazar: oyuncunun dünyada düzenlediği yapı saklanır ve schematics klasörüne
 * verilebilir (WorldEdit, Litematica ve PClient okur). Blok varlıklarının içi (sandıktaki eşyalar) yazılmaz.
 */
public final class SchemWriter {
	/** Dosyada yazan sürüm: okuyucular eski veriyi bununla yükseltir (1.21.1). */
	private static final int DATA_VERSION = 3955;

	private SchemWriter() {}

	public static byte[] write(Blueprint build) throws IOException {
		Map<String, Integer> palette = new LinkedHashMap<>();
		palette.put("minecraft:air", 0);
		int[] ids = new int[build.palette.length];
		for (int i = 1; i < build.palette.length; i++) {
			String key = text(build.palette[i]);
			Integer known = palette.get(key);
			if (known == null) palette.put(key, known = palette.size());
			ids[i] = known;
		}
		ByteArrayOutputStream data = new ByteArrayOutputStream();
		for (int y = 0; y < build.sy; y++)
			for (int z = 0; z < build.sz; z++)
				for (int x = 0; x < build.sx; x++) {
					int v = ids[build.get(x, y, z)];
					while ((v & ~127) != 0) {
						data.write(v & 127 | 128);
						v >>>= 7;
					}
					data.write(v);
				}
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try (DataOutputStream out = new DataOutputStream(new GZIPOutputStream(bytes))) {
			out.writeByte(10);
			name(out, "Schematic");
			tag(out, 3, "Version");
			out.writeInt(2);
			tag(out, 3, "DataVersion");
			out.writeInt(DATA_VERSION);
			tag(out, 2, "Width");
			out.writeShort(build.sx);
			tag(out, 2, "Height");
			out.writeShort(build.sy);
			tag(out, 2, "Length");
			out.writeShort(build.sz);
			tag(out, 3, "PaletteMax");
			out.writeInt(palette.size());
			tag(out, 10, "Palette");
			for (Map.Entry<String, Integer> e : palette.entrySet()) {
				tag(out, 3, e.getKey());
				out.writeInt(e.getValue());
			}
			out.writeByte(0);
			tag(out, 7, "BlockData");
			byte[] d = data.toByteArray();
			out.writeInt(d.length);
			out.write(d);
			out.writeByte(0);
		}
		return bytes.toByteArray();
	}

	/** "minecraft:oak_stairs[facing=east,half=bottom]". */
	static String text(BlockDef def) {
		StringBuilder s = new StringBuilder(def.id());
		if (def.props.isEmpty()) return s.toString();
		s.append('[');
		boolean first = true;
		for (Map.Entry<String, String> e : def.props.entrySet()) {
			if (!first) s.append(',');
			first = false;
			s.append(e.getKey()).append('=').append(e.getValue());
		}
		return s.append(']').toString();
	}

	private static void tag(DataOutputStream out, int type, String name) throws IOException {
		out.writeByte(type);
		name(out, name);
	}

	private static void name(DataOutputStream out, String name) throws IOException {
		byte[] b = name.getBytes(StandardCharsets.UTF_8);
		out.writeShort(b.length);
		out.write(b);
	}
}
