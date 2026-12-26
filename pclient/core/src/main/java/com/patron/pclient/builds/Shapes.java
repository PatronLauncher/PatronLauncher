package com.patron.pclient.builds;

import java.util.ArrayList;
import java.util.List;

/** Tam küp olmayan blokların kaba biçimi (3B önizleme için): hücre içinde kutular, x0 y0 z0 x1 y1 z1. */
final class Shapes {
	private Shapes() {}

	/** Tam küpse null; hiç görünmeyecek kadar ince bloklar da küçük bir kutudur. */
	static float[] of(BlockDef d) {
		String n = d.name;
		if (n.endsWith("_slab")) return "double".equals(d.get("type")) ? null : "top".equals(d.get("type")) ? box(0, 8, 0, 16, 16, 16) : box(0, 0, 0, 16, 8, 16);
		if (n.endsWith("_stairs")) return stairs(d);
		if (n.endsWith("_carpet") || n.endsWith("pressure_plate") || n.equals("lily_pad") || n.endsWith("rail") || n.equals("redstone_wire") || n.equals("leaf_litter") || n.equals("pink_petals")
			|| n.equals("wildflowers")) return box(0, 0, 0, 16, 1, 16);
		if (n.equals("snow")) return box(0, 0, 0, 16, 2 * number(d.get("layers"), 1), 16);
		if (n.equals("dirt_path") || n.equals("farmland")) return box(0, 0, 0, 16, 15, 16);
		if (n.endsWith("_fence_gate")) return along(d.get("facing"), 6, 5, 16, "true".equals(d.get("open")) ? 2 : 16);
		if (n.endsWith("_fence")) return arms(d, 6, 10, 7, 9, 6, 15);
		if (n.endsWith("_wall") && !n.endsWith("banner")) return arms(d, 4, 12, 5, 11, 0, 14);
		if (n.endsWith("_pane") || n.endsWith("_bars") || n.equals("iron_bars")) return arms(d, 7, 9, 7, 9, 0, 16);
		if (n.endsWith("_trapdoor")) return "true".equals(d.get("open")) ? side(d.get("facing"), 3, 0, 16, 0) : "top".equals(d.get("half")) ? box(0, 13, 0, 16, 16, 16) : box(0, 0, 0, 16, 3, 16);
		if (n.endsWith("_door")) return door(d);
		if (n.endsWith("ladder") || n.endsWith("_wall_sign") || n.endsWith("wall_banner") || n.endsWith("wall_fan")) return side(d.get("facing"), 2, n.endsWith("sign") ? 4 : 0, n.endsWith("sign") ? 12 : 16, 0);
		if (n.equals("vine") || n.equals("glow_lichen")) return vine(d);
		if (n.endsWith("_bed")) return box(0, 3, 0, 16, 9, 16);
		if (n.endsWith("chest")) return box(1, 0, 1, 15, 14, 15);
		if (n.endsWith("lantern") && !n.equals("sea_lantern") && !n.equals("jack_o_lantern")) return "true".equals(d.get("hanging")) ? box(5, 1, 5, 11, 10, 11) : box(5, 0, 5, 11, 9, 11);
		if (n.endsWith("wall_torch")) return side(d.get("facing"), 5, 3, 13, 6);
		if (n.endsWith("torch")) return box(7, 0, 7, 9, 10, 9);
		if (n.endsWith("chain")) return "x".equals(d.get("axis")) ? box(0, 6.5f, 6.5f, 16, 9.5f, 9.5f) : "z".equals(d.get("axis")) ? box(6.5f, 6.5f, 0, 9.5f, 9.5f, 16) : box(6.5f, 0, 6.5f, 9.5f, 16, 9.5f);
		if (n.endsWith("end_rod") || n.endsWith("lightning_rod")) return box(7, 0, 7, 9, 16, 9);
		if (n.startsWith("potted_") || n.equals("flower_pot")) return boxes(box(5, 0, 5, 11, 6, 11), n.equals("flower_pot") ? box(5, 0, 5, 11, 6, 11) : box(5, 6, 5, 11, 14, 11));
		if (n.endsWith("button") || n.equals("lever") || n.equals("tripwire_hook")) return box(5, 6, 5, 11, 10, 11);
		if (n.endsWith("candle")) return box(6, 0, 6, 10, 7, 10);
		if (n.endsWith("_sign")) return boxes(box(0, 8, 7, 16, 16, 9), box(7, 0, 7, 9, 8, 9));
		if (n.endsWith("_banner")) return boxes(box(1, 1, 7, 15, 16, 9), box(7, 0, 7, 9, 1, 9));
		if (n.endsWith("_skull") || n.endsWith("_head") && !n.equals("piston_head")) return box(4, 0, 4, 12, 8, 12);
		if (n.equals("water") || n.equals("lava")) return number(d.get("level"), 0) == 0 || number(d.get("level"), 0) >= 8 ? null : box(0, 0, 0, 16, 14 - number(d.get("level"), 0) * 1.7f, 16);
		if (n.equals("campfire") || n.equals("soul_campfire")) return box(0, 0, 0, 16, 7, 16);
		if (n.equals("daylight_detector")) return box(0, 0, 0, 16, 6, 16);
		if (n.equals("stonecutter")) return box(0, 0, 0, 16, 9, 16);
		if (n.equals("enchanting_table")) return box(0, 0, 0, 16, 12, 16);
		if (n.equals("cactus")) return box(1, 0, 1, 15, 16, 15);
		if (n.equals("bell")) return box(4, 4, 4, 12, 16, 12);
		if (n.endsWith("anvil")) return boxes(box(2, 0, 2, 14, 4, 14), box(5, 4, 5, 11, 10, 11), box(2, 10, 3, 14, 16, 13));
		if (n.equals("bamboo")) return box(6.5f, 0, 6.5f, 9.5f, 16, 9.5f);
		if (n.equals("hopper") || n.endsWith("cauldron") || n.equals("composter") || n.equals("lectern")) return n.equals("hopper") ? boxes(box(0, 10, 0, 16, 16, 16), box(4, 4, 4, 12, 10, 12)) : null;
		if (plant(n)) return boxes(box(3, 0, 3, 6, 11, 6), box(10, 0, 4, 12, 9, 6), box(4, 0, 10, 6, 10, 12), box(9, 0, 9, 12, 12, 12));
		return null;
	}

