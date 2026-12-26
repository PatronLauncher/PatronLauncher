package com.patron.pclient.builds;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.patron.pclient.gui.PcScreenTest;
import com.patron.pclient.platform.FakeGame;
import com.patron.pclient.platform.FakeTextures;
import com.patron.pclient.platform.Platform;
import com.patron.pclient.platform.RecordingGfx;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Blok değiştirme (ağaç türü, renk, taş) ve önizlemenin oyunun dokularıyla çizilmesi. */
class SwapsAndTexturesTest {
	@TempDir Path dir;

	@Test
	void familiesSwapTheMaterialAndKeepTheForm() {
		BlockFallback.Known all = n -> true;
		assertEquals(Families.WOOD, Families.family("stripped_dark_oak_log"));
		assertEquals("dark_oak", Families.material("dark_oak_stairs"));
		assertEquals("spruce_stairs", Families.swap("oak_stairs", "spruce", all));
		assertEquals("stripped_birch_log", Families.swap("stripped_oak_log", "birch", all));
		assertEquals("red_wool", Families.swap("white_wool", "red", all));
		// Tam blok bazen çoğul yazılır: "stone_bricks" → "mossy_stone_bricks".
		BlockFallback.Known only = n -> n.equals("mossy_stone_bricks");
		assertEquals("mossy_stone_bricks", Families.swap("stone_bricks", "mossy_stone_brick", only));
		// Bu sürümde olmayan karşılık önerilmez.
		assertNull(Families.swap("oak_stairs", "pale_oak", n -> !n.startsWith("pale_oak")));
		assertTrue(!Families.options("oak_planks", n -> !n.startsWith("cherry")).contains("cherry"));
		// Renk ailesi yalnızca renkli bloklarda: "red_sand" bir renk bloğu değildir.
		assertNull(Families.family("red_sand"));
		assertNull(Families.family("dirt"));
	}

	@Test
	void swappedBlueprintsKeepPropertiesAndCanDropBlocks() {
		Blueprint.Builder b = new Blueprint.Builder(20, 2, 20);
		int stairs = b.add(BlockDef.parse("oak_stairs[facing=east,half=bottom]")), stone = b.add(BlockDef.parse("stone"));
		b.set(0, 0, 0, stairs);
		b.set(19, 1, 19, stone);
		b.set(17, 0, 3, stone);
		Blueprint build = b.build();
		Map<String, String> swaps = new HashMap<>();
		swaps.put("oak_stairs", "spruce_stairs");
		swaps.put("stone", "");
		Blueprint out = build.swapped(swaps);
		assertEquals(1, out.count());
		assertEquals("spruce_stairs[facing=east,half=bottom]", out.palette[out.get(0, 0, 0)].toString());
		assertEquals(0, out.get(19, 1, 19));
		assertEquals(build, build.swapped(Collections.<String, String>emptyMap()));
		swaps.remove("stone");
		out = build.swapped(swaps);
		assertEquals("stone", out.palette[out.get(17, 0, 3)].name);
		assertEquals(3, out.count());
	}

