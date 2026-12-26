package com.patron.pclient.builds;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Blok durumunun döndürülmesi ve aynalanması: yön, eksen, ray, köşe, tabela açısı ve yan bağlantılar. */
final class Turn {
	private static final List<String> SIDES = Arrays.asList("north", "east", "south", "west");

	private Turn() {}

	/** Önce doğu–batı aynası (istenirse), sonra saat yönünde quarters çeyrek. */
	static BlockDef apply(BlockDef def, int quarters, boolean mirror) {
		if (def.props.isEmpty()) return def;
		Map<String, String> out = new TreeMap<>();
		for (Map.Entry<String, String> e : def.props.entrySet()) {
			String key = e.getKey(), v = e.getValue();
			if (SIDES.contains(key)) key = side(key, quarters, mirror);
			else if (key.equals("facing") || key.equals("horizontal_facing") || key.equals("facing_direction")) v = side(v, quarters, mirror);
			else if (key.equals("axis") || key.equals("horizontal_axis")) v = (quarters & 1) == 0 ? v : v.equals("x") ? "z" : v.equals("z") ? "x" : v;
			else if (key.equals("rotation")) v = angle(v, quarters, mirror);
			else if (key.equals("shape")) v = shape(v, quarters, mirror);
			else if (key.equals("orientation")) v = parts(v, quarters, mirror);
			else if (mirror && key.equals("hinge") || mirror && key.equals("type") && (v.equals("left") || v.equals("right"))) v = v.equals("left") ? "right" : "left";
			out.put(key, v);
		}
		return new BlockDef(def.name, out);
	}

	private static String side(String v, int quarters, boolean mirror) {
		int at = SIDES.indexOf(v);
		if (at < 0) return v;
		if (mirror && (at & 1) == 1) at ^= 2;
		return SIDES.get(at + quarters & 3);
	}

	private static String angle(String v, int quarters, boolean mirror) {
		try {
			int a = Integer.parseInt(v);
			if (mirror) a = 16 - a;
			return String.valueOf(a + quarters * 4 & 15);
		} catch (NumberFormatException e) {
			return v;
		}
	}

	/** Merdiven köşesi (aynada sol/sağ değişir) ya da ray yönü. */
	private static String shape(String v, int quarters, boolean mirror) {
		if (v.startsWith("inner_") || v.startsWith("outer_")) {
			if (!mirror) return v;
			return v.endsWith("left") ? v.substring(0, 6) + "right" : v.substring(0, 6) + "left";
		}
		if (v.startsWith("ascending_")) return "ascending_" + side(v.substring(10), quarters, mirror);
		int split = v.indexOf('_');
		if (split < 0) return v;
		String a = side(v.substring(0, split), quarters, mirror), b = side(v.substring(split + 1), quarters, mirror);
		// Oyunun yazımı: kuzey/güney önce; düz raylarda "north_south" ve "east_west".
		if (!SIDES.contains(a) || !SIDES.contains(b)) return v;
		if (a.equals("south") && b.equals("north") || a.equals("west") && b.equals("east")) return b + "_" + a;
		return a.equals("east") && b.equals("west") || a.equals("north") || a.equals("south") ? a + "_" + b : b + "_" + a;
	}

	private static String parts(String v, int quarters, boolean mirror) {
		int split = v.indexOf('_');
		return split < 0 ? v : side(v.substring(0, split), quarters, mirror) + "_" + side(v.substring(split + 1), quarters, mirror);
	}
}
