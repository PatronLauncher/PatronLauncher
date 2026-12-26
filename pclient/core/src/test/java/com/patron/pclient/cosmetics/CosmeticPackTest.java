package com.patron.pclient.cosmetics;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.patron.pclient.cosmetics.CosmeticPack.Mesh;
import com.patron.pclient.cosmetics.CosmeticPack.Part;
import com.patron.pclient.cosmetics.CosmeticPack.State;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Sitenin derlediği gerçek dosyalar (cosmetics/samples) ve elle hesaplanmış küçük modeller. */
class CosmeticPackTest {
	private static CosmeticPack fixture(String name) {
		return new CosmeticPack(new JsonParser().parse(new InputStreamReader(
			CosmeticPackTest.class.getResourceAsStream("/cosmetics/" + name), StandardCharsets.UTF_8)).getAsJsonObject());
	}

	private static CosmeticPack pack(String bones, String anims) {
		return new CosmeticPack(new JsonParser().parse("{\"v\":1,\"bones\":[" + bones + "],\"anims\":{" + anims + "}}").getAsJsonObject());
	}

	private static String bone(int parent, String attach, String pivot, String rot, String quads) {
		return "{\"name\":\"b\",\"parent\":" + parent + ",\"attach\":" + attach + ",\"pivot\":" + pivot + ",\"rot\":" + rot + ",\"quads\":[" + quads + "]}";
	}

	/** Ön yüz (z = 0), 16×16 birim: normali oyuncunun önüne (-z) bakar. */
	private static final String FRONT = "[16,0,0,1,0, 0,0,0,0,0, 0,16,0,0,1, 16,16,0,1,1]";

	private static float[] xyz(Mesh m, int vertex) {
		float[] v = m.vertices;
		return new float[] { v[vertex * 8], v[vertex * 8 + 1], v[vertex * 8 + 2] };
	}

	@Test
	void verticesAreInBlocksRelativeToTheBodyPart() {
		List<Mesh> body = pack(bone(-1, "\"body\"", "[0,0,0]", "[0,0,0]", FRONT), "").mesh(State.IDLE, State.IDLE, 1, 0);
		assertEquals(1, body.size());
		assertEquals(Part.BODY, body.get(0).part);
		assertArrayEquals(new float[] { 1, 0, 0 }, xyz(body.get(0), 0), 1e-5f);
		assertArrayEquals(new float[] { 0, 0, -1 }, new float[] { body.get(0).vertices[5], body.get(0).vertices[6], body.get(0).vertices[7] }, 1e-5f);
		Mesh arm = pack(bone(-1, "\"rightArm\"", "[0,0,0]", "[0,0,0]", FRONT), "").mesh(State.IDLE, State.IDLE, 1, 0).get(0);
		assertArrayEquals(new float[] { 21 / 16f, -2 / 16f, 0 }, xyz(arm, 0), 1e-5f);
	}

	/** Sitenin sınırları (pack.ts LIMITS): 128 kemik, 800 küp × 6 yüz. */
	@Test
	void theLargestModelTheSiteAcceptsLoads() {
		StringBuilder bones = new StringBuilder();
		for (int b = 0, left = 4800; b < 128; b++) {
			int n = b == 127 ? left : 37;
			left -= n;
			bones.append(b == 0 ? "" : ",").append(bone(b - 1, b == 0 ? "\"body\"" : "null", "[0,0,0]", "[0,0,1]", String.join(",", java.util.Collections.nCopies(n, FRONT))));
		}
		assertEquals(4800 * 4 * CosmeticPack.STRIDE, pack(bones.toString(), "").mesh(State.IDLE, State.IDLE, 1, 0).get(0).vertices.length);
		String many = String.join(",", java.util.Collections.nCopies(4801, FRONT));
		assertThrows(IllegalArgumentException.class, () -> pack(bone(-1, "\"body\"", "[0,0,0]", "[0,0,0]", many), ""));
	}