	static boolean plant(String n) {
		if (n.endsWith("_sapling") || n.endsWith("_tulip") || n.endsWith("_coral") || n.endsWith("_fan") || n.endsWith("_roots") && !n.equals("muddy_mangrove_roots") && !n.equals("mangrove_roots")
			|| n.endsWith("_crop") || n.endsWith("_stem") && (n.contains("melon") || n.contains("pumpkin")) || n.endsWith("_fungus") || n.endsWith("_bush") || n.endsWith("_mushroom")) return true;
		switch (n) {
			case "short_grass": case "grass": case "tall_grass": case "fern": case "large_fern": case "dandelion": case "poppy": case "blue_orchid": case "allium": case "azure_bluet": case "oxeye_daisy":
			case "cornflower": case "lily_of_the_valley": case "wither_rose": case "sunflower": case "lilac": case "rose_bush": case "peony": case "sugar_cane": case "wheat": case "carrots": case "potatoes":
			case "beetroots": case "nether_wart": case "seagrass": case "tall_seagrass": case "kelp": case "kelp_plant": case "cave_vines": case "cave_vines_plant": case "weeping_vines": case "weeping_vines_plant":
			case "twisting_vines": case "twisting_vines_plant": case "hanging_roots": case "spore_blossom": case "pointed_dripstone": case "small_dripleaf": case "big_dripleaf_stem": case "cobweb": case "fire":
			case "soul_fire": case "torchflower": case "pitcher_plant": case "amethyst_cluster": case "sea_pickle": case "tripwire": case "pale_hanging_moss": case "bush": case "firefly_bush": case "short_dry_grass":
			case "tall_dry_grass": case "cactus_flower": case "closed_eyeblossom": case "open_eyeblossom": case "nether_sprouts": return true;
			default: return false;
		}
	}

	private static float number(String v, int fallback) { return v != null && v.matches("\\d{1,2}") ? Integer.parseInt(v) : fallback; }

	/** Ölçüler 16'lık birimde. */
	private static float[] box(float ax, float ay, float az, float bx, float by, float bz) { return new float[] { ax / 16, ay / 16, az / 16, bx / 16, by / 16, bz / 16 }; }

	private static float[] boxes(float[]... parts) {
		float[] out = new float[parts.length * 6];
		for (int i = 0; i < parts.length; i++) System.arraycopy(parts[i], 0, out, i * 6, 6);
		return out;
	}

