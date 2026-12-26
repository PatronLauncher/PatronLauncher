package com.patron.pclient.builds;

import com.patron.pclient.util.Lists;
import java.util.ArrayList;
import java.util.List;

/**
 * Blok aileleri: aynı biçimin (merdiven, basamak, duvar, kapı …) başka ağaç, taş ya da renkteki karşılığı. Yapı düzenlenirken
 * "meşe yerine ladin" gibi değişiklikleri tek tıkla yapmak için. Karşılığın bu sürümde olup olmadığına çağıran bakar.
 */
public final class Families {
	public static final List<String> WOOD = Lists.of("oak", "spruce", "birch", "jungle", "acacia", "dark_oak", "mangrove", "cherry", "pale_oak", "bamboo", "crimson", "warped");
	public static final List<String> STONE = Lists.of("stone", "cobblestone", "mossy_cobblestone", "smooth_stone", "stone_brick", "mossy_stone_brick", "cracked_stone_brick",
		"andesite", "polished_andesite", "diorite", "polished_diorite", "granite", "polished_granite", "sandstone", "smooth_sandstone", "cut_sandstone", "red_sandstone",
		"smooth_red_sandstone", "brick", "mud_brick", "nether_brick", "red_nether_brick", "deepslate", "cobbled_deepslate", "polished_deepslate", "deepslate_brick", "deepslate_tile",
		"blackstone", "polished_blackstone", "polished_blackstone_brick", "tuff", "polished_tuff", "tuff_brick", "quartz", "smooth_quartz", "prismarine", "prismarine_brick",
		"dark_prismarine", "end_stone_brick", "purpur", "resin_brick");
	public static final List<String> COLOR = Lists.of("white", "light_gray", "gray", "black", "brown", "red", "orange", "yellow", "lime", "green", "cyan", "light_blue", "blue",
		"purple", "magenta", "pink");
	/** Renk ailesinin biçimleri: "red_sandstone" gibi adlar renk sayılmasın. */
	private static final List<String> COLORED = Lists.of("_wool", "_carpet", "_concrete", "_concrete_powder", "_terracotta", "_glazed_terracotta", "_stained_glass",
		"_stained_glass_pane", "_bed", "_banner", "_wall_banner", "_candle", "_shulker_box");
	/** Bir bloğun ait olabileceği aileler, sırayla. */
	private static final List<List<String>> ALL = Lists.of(WOOD, STONE, COLOR);

	private Families() {}

	/** Bloğun ailesi ve içindeki yeri: {aile sırası, malzeme, biçim, ön ek}; aileden değilse null. */
	static String[] parse(String name) {
		String prefix = name.startsWith("stripped_") ? "stripped_" : "", rest = name.substring(prefix.length());
		for (int f = 0; f < ALL.size(); f++) {
			List<String> family = ALL.get(f);
			String best = null;
			for (String m : family) {
				if (best != null && m.length() <= best.length()) continue;
				if (rest.equals(m) || rest.equals(m + "s") || rest.startsWith(m + "_")) best = m;
			}
			if (best == null) continue;
			String form = rest.substring(best.length());
			if (family == COLOR && !COLORED.contains(form)) continue;
			return new String[] { Integer.toString(f), best, form, prefix };
		}
		return null;
	}

	/** Bloğun ailesi (WOOD, STONE ya da COLOR); aileden değilse null. */
	public static List<String> family(String name) {
		String[] p = parse(name);
		return p == null ? null : ALL.get(Integer.parseInt(p[0]));
	}

	/** Bloğun malzemesi ("oak_stairs" → "oak"); aileden değilse null. */
	public static String material(String name) {
		String[] p = parse(name);
		return p == null ? null : p[1];
	}

	/** Bloğun aynı biçimde başka malzemedeki karşılığı; bu sürümde yoksa null. */
	public static String swap(String name, String material, BlockFallback.Known known) {
		String[] p = parse(name);
		if (p == null) return null;
		String form = p[2], prefix = p[3];
		List<String> tries = new ArrayList<>();
		tries.add(prefix + material + form);
		// "stone_bricks" ile "stone_brick_stairs": tam blok çoğul yazılabilir.
		if (form.isEmpty()) tries.add(prefix + material + "s");
		if (form.equals("s")) tries.add(prefix + material);
		// Tam bloğun karşılığı bazen "_block" ile biter ("quartz" → "quartz_block").
		if (form.isEmpty() || form.equals("s")) tries.add(prefix + material + "_block");
		for (String t : tries) if (known.has(t)) return t;
		return null;
	}

	/** Bloğun karşılığı olan malzemeler (kendisi dahil), aile sırasıyla. */
	public static List<String> options(String name, BlockFallback.Known known) {
		List<String> out = new ArrayList<>();
		List<String> family = family(name);
		if (family == null) return out;
		for (String m : family) if (swap(name, m, known) != null) out.add(m);
		return out;
	}
}
