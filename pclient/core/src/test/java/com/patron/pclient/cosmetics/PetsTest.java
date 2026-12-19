package com.patron.pclient.cosmetics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Petin oyuncuyu izlemesi: yer seçimi, yükseklik, duruşlar. */
class PetsTest {
	private static final double FRAME = 1 / 60.0;

	/** Blok başına üst yüzey yüksekliği; NaN boş. */
	private interface Solid { double top(int x, int y, int z); }

	private static Pets.Ground ground(Solid s) {
		return (x, y, z, fluid) -> fluid ? Double.NaN : s.top(x, y, z);
	}

	private static double full(boolean solid, int y) { return solid ? y + 1 : Double.NaN; }

	private static final Pets.Ground FLAT = ground((x, y, z) -> full(y < 64, y));

	/** Oyuncu saniyede speed blokla +z yönünde yürür (yaw 0). */
	private static final class Walk {
		Pets.Follower pet;
		double t = 100, x = 0.5, y = 64, z = 0.5;

		void go(double seconds, double speed, float yaw, boolean sneak, Pets.Ground g) {
			for (double end = t + seconds; t < end; t += FRAME) {
				z += speed * FRAME;
				pet = Pets.follow(pet, t, x, y, z, yaw, sneak, g);
			}
		}

		double away() { return Math.hypot(pet.x - x, pet.z - z); }
	}

	@Test
	void waitsAtTheRightBehindThePlayerAndLooksAtThem() {
		Walk w = new Walk();
		w.go(1, 0, 0, false, FLAT);
		// yaw 0: ön +z, sağ -x.
		assertEquals(0.5 - 1.25, w.pet.x, 1e-6);
		assertEquals(0.5 - 0.5, w.pet.z, 1e-6);
		assertEquals(64, w.pet.y, 1e-6);
		assertEquals(-68, w.pet.yaw, 1, "oyuncuya bakar");
		assertEquals(CosmeticPack.State.IDLE, w.pet.state);
		w.go(1, 0, 140, false, FLAT);
		assertEquals(0.5 - 1.25, w.pet.x, 1e-6, "oyuncu çevresine bakarken pet kıpırdamaz");
		w.go(1, 0, 140, true, FLAT);
		assertEquals(CosmeticPack.State.SNEAK, w.pet.state);
	}

	@Test
	void walksAndRunsAlongThenStops() {
		Walk w = new Walk();
		w.go(3, 4.3, 0, false, FLAT);
		assertEquals(CosmeticPack.State.WALK, w.pet.state);
		assertEquals(0, w.pet.yaw, 2, "gittiği yöne bakar");
		assertTrue(w.away() < 1.7, "geride kaldı: " + w.away());
		w.go(3, 5.6, 0, false, FLAT);
		assertEquals(CosmeticPack.State.SPRINT, w.pet.state);
		assertTrue(w.away() < 1.8, "geride kaldı: " + w.away());
		w.go(3, 40, 0, false, FLAT);
		assertTrue(w.away() < 4.2, "elytra hızında da yanında: " + w.away());
		w.go(2, 0, 0, false, FLAT);
		assertEquals(CosmeticPack.State.IDLE, w.pet.state);
		w.z += 500;
		w.go(FRAME, 0, 0, false, FLAT);
		assertTrue(w.away() < 1.5, "ışınlanan oyuncunun yanında belirir");
	}

	@Test
	void goesAroundWallsAndEdgesAndClimbsSteps() {
		// Oyuncunun sağında duvar: pet solda durur.
		Walk w = new Walk();
		w.go(1, 0, 0, false, ground((x, y, z) -> full(y < 64 || x < 0 && y < 70, y)));
		assertTrue(w.pet.x > 1, "duvarın içinde: " + w.pet.x);
		// Sağında uçurum: boşlukta durmaz.
		w = new Walk();
		w.go(1, 0, 0, false, ground((x, y, z) -> full(y < 64 && x >= 0, y)));
		assertTrue(w.pet.x > 1, "boşlukta: " + w.pet.x);
		// Bir blok yüksek yere çıkar, yarım bloğun üstünde durur.
		w = new Walk();
		w.go(1, 0, 0, false, ground((x, y, z) -> full(y < (x < 0 ? 65 : 64), y)));
		assertEquals(65, w.pet.y, 1e-3);
		w = new Walk();
		w.go(1, 0, 0, false, ground((x, y, z) -> y < 64 ? y + 1 : y == 64 && x < 0 ? 64.5 : Double.NaN));
		assertEquals(64.5, w.pet.y, 1e-3);
	}

	@Test
	void staysDownForAJumpAndFliesWhenThePlayerDoes() {
		Walk w = new Walk();
		w.go(1, 0, 0, false, FLAT);
		w.y = 65.25;
		w.go(0.5, 0, 0, false, FLAT);
		assertEquals(64, w.pet.y, 1e-6, "zıplayınca yerde kalır");
		w.y = 80;
		w.go(1, 0, 0, false, FLAT);
		w.go(1, 8, 0, false, FLAT);
		assertEquals(80, w.pet.y, 0.05);
		assertEquals(CosmeticPack.State.FLY, w.pet.state);
		w.y = 64;
		w.go(1, 0, 0, false, FLAT);
		assertEquals(64, w.pet.y, 0.01);
		assertEquals(CosmeticPack.State.IDLE, w.pet.state);
	}

	@Test
	void floatsOnWaterAndSwimsBesideADiver() {
		Pets.Ground sea = (x, y, z, fluid) -> !fluid ? full(y < 50, y) : y >= 50 && y < 64 ? y == 63 ? 63.9 : y + 1 : Double.NaN;
		Walk w = new Walk();
		w.y = 63.4;
		w.go(1, 0, 0, false, sea);
		assertEquals(63.9, w.pet.y, 1e-3);
		w.y = 55;
		w.go(2, 0, 0, false, sea);
		assertEquals(55, w.pet.y, 0.01);
	}

	@Test
	void modelTurnsIntoTheWorld() {
		// Modelin ayağının altındaki ön nokta (y 24/16, z -1) yaw 0'da +z'ye, yaw 90'da -x'e bakar.
		float[] v = { 0, 1.5f, -1, 0.25f, 0.75f, 0, -1, 0 };
		float[] south = Pets.world(v, 0, 1), west = Pets.world(v, 90, 1);
		assertEquals(0, south[0], 1e-5);
		assertEquals(0, south[1], 1e-5);
		assertEquals(1, south[2], 1e-5);
		assertEquals(1, south[6], 1e-5, "yukarı bakan yüz yukarı bakar");
		assertEquals(-1, west[0], 1e-5);
		assertEquals(0.25f, west[3]);
	}
}