	@Test
	void childBonesFollowTheirParents() {
		// Üst kemik z'de 90° döner (x → y), alt kemik kendi merkezi (16, 0, 0) çevresinde bir 90° daha.
		String bones = bone(-1, "\"body\"", "[0,0,0]", "[0,0,90]", "") + "," + bone(0, "null", "[16,0,0]", "[0,0,90]", "[32,0,0,0,0, 16,0,0,0,0, 16,16,0,0,0, 32,16,0,0,0]");
		Mesh m = pack(bones, "").mesh(State.IDLE, State.IDLE, 1, 0).get(0);
		assertArrayEquals(new float[] { -1, 1, 0 }, xyz(m, 0), 1e-5f);
		assertArrayEquals(new float[] { 0, 1, 0 }, xyz(m, 1), 1e-5f);
	}

	@Test
	void animationsPlayPerStateAndBlend() {
		String idle = "\"idle\":{\"len\":2,\"tracks\":[{\"bone\":0,\"ch\":\"pos\",\"keys\":[[0,0,0,0,0],[2,16,0,0,0]]}]}";
		String fly = "\"fly\":{\"len\":0,\"tracks\":[{\"bone\":0,\"ch\":\"scale\",\"keys\":[[0,2,2,2,0]]}]}";
		CosmeticPack p = pack(bone(-1, "\"body\"", "[0,0,0]", "[0,0,0]", FRONT), idle + "," + fly);
		assertEquals(1.5f, xyz(p.mesh(State.IDLE, State.IDLE, 1, 1).get(0), 0)[0], 1e-5f);
		assertEquals(1.5f, xyz(p.mesh(State.IDLE, State.WALK, 1, 5).get(0), 0)[0], 1e-5f, "olmayan durumda idle oynar ve döner");
		assertEquals(2f, xyz(p.mesh(State.IDLE, State.FLY, 1, 1).get(0), 0)[0], 1e-5f);
		// Yarı yolda: konum 0,25 blok, ölçek 1,5.
		assertEquals(1.75f, xyz(p.mesh(State.IDLE, State.FLY, 0.5f, 1).get(0), 0)[0], 1e-5f);
	}

	@Test
	void theSitesOwnFilesLoad() {
		CosmeticPack wings = fixture("phoenix-wings.json");
		assertTrue(wings.animated());
		List<Mesh> meshes = wings.mesh(State.IDLE, State.IDLE, 1, 0.75);
		assertEquals(1, meshes.size());
		// Kanatlar sırtta (z > 0) ve iki yana eşit açılır.
		float minX = 9, maxX = -9, minZ = 9;
		for (int i = 0; i < meshes.get(0).vertices.length / 8; i++) {
			float[] p = xyz(meshes.get(0), i);
			minX = Math.min(minX, p[0]);
			maxX = Math.max(maxX, p[0]);
			minZ = Math.min(minZ, p[2]);
		}
		assertEquals(maxX, -minX, 0.06f);
		assertTrue(maxX > 0.7f, "açıklık " + maxX);
		assertTrue(minZ > 0.1f, "z " + minZ);
		CosmeticPack crown = fixture("star-crown.json");
		assertFalse(crown.animated());
		assertEquals(Part.HEAD, crown.mesh(State.IDLE, State.IDLE, 1, 0).get(0).part);
	}

	@Test
	void brokenFilesAreRefused() {
		assertThrows(IllegalArgumentException.class, () -> new CosmeticPack(new JsonObject()));
		assertThrows(IllegalArgumentException.class, () -> pack(bone(0, "null", "[0,0,0]", "[0,0,0]", FRONT), ""));
		assertThrows(IllegalArgumentException.class, () -> pack(bone(-1, "\"tail\"", "[0,0,0]", "[0,0,0]", FRONT), ""));
		assertThrows(IllegalArgumentException.class, () -> pack(bone(-1, "\"body\"", "[0,0,0]", "[0,0,0]", "[1,2,3]"), ""));
	}
}
