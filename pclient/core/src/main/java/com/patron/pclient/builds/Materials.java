package com.patron.pclient.builds;

import com.patron.pclient.platform.ItemInfo;
import com.patron.pclient.platform.Platform;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Yapı için gereken eşyalar: blok durumlarının hangi eşyadan kaç tane istediği. */
public final class Materials {
	public static final class Line {
		public final String item;
		/** Toplam gereken ve henüz yerine konmamış olan. */
		public int total, left;
		private ItemInfo info;

		Line(String item) { this.item = item; }

		/** Oyundaki eşya (adı ve simgesi); dünya yokken null. */
		public ItemInfo info() { return info != null ? info : (info = Platform.game().item(item)); }
	}

	private Materials() {}

	/** Bloğu koymak için eldeki eşya; dünya yokken null. */
	public static ItemInfo info(BlockDef def) { return Platform.game().item(items(def.name).get(0)); }

	/** Dünyada duran yapı için: en çok gerekenden aza; yerine konanlar kalanlardan düşer. */
	public static List<Line> of(Ghost ghost) { return of(ghost.build.counts(), ghost.defs, ghost.progress()); }

	/** Dünyaya konmadan önceki liste; known verilirse bloklar bu sürümdeki karşılıklarıyla sayılır. */
	public static List<Line> of(Blueprint build, BlockFallback.Known known) {
		BlockDef[] defs = new BlockDef[build.palette.length];
		for (int i = 1; i < defs.length; i++) defs[i] = known == null ? build.palette[i] : BlockFallback.adapt(build.palette[i], known);
		return of(build.counts(), defs, null);
	}

	private static List<Line> of(int[] counts, BlockDef[] defs, Progress progress) {
		Map<String, Line> lines = new LinkedHashMap<>();
		for (int i = 1; i < defs.length; i++) {
			int each = defs[i] == null ? 0 : amount(defs[i]);
			if (each == 0) continue;
			for (String item : items(defs[i].name)) {
				Line l = lines.get(item);
				if (l == null) lines.put(item, l = new Line(item));
				l.total += counts[i] * each;
				l.left += (counts[i] - (progress == null ? 0 : progress.done(i))) * each;
			}
		}
		List<Line> out = new ArrayList<>(lines.values());
		out.sort((a, b) -> b.total != a.total ? Integer.compare(b.total, a.total) : a.item.compareTo(b.item));
		return out;
	}

	/** Bir hücre için gereken sayı; iki hücrelik blokların (kapı, yatak, uzun çiçek) ikinci yarısı istemez. */
	static int amount(BlockDef def) {
		String n = def.name;
		if ("upper".equals(def.get("half")) || n.endsWith("_bed") && "head".equals(def.get("part"))) return 0;
		if ("double".equals(def.get("type"))) return 2;
		if ((n.equals("water") || n.equals("lava")) && def.get("level") != null && !def.get("level").equals("0")) return 0;
		for (String p : new String[] { "layers", "candles", "pickles", "eggs", "flower_amount", "segment_amount" }) {
			String v = def.get(p);
			if (v != null && v.matches("[1-9]")) return Integer.parseInt(v);
		}
		switch (n) {
			case "fire": case "soul_fire": case "nether_portal": case "end_portal": case "end_gateway": case "piston_head": case "bubble_column": case "frosted_ice": return 0;
			default: return 1;
		}
	}

	/** Bloğu koymak için gereken eşyalar (çoğunlukla bir tane). */
	static List<String> items(String block) {
		List<String> out = new ArrayList<>();
		if (block.startsWith("potted_")) {
			String plant = block.substring(7);
			out.add("flower_pot");
			out.add(plant.equals("azalea_bush") ? "azalea" : plant.equals("flowering_azalea_bush") ? "flowering_azalea" : plant);
			return out;
		}
		// Duvardaki halleri: wall_torch, oak_wall_sign, skeleton_wall_skull …; duvar blokları (cobblestone_wall) değişmez.
		String n = block.startsWith("wall_") ? block.substring(5) : block.replace("_wall_", "_");
		if (n.endsWith("candle_cake")) {
			out.add("cake");
			out.add(n.substring(0, n.length() - 5));
			return out;
		}
		out.add(item(n));
		return out;
	}

	private static String item(String n) {
		switch (n) {
			case "redstone_wire": return "redstone";
			case "tripwire": return "string";
			case "water": return "water_bucket";
			case "lava": return "lava_bucket";
			case "powder_snow": return "powder_snow_bucket";
			case "wheat": return "wheat_seeds";
			case "carrots": return "carrot";
			case "potatoes": return "potato";
			case "beetroots": return "beetroot_seeds";
			case "melon_stem": case "attached_melon_stem": return "melon_seeds";
			case "pumpkin_stem": case "attached_pumpkin_stem": return "pumpkin_seeds";
			case "torchflower_crop": return "torchflower_seeds";
			case "pitcher_crop": return "pitcher_pod";
			case "cocoa": return "cocoa_beans";
			case "sweet_berry_bush": return "sweet_berries";
			case "cave_vines": case "cave_vines_plant": return "glow_berries";
			case "kelp_plant": return "kelp";
			case "weeping_vines_plant": return "weeping_vines";
			case "twisting_vines_plant": return "twisting_vines";
			case "bamboo_sapling": return "bamboo";
			case "big_dripleaf_stem": return "big_dripleaf";
			case "tall_seagrass": return "seagrass";
			case "farmland": case "dirt_path": case "grass_path": return "dirt";
			case "water_cauldron": case "lava_cauldron": case "powder_snow_cauldron": return "cauldron";
			default: return n;
		}
	}
}
