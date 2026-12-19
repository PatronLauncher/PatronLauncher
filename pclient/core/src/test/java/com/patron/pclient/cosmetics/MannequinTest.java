package com.patron.pclient.cosmetics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import com.patron.pclient.platform.Http;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

/** Vitrin çizimi; sonuçlar build/mannequin altına PNG olarak yazılır. */
class MannequinTest {
	/** Sitenin örnek kozmetikleri (varsa gerçek dokularla, yoksa düz renkle). */
	private static final Path SAMPLES = Paths.get("..", "..", "..", "PatronLauncherWeb", "cosmetics", "samples");

	private static byte[] resource(String path) throws IOException {
		try (InputStream in = MannequinTest.class.getResourceAsStream(path)) {
			return Http.readAll(in);
		}
	}

	private static Pixels skin() throws IOException { return Pixels.of(resource("/assets/pclient/textures/gui/default_skin.png")); }

	private static Pixels texture(String name, int w, int h) throws IOException {
		Path p = SAMPLES.resolve(name);
		if (Files.isRegularFile(p)) return Pixels.of(Files.readAllBytes(p));
		BufferedImage plain = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
		for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) plain.setRGB(x, y, 0xFFCC6622);
		return new Pixels(plain);
	}

	private static Dress dress(String slot) throws IOException {
		if (slot.equals("cape")) return new Dress("cape", slot, null, texture("ember-cape.png", 64, 32), null);
		String name = slot.equals("hat") ? "star-crown" : slot.equals("aura") ? "rune-circle" : slot.equals("pet") ? "ember-fox" : "phoenix-wings";
		CosmeticPack pack = new CosmeticPack(new JsonParser().parse(new String(resource("/cosmetics/" + name + ".json"), StandardCharsets.UTF_8)).getAsJsonObject());
		return new Dress(slot, slot, pack, texture(name + ".png", 64, 64), slot.equals("hat") ? texture(name + ".emissive.png", 64, 64) : null);
	}

	private static void save(String name, int[] px, int w, int h) throws IOException {
		BufferedImage image = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
		image.setRGB(0, 0, w, h, px, 0, w);
		File dir = new File("build/mannequin");
		dir.mkdirs();
		ImageIO.write(image, "png", new File(dir, name + ".png"));
	}

	/** Tek başına çizilen kozmetik her yönden tuvalin içinde kalır ve onu doldurur. */
	@Test
	void anItemAloneFillsTheCanvasFromEverySide() throws IOException {
		int w = 400, h = 360;
		int[] px = new int[w * h];
		for (String slot : new String[] { "cape", "wings", "hat", "aura", "pet" }) for (int yaw = 0; yaw < 360; yaw += 45) {
			Mannequin m = new Mannequin();
			m.yaw = yaw;
			m.pitch = -7;
			m.alone(px, w, h, h * 0.47f, dress(slot), Mannequin.Pose.IDLE, Mannequin.Pose.IDLE, 1, 0.4, 1);
			int x1 = w, x2 = 0, y1 = h, y2 = 0;
			for (int i = 0; i < px.length; i++) if (px[i] != 0) {
				x1 = Math.min(x1, i % w);
				x2 = Math.max(x2, i % w);
				y1 = Math.min(y1, i / w);
				y2 = Math.max(y2, i / w);
			}
			assertTrue(x1 > 0 && x2 < w - 1 && y1 > 0 && y2 < h - 1, slot + " taşıyor: " + yaw);
			// Dört ayaklı pet yandan geniştir.
			if (yaw % 180 == (slot.equals("pet") ? 90 : 0)) assertTrue(x2 - x1 > w * 0.55 || y2 - y1 > h * 0.55, slot + " küçük: " + yaw + " " + (x2 - x1) + "x" + (y2 - y1));
			if (yaw == 45 || yaw == 225) save("alone-" + slot + "-" + yaw, px, w, h);
		}
	}

	private static int painted(int[] px) {
		int n = 0;
		for (int p : px) if (p >>> 24 > 0) n++;
		return n;
	}

	@Test
	void everyPoseIsDrawnWithWhatThePlayerWears() throws IOException {
		Pixels skin = skin();
		List<Dress> worn = new ArrayList<>(Arrays.asList(dress("cape"), dress("wings"), dress("hat")));
		Mannequin m = new Mannequin();
		int w = 300, h = 360, bare = 0;
		for (Mannequin.Pose pose : Mannequin.Pose.values()) for (int yaw : new int[] { 25, 205 }) {
			int[] px = new int[w * h];
			m.yaw = yaw;
			m.pitch = -8;
			m.draw(px, w, h, 130, w / 2f, h / 2f, skin, false, Collections.<Dress>emptyList(), pose, pose, 1, 0.4);
			bare = painted(px);
			m.draw(px, w, h, 130, w / 2f, h / 2f, skin, yaw == 25, worn, pose, pose, 1, 0.4);
			save(pose + "-" + yaw, px, w, h);
			assertTrue(bare > 8000 && painted(px) > bare, pose + " " + yaw);
			assertEquals(0, px[0] >>> 24, "zemin saydam kalır");
		}
	}

	@Test
	void theCardShowsTheWholeCosmetic() throws IOException {
		Mannequin m = new Mannequin();
		for (String slot : new String[] { "cape", "wings", "hat" }) {
			int[] px = new int[256 * 256];
			m.yaw = Dress.behind(slot) ? 205 : 28;
			m.pitch = -10;
			m.portrait(px, 256, 256, skin(), false, dress(slot), 0.4);
			save("card-" + slot, px, 256, 256);
			for (int i = 0; i < 256; i++) assertTrue(px[i * 256] >>> 24 == 0 && px[i * 256 + 255] >>> 24 == 0, slot + " kenarda kesilmez");
		}
	}

	/** Oyuncu eğilse de uçsa da pet yanında, yerde durur; kartında yalnızca kendisi vardır. */
	@Test
	void thePetStandsBesideThePlayer() throws IOException {
		Mannequin m = new Mannequin();
		m.yaw = 25;
		m.pitch = -8;
		int w = 400, h = 360;
		List<Integer> left = new ArrayList<>();
		for (Mannequin.Pose pose : new Mannequin.Pose[] { Mannequin.Pose.IDLE, Mannequin.Pose.FLY }) {
			int[] bare = new int[w * h], px = new int[w * h];
			m.draw(bare, w, h, 110, w / 2f, h / 2f, skin(), false, Collections.<Dress>emptyList(), pose, pose, 1, 0.4);
			m.draw(px, w, h, 110, w / 2f, h / 2f, skin(), false, Collections.singletonList(dress("pet")), pose, pose, 1, 0.4);
			save("pet-" + pose, px, w, h);
			assertTrue(painted(px) > painted(bare) + 2000, "pet görünür: " + pose);
			int lowest = 0;
			for (int i = 0; i < px.length; i++) if (px[i] != 0 && i % w < w / 4) lowest = Math.max(lowest, i / w);
			left.add(lowest);
		}
		assertEquals(left.get(0), left.get(1), 12);
		int[] card = new int[256 * 256];
		m.portrait(card, 256, 256, skin(), false, dress("pet"), 0.4);
		save("card-pet", card, 256, 256);
		for (int i = 0; i < 256; i++) assertTrue(card[i * 256] >>> 24 == 0 && card[i * 256 + 255] >>> 24 == 0, "kenarda kesilmez");
	}

	@Test
	void aNewlyWornCosmeticFlashesWhite() throws IOException {
		int[] calm = new int[200 * 240], bright = new int[200 * 240];
		Mannequin m = new Mannequin();
		List<Dress> hat = Collections.singletonList(dress("hat"));
		m.draw(calm, 200, 240, 90, 100, 120, skin(), false, hat, Mannequin.Pose.IDLE, Mannequin.Pose.IDLE, 1, 0);
		m.flashId = "hat";
		m.flash = 1;
		m.draw(bright, 200, 240, 90, 100, 120, skin(), false, hat, Mannequin.Pose.IDLE, Mannequin.Pose.IDLE, 1, 0);
		assertNotEquals(Arrays.hashCode(calm), Arrays.hashCode(bright));
	}

	/** Gardırop her karede bir kez çizer: yavaşlarsa menü takılır. */
	@Test
	void aFrameIsCheap() throws IOException {
		List<Dress> worn = Arrays.asList(dress("cape"), dress("wings"), dress("hat"));
		Pixels skin = skin();
		Mannequin m = new Mannequin();
		int[] px = new int[640 * 800];
		long best = Long.MAX_VALUE;
		for (int i = 0; i < 120; i++) {
			long t = System.nanoTime();
			m.yaw = i * 3;
			m.draw(px, 640, 800, 290, 320, 400, skin, false, worn, Mannequin.Pose.WALK, Mannequin.Pose.WALK, 1, i / 60.0);
			best = Math.min(best, System.nanoTime() - t);
		}
		System.out.println("mannequin frame ms: " + best / 1e6);
		assertTrue(best < 25_000_000, "kare " + best / 1e6 + " ms");
	}
}