	/** Kütük: dikeyken üstünde halka (kırmızı), yan yatınca (x=90, y=90) halka doğuda ve batıda, üstte kabuk (yeşil). */
	@Test
	void previewTexturesFollowTheModelAndItsRotation() throws IOException {
		final Map<String, byte[]> files = new HashMap<>();
		files.put("minecraft:blockstates/oak_log.json", json("{\"variants\":{\"axis=y\":{\"model\":\"minecraft:block/oak_log\"},"
			+ "\"axis=x\":{\"model\":\"minecraft:block/oak_log\",\"x\":90,\"y\":90},\"axis=z\":{\"model\":\"minecraft:block/oak_log\",\"x\":90}}}"));
		files.put("minecraft:models/block/oak_log.json", json("{\"parent\":\"minecraft:block/cube_column\",\"textures\":{\"end\":\"minecraft:block/oak_log_top\",\"side\":\"minecraft:block/oak_log\"}}"));
		files.put("minecraft:models/block/cube_column.json", json("{\"textures\":{\"particle\":\"#side\"},\"elements\":[{\"from\":[0,0,0],\"to\":[16,16,16],\"faces\":{"
			+ "\"down\":{\"texture\":\"#end\"},\"up\":{\"texture\":\"#end\"},\"north\":{\"texture\":\"#side\"},\"south\":{\"texture\":\"#side\"},"
			+ "\"west\":{\"texture\":\"#side\"},\"east\":{\"texture\":\"#side\"}}}]}"));
		files.put("minecraft:textures/block/oak_log_top.png", png(16, 0xFFFF0000, 0xFFFF0000));
		files.put("minecraft:textures/block/oak_log.png", png(16, 0xFF00FF00, 0xFF00FF00));
		final Object resources = new Object();
		FakeGame game = new FakeGame() {
			@Override public byte[] resource(String path) { return files.get(path); }
			@Override public Object resources() { return resources; }
		};
		game.gameDir = dir;
		Platform.init(game, new PcScreenTest.FakeScreens(), new FakeTextures(), RecordingGfx.FONTS, dir.resolve("config"));
		Platform.setWorld(null);
		BlockTextures.Look up = BlockTextures.of(BlockDef.parse("oak_log[axis=y]"));
		assertNotNull(up);
		assertEquals(0xFFFF0000, up.sample(BlockTextures.UP, 0.5, 1, 0.5, 0.01));
		assertEquals(0xFF00FF00, up.sample(BlockTextures.NORTH, 0.5, 0.5, 0, 0.01));
		BlockTextures.Look x = BlockTextures.of(BlockDef.parse("oak_log[axis=x]"));
		assertEquals(0xFFFF0000, x.sample(BlockTextures.EAST, 1, 0.5, 0.5, 0.01));
		assertEquals(0xFFFF0000, x.sample(BlockTextures.WEST, 0, 0.5, 0.5, 0.01));
		assertEquals(0xFF00FF00, x.sample(BlockTextures.UP, 0.5, 1, 0.5, 0.01));
		BlockTextures.Look z = BlockTextures.of(BlockDef.parse("oak_log[axis=z]"));
		assertEquals(0xFFFF0000, z.sample(BlockTextures.SOUTH, 0.5, 0.5, 1, 0.01));
		assertEquals(0xFF00FF00, z.sample(BlockTextures.EAST, 1, 0.5, 0.5, 0.01));
		// Bilinmeyen blok: önizleme düz renge döner.
		assertNull(BlockTextures.of(BlockDef.parse("mystery_block")));
	}

	@Test
	void farAwayTexturesUseSmallerAveragedCopies() {
		BufferedImage checker = new BufferedImage(4, 8, BufferedImage.TYPE_INT_ARGB);
		for (int y = 0; y < 8; y++) for (int x = 0; x < 4; x++) checker.setRGB(x, y, (x + y) % 2 == 0 ? 0xFFFFFFFF : 0xFF000000);
		// Canlı dokular kareleri alt alta dizer: yalnızca ilk kare alınır.
		BlockTextures.Face f = BlockTextures.decode(checker, -1);
		assertEquals(4, f.size);
		assertEquals(3, f.mips.length);
		int far = f.mips[2][0];
		assertEquals(0xFF, far >>> 24);
		assertTrue(Math.abs((far >> 16 & 255) - 127) <= 1, Integer.toHexString(far));
		assertEquals(Arrays.asList(1, 0, 0, 0, 1, 0, 0, 0, 1), box(BlockTextures.rotation(0, 360)));
	}

	private static java.util.List<Integer> box(int[] a) {
		Integer[] out = new Integer[a.length];
		for (int i = 0; i < a.length; i++) out[i] = a[i];
		return Arrays.asList(out);
	}

	private static byte[] json(String text) { return text.getBytes(StandardCharsets.UTF_8); }

	private static byte[] png(int size, int a, int b) throws IOException {
		BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
		for (int y = 0; y < size; y++) for (int x = 0; x < size; x++) image.setRGB(x, y, (x + y) % 2 == 0 ? a : b);
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		ImageIO.write(image, "png", out);
		return out.toByteArray();
	}
}
