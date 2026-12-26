package com.patron.pclient.builds;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Oyunun bu sürümünde olmayan blokların yerine en yakın bloğu bulur (kurallar: builds/fallback.txt). */
public final class BlockFallback {
	/** Sürümün bloğu tanıyıp tanımadığı (ad alanı yazılmaz). */
	public interface Known {
		boolean has(String name);
	}

	/** Malzeme adının ardına gelen biçimler; uzun olan önce. */
	private static final List<String> SHAPES = Arrays.asList("_wall_hanging_sign", "_hanging_sign", "_pressure_plate", "_fence_gate", "_wall_sign", "_trapdoor",
		"_sapling", "_planks", "_leaves", "_stairs", "_button", "_fence", "_shelf", "_slab", "_wall", "_door", "_sign", "_wood", "_log");

	private static final Map<String, String[]> EXACT = new HashMap<>(), MATERIAL = new HashMap<>();
	private static final Map<String, String[]> ENDS = new LinkedHashMap<>();

	static {
		for (String line : LegacyBlocks.lines("fallback.txt")) {
			String[] sides = line.split(" > ");
			String from = sides[0];
			String[] to = sides[1].trim().split(" +");
			if (from.startsWith("@")) MATERIAL.put(from.substring(1), to);
			else if (from.startsWith("*")) ENDS.put(from.substring(1), to);
			else EXACT.put(from, to);
		}
	}

	private BlockFallback() {}

	/** Yalnızca adı değişmiş blok "uyarlandı" sayılmaz. */
	static boolean same(String a, String b) {
		return a.equals(b) || a.equals("short_grass") && b.equals("grass") || a.equals("grass") && b.equals("short_grass") || a.endsWith("chain") && b.endsWith("chain")
			|| a.equals("dirt_path") && b.equals("grass_path");
	}

	/** Sürümde var olan karşılık; bloğun kendisi varsa kendisi. Atlanacaksa ya da karşılığı yoksa null. */
	public static BlockDef adapt(BlockDef def, Known known) {
		if (def.name.indexOf(':') >= 0 && !known.has(def.name)) return null;
		Deque<String> open = new ArrayDeque<>();
		Set<String> seen = new HashSet<>();
		open.add(def.name);
		// Yere konan fener meşale olur; asılı fener (meşale asılamaz) kendi kuralıyla ışıltı taşı.
		if ("false".equals(def.get("hanging")) && def.name.endsWith("lantern") && !known.has(def.name) && !known.has("lantern")) open.addFirst("torch");
		while (!open.isEmpty()) {
			String name = open.poll();
			if (name.equals("-")) return null;
			if (!seen.add(name)) continue;
			if (known.has(name)) return name.equals(def.name) ? def : def.named(name);
			open.addAll(next(name));
		}
		return null;
	}

	/** Blok eski sürümlerde bilerek mi atlanıyor ("-"). */
	static boolean skips(String name) {
		Deque<String> open = new ArrayDeque<>();
		Set<String> seen = new HashSet<>();
		open.add(name);
		while (!open.isEmpty()) {
			String n = open.poll();
			if (n.equals("-")) return true;
			if (seen.add(n)) open.addAll(next(n));
		}
		return false;
	}

	/** Bir adım: önce bloğun kendi kuralı, sonra malzemesi, sonra adının sonu. */
	private static List<String> next(String name) {
		List<String> out = new ArrayList<>();
		if (EXACT.containsKey(name)) return Arrays.asList(EXACT.get(name));
		for (String skin : new String[] { "waxed_", "infested_" }) if (name.startsWith(skin)) return Arrays.asList(name.substring(skin.length()));
		if (name.startsWith("potted_")) return Arrays.asList("flower_pot");
		String stripped = name.startsWith("stripped_") ? "stripped_" : "";
		for (String shape : SHAPES) {
			if (!name.endsWith(shape)) continue;
			String[] to = MATERIAL.get(name.substring(stripped.length(), name.length() - shape.length()));
			// Soyulmuş kütük: önce aynı ağacın kabuklusu değil, öbür ağacın soyulmuşu; o da yoksa kabuklusu ya da tahtası.
			if (to != null) for (String m : to) out.add(stripped + m + shape);
			break;
		}
		if (!stripped.isEmpty()) {
			String bare = name.substring(9);
			out.add(0, bare.endsWith("_wood") ? bare.substring(0, bare.length() - 5) + "_planks" : bare);
		}
		// Genel biçim kuralı ("*_slab > oak_slab") son çaredir: malzemenin kendi yolu varsa önce o biter.
		if (out.isEmpty()) for (Map.Entry<String, String[]> e : ENDS.entrySet())
			if (name.endsWith(e.getKey())) {
				for (String to : e.getValue()) out.add(to.startsWith("=") ? to.substring(1) : name.substring(0, name.length() - e.getKey().length()) + to);
				break;
			}
		return out;
	}
}
