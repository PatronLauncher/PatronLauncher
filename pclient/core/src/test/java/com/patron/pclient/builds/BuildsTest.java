package com.patron.pclient.builds;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class BuildsTest {
	private static final Path DIR = Paths.get("src/test/resources/builds");
	/** Örneklerin paleti: PatronBuilds/tools/export.py ile yazıldı; hücre (x*31 + y*7 + z*13) % 19, (x+y+z) % 4 == 0 boş. */
	private static final String[] PALETTE = new String[19];

	static {
		PALETTE[0] = "stone";
		PALETTE[1] = "oak_stairs[facing=east,half=bottom,shape=straight,waterlogged=false]";
		PALETTE[2] = "oak_log[axis=x]";
		String[] wool = "white orange magenta light_blue yellow lime pink gray light_gray cyan purple blue brown green red black".split(" ");
		for (int i = 0; i < 16; i++) PALETTE[3 + i] = wool[i] + "_wool";
	}

	private static Blueprint read(String file) throws IOException { return BuildFile.read(Files.readAllBytes(DIR.resolve(file))); }

	@Test
	void everyFormatGivesTheSameBuild() throws IOException {
		for (String file : new String[] { "sample.litematic", "sample3.schem", "sample2.schem", "sample.nbt", "sample.schematic" }) {
			Blueprint b = read(file);
			assertEquals("7x5x3", b.sx + "x" + b.sy + "x" + b.sz, file);
			assertEquals(79, b.count(), file);
			for (int y = 0; y < 5; y++)
				for (int z = 0; z < 3; z++)
					for (int x = 0; x < 7; x++) {
						BlockDef want = (x + y + z) % 4 == 0 ? BlockDef.AIR : BlockDef.parse(PALETTE[(x * 31 + y * 7 + z * 13) % 19]);
						BlockDef got = b.at(x, y, z);
						assertEquals(want.name, got.name, file + " " + x + "," + y + "," + z);
						if (want.get("facing") != null) assertEquals("east", got.get("facing"), file);
						if (want.get("axis") != null) assertEquals("x", got.get("axis"), file);
					}
		}
	}

	@Test
	void brokenAndOversizedFilesAreRefused() throws IOException {
		byte[] good = Files.readAllBytes(DIR.resolve("sample.litematic"));
		assertThrows(IOException.class, () -> BuildFile.read(Arrays.copyOf(good, good.length / 2)));
		assertThrows(IOException.class, () -> BuildFile.read("merhaba".getBytes(StandardCharsets.UTF_8)));
		assertThrows(IOException.class, () -> BuildFile.read(new byte[0]));
		assertThrows(IllegalArgumentException.class, () -> new Blueprint.Builder(513, 1, 1));
		// Boyu 2 milyar yazan dizi bellek ayırmadan reddedilir.
		byte[] huge = { 10, 0, 0, 7, 0, 1, 'a', 0x7f, -1, -1, -1, 0 };
		assertThrows(IOException.class, () -> BuildFile.read(huge));
	}

	@Test
	void fourTurnsAndTwoMirrorsComeBack() throws IOException {
		Blueprint b = read("sample.litematic"), r = b;
		for (int i = 0; i < 4; i++) r = r.turned(1, false);
		Blueprint m = b.turned(0, true).turned(0, true), half = b.turned(2, false), twice = b.turned(1, false).turned(1, false);
		for (int y = 0; y < 5; y++)
			for (int z = 0; z < 3; z++)
				for (int x = 0; x < 7; x++) {
					assertEquals(b.at(x, y, z), r.at(x, y, z));
					assertEquals(b.at(x, y, z), m.at(x, y, z));
					assertEquals(half.at(x, y, z), twice.at(x, y, z));
				}
		assertEquals(b.count(), r.count());
		Blueprint q = b.turned(1, false);
		assertEquals("3x5x7", q.sx + "x" + q.sy + "x" + q.sz);
		// Kuzeybatı köşesi saat yönünde dönünce kuzeydoğu köşesine gider.
		assertEquals(b.at(1, 0, 0).name, q.at(2, 0, 1).name);
	}

	@Test
	void statesTurnLikeTheGame() {
		assertEquals("oak_stairs[facing=south,half=top,shape=outer_left]", turn("oak_stairs[facing=east,half=top,shape=outer_left]", 1, false));
		assertEquals("oak_stairs[facing=west,half=top,shape=outer_right]", turn("oak_stairs[facing=east,half=top,shape=outer_left]", 0, true));
		assertEquals("oak_log[axis=z]", turn("oak_log[axis=x]", 1, false));
		assertEquals("rail[shape=south_west]", turn("rail[shape=south_east]", 1, false));
		assertEquals("rail[shape=ascending_west]", turn("rail[shape=ascending_east]", 2, false));
		assertEquals("rail[shape=east_west]", turn("rail[shape=north_south]", 3, false));
		assertEquals("oak_sign[rotation=6]", turn("oak_sign[rotation=2]", 1, false));
		assertEquals("oak_sign[rotation=14]", turn("oak_sign[rotation=2]", 0, true));
		assertEquals("vine[east=true,north=false,south=false,up=false,west=false]", turn("vine[east=false,north=true,south=false,up=false,west=false]", 1, false));
		assertEquals("oak_door[facing=west,hinge=right]", turn("oak_door[facing=east,hinge=left]", 0, true));
	}

	private static String turn(String state, int q, boolean mirror) { return Turn.apply(BlockDef.parse(state), q, mirror).toString(); }

	@Test
	void legacyBlocksGoBothWays() {
		assertEquals("oak_stairs[facing=west,half=top,shape=straight]", LegacyBlocks.state(53, 5).toString());
		// Durgun su ve lav, eski çalı ve açık karşılaştırıcı da kaybolmaz.
		assertEquals("water[level=0]", LegacyBlocks.state(9, 0).toString());
		assertEquals("lava[level=0]", LegacyBlocks.state(11, 0).toString());
		assertEquals("dead_bush", LegacyBlocks.state(32, 0).toString());
		assertEquals("comparator", LegacyBlocks.state(150, 1).name);
		assertEquals(53 << 4 | 5, LegacyBlocks.id(BlockDef.parse("oak_stairs[facing=west,half=top,shape=inner_left,waterlogged=true]"), 197));
		assertEquals(44 << 4 | 8 | 5, LegacyBlocks.id(BlockDef.parse("stone_brick_slab[type=top]"), 197));
		assertEquals(64 << 4 | 5, LegacyBlocks.id(BlockDef.parse("oak_door[facing=south,half=lower,hinge=left,open=true,powered=false]"), 197));
		assertEquals(64 << 4 | 8, LegacyBlocks.id(BlockDef.parse("oak_door[facing=south,half=upper,hinge=left,open=false,powered=false]"), 197));
		// 50:0 oyunda yere konan meşaledir; doğuya bakan duvar meşalesi 50:1 olmalı.
		assertEquals(50 << 4 | 1, LegacyBlocks.id(BlockDef.parse("wall_torch[facing=east]"), 197));
		assertEquals(76 << 4 | 1, LegacyBlocks.id(BlockDef.parse("redstone_wall_torch[facing=east,lit=true]"), 197));
		assertEquals(-1, LegacyBlocks.id(BlockDef.parse("observer[facing=up]"), 197));
		assertEquals(218, LegacyBlocks.id(BlockDef.parse("observer[facing=up]"), 255) >> 4);
	}

	private static List<String> modernBlocks() throws IOException { return Files.readAllLines(DIR.resolve("blocks-26.3.txt")); }

	/** 26.3'teki her bloğun 1.8.9 ve 1.12.2'de ya bir karşılığı vardır ya da bilerek atlanır ("-"). */
	@Test
	void everyModernBlockHasAnOldCounterpart() throws IOException {
		Set<String> skipped = new HashSet<>(Arrays.asList("air", "cave_air", "void_air", "barrier", "light", "jigsaw", "structure_block", "structure_void", "command_block",
			"chain_command_block", "repeating_command_block", "moving_piston", "test_block", "test_instance_block"));
		for (int max : new int[] { 197, 255 }) {
			List<String> missing = new ArrayList<>();
			for (String name : modernBlocks()) {
				if (skipped.contains(name) || BlockFallback.skips(name)) continue;
				if (BlockFallback.adapt(BlockDef.parse(name), n -> LegacyBlocks.has(n, max)) == null) missing.add(name);
			}
			assertTrue(missing.isEmpty(), max + ": " + missing.size() + " " + missing);
		}
	}

	/** Kurallarda yazılan her ad 26.3'te ya da eski tabloda gerçekten var (yazım hatası olmasın). */
	@Test
	void fallbackRulesUseRealNames() throws IOException {
		Set<String> names = new HashSet<>(modernBlocks());
		names.addAll(Arrays.asList("grass", "chain", "grass_path", "-"));
		List<String> bad = new ArrayList<>();
		for (String line : LegacyBlocks.lines("fallback.txt")) {
			if (line.startsWith("@") || line.startsWith("*")) continue;
			for (String n : line.replace(" >", "").split(" +")) if (!names.contains(n)) bad.add(n);
		}
		assertTrue(bad.isEmpty(), bad.toString());
	}

	@Test
	void fallbackKeepsShapeAndDirection() {
		BlockFallback.Known old = n -> LegacyBlocks.has(n, 197);
		assertEquals("stone_brick_stairs[facing=north,half=top]", BlockFallback.adapt(BlockDef.parse("deepslate_tile_stairs[facing=north,half=top]"), old).toString());
		assertEquals("birch_door[half=upper]", BlockFallback.adapt(BlockDef.parse("cherry_door[half=upper]"), old).toString());
		assertEquals("red_sandstone_slab", BlockFallback.adapt(BlockDef.parse("waxed_exposed_cut_copper_slab"), old).toString());
		assertEquals("white_wool", BlockFallback.adapt(BlockDef.parse("white_concrete"), old).toString());
		assertEquals("spruce_log[axis=x]", BlockFallback.adapt(BlockDef.parse("stripped_spruce_log[axis=x]"), old).toString());
		assertEquals("glowstone[hanging=true]", BlockFallback.adapt(BlockDef.parse("soul_lantern[hanging=true]"), old).toString());
		assertEquals("torch[hanging=false]", BlockFallback.adapt(BlockDef.parse("lantern[hanging=false]"), old).toString());
		assertNull(BlockFallback.adapt(BlockDef.parse("pink_petals"), old));
		BlockDef stone = BlockDef.parse("stone");
		assertSame(stone, BlockFallback.adapt(stone, old));
	}

	/** Bölümler en yakından başlar, görünmeyenler elenir; kalkınca bütün çizimler silinir. */
	@Test
	void ghostPreparesNearestFirstAndFreesEverything() {
		List<String> made = new ArrayList<>(), freed = new ArrayList<>();
		Ghost.Painter painter = new Ghost.Painter() {
			@Override public boolean has(String name) { return true; }
			@Override public Object state(BlockDef def) { return def; }
			@Override public Object mesh(Ghost ghost, int x, int y, int z) {
				made.add(x + "," + y + "," + z);
				return made.get(made.size() - 1);
			}
			@Override public void free(Object mesh) { freed.add((String) mesh); }
			@Override public Object models() { return "models"; }
			@Override public Object boxes(List<Boxes.Box> boxes) { return null; }
		};
		Blueprint.Builder b = new Blueprint.Builder(64, 16, 16);
		for (int x = 0; x < 64; x++) if (x < 16 || x >= 32) b.set(x, 0, 0, b.add(BlockDef.parse("stone")));
		Ghost g = Ghost.show(b.build(), 100, 0, 0, painter);
		assertEquals(3, g.pending());
		while (g.pending() > 0) g.prepare(200, 8, 8);
		assertEquals(Arrays.asList("48,0,0", "32,0,0", "0,0,0"), made);
		assertEquals(Arrays.asList("0,0,0", "32,0,0", "48,0,0"), g.visible(new Eye(200, 8, 8, -1, 0, 0, 0, 1, 0, 0.5, 1)));
		assertTrue(g.visible(new Eye(200, 8, 8, 1, 0, 0, 0, 1, 0, 0.5, 1)).isEmpty());
		Ghost.hide(g);
		assertTrue(Ghost.all().isEmpty());
		assertEquals(3, freed.size());
	}

	@Test
	void aBuildBeyondTheLimitsSaysSoInsteadOfBroken() {
		Blueprint.TooBig big = assertThrows(Blueprint.TooBig.class, () -> new Blueprint.Builder(Blueprint.MAX_SIDE + 1, 1, 1));
		assertTrue(Blueprint.tooBig(new RuntimeException(new java.util.concurrent.CompletionException(big))));
		assertTrue(!Blueprint.tooBig(new IOException("bozuk")));
	}
}