	private static float[] stairs(BlockDef d) {
		boolean top = "top".equals(d.get("half"));
		float a = top ? 0 : 8, b = top ? 8 : 16;
		String f = String.valueOf(d.get("facing")), shape = String.valueOf(d.get("shape"));
		float[] base = box(0, top ? 8 : 0, 0, 16, top ? 16 : 8, 16);
		float[] step = f.equals("west") ? box(0, a, 0, 8, b, 16) : f.equals("south") ? box(0, a, 8, 16, b, 16) : f.equals("north") ? box(0, a, 0, 16, b, 8) : box(8, a, 0, 16, b, 16);
		if (!shape.startsWith("outer") && !shape.startsWith("inner")) return boxes(base, step);
		// Köşe: basamağın yönüyle, soluna ya da sağına düşen yönün kesişimi (dış) ya da birleşimi (iç).
		String next = side(f, shape.endsWith("left") ? 3 : 1);
		float[] other = next.equals("west") ? box(0, a, 0, 8, b, 16) : next.equals("south") ? box(0, a, 8, 16, b, 16) : next.equals("north") ? box(0, a, 0, 16, b, 8) : box(8, a, 0, 16, b, 16);
		if (shape.startsWith("inner")) return boxes(base, step, other);
		float[] corner = new float[6];
		for (int i = 0; i < 3; i++) {
			corner[i] = Math.max(step[i], other[i]);
			corner[i + 3] = Math.min(step[i + 3], other[i + 3]);
		}
		return boxes(base, corner);
	}

	private static String side(String facing, int quarters) {
		String[] all = { "north", "east", "south", "west" };
		for (int i = 0; i < 4; i++) if (all[i].equals(facing)) return all[i + quarters & 3];
		return "north";
	}

	/** Bloğun arka yüzüne (facing'in tersine) yaslı ince parça: thick kalınlık, y0–y1 yükseklik, trim iki yandan kırpma. */
	private static float[] side(String facing, float thick, float y0, float y1, float trim) {
		switch (String.valueOf(facing)) {
			case "south": return box(trim, y0, 0, 16 - trim, y1, thick);
			case "east": return box(0, y0, trim, thick, y1, 16 - trim);
			case "west": return box(16 - thick, y0, trim, 16, y1, 16 - trim);
			default: return box(trim, y0, 16 - thick, 16 - trim, y1, 16);
		}
	}

	/** Kapı: kapalıyken facing'in arkasında, açıkken menteşe yanında durur. */
	private static float[] door(BlockDef d) {
		String f = String.valueOf(d.get("facing"));
		if ("true".equals(d.get("open"))) f = side(f, "right".equals(d.get("hinge")) ? 3 : 1);
		return side(f, 3, 0, 16, 0);
	}

	/** facing'e dik uzanan ince parça (çit kapısı). */
	private static float[] along(String facing, float from, float y0, float y1, float width) {
		return "east".equals(facing) || "west".equals(facing) ? box(from, y0, 0, 16 - from, y1, width) : box(0, y0, from, width, y1, 16 - from);
	}

	/** Ortadaki direk (a–b) ve bağlı yönlere uzanan kollar (c–e genişlik, y0–y1 yükseklik). */
	private static float[] arms(BlockDef d, float a, float b, float c, float e, float y0, float y1) {
		List<float[]> out = new ArrayList<>();
		boolean n = on(d, "north"), s = on(d, "south"), w = on(d, "west"), o = on(d, "east");
		if (!"false".equals(d.get("up"))) out.add(box(a, 0, a, b, 16, b));
		if (n) out.add(box(c, y0, 0, e, y1, 8));
		if (s) out.add(box(c, y0, 8, e, y1, 16));
		if (w) out.add(box(0, y0, c, 8, y1, e));
		if (o) out.add(box(8, y0, c, 16, y1, e));
		if (out.isEmpty()) out.add(box(a, 0, a, b, 16, b));
		return boxes(out.toArray(new float[0][]));
	}

	private static boolean on(BlockDef d, String side) {
		String v = d.get(side);
		return v != null && !v.equals("false") && !v.equals("none");
	}

	private static float[] vine(BlockDef d) {
		List<float[]> out = new ArrayList<>();
		if (on(d, "north")) out.add(box(0, 0, 0, 16, 16, 1));
		if (on(d, "south")) out.add(box(0, 0, 15, 16, 16, 16));
		if (on(d, "west")) out.add(box(0, 0, 0, 1, 16, 16));
		if (on(d, "east")) out.add(box(15, 0, 0, 16, 16, 16));
		if (on(d, "down")) out.add(box(0, 0, 0, 16, 1, 16));
		if (out.isEmpty()) out.add(box(0, 15, 0, 16, 16, 16));
		return boxes(out.toArray(new float[0][]));
	}
}
