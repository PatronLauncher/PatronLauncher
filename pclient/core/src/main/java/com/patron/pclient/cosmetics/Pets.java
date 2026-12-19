package com.patron.pclient.cosmetics;

import com.patron.pclient.modules.CosmeticsModule;
import com.patron.pclient.platform.Platform;
import com.patron.pclient.platform.Texture;
import java.util.List;
import java.util.UUID;

/**
 * Oyuncunun yanında dolaşan pet. Dünyada bir varlık değildir: yalnızca PClient'ın çizdiği bir görüntüdür, hiçbir şeye
 * çarpmaz ve sunucu ondan habersizdir. Oyuncu yürürken sağ arkasından gelir, durunca olduğu yerde kalıp oyuncuya bakar.
 * Sürüm katmanı her karede {@link #draw} çağırır; yol bulma, yürüyüş ve köşe hesabı bütün sürümlerde buradadır.
 */
public final class Pets {
	/**
	 * Bir bloğun petin durabileceği yüzeyi (dünya yüksekliği): fluid ise içindeki sıvının, değilse çarpışma kutusunun üstü;
	 * yoksa NaN. Yüklenmemiş yer boştur.
	 */
	public interface Ground {
		double top(int x, int y, int z, boolean fluid);
	}

	/** Sürüm katmanı: köşeler (x, y, z) noktasına göredir ve dünya yönündedir (y yukarı). glow: ışıktan bağımsız, tam parlak çizilir. */
	public interface Sink {
		void mesh(double x, double y, double z, Texture texture, float[] vertices, boolean glow);
	}

	/** Daha uzaktaki oyuncuların peti çizilmez (blok). */
	public static final double RANGE = 48;

	/** Oyuncunun sağında ve arkasında durduğu yerler (blok), sırayla denenir: duvarın içine ya da boşluğa girmez. */
	private static final double[][] SPOTS = { { 1.25, 0.5 }, { -1.25, 0.5 }, { 0, 1.1 }, { 0.6, 0.1 }, { -0.6, 0.1 } };
	/** Oyun oyuncuyu bu ölçekte çizer; pet de vitrindeki orantısını korur. */
	private static final float SCALE = 0.9375f;
	private static final double FOLLOW = 5, TURN = 8, CLIMB = 13, LAG = 3, LOST = 12, LEASH = 2.4, APART = 0.6;
	/** Basabileceği en yüksek basamak ve inebileceği en alçak yer, oyuncunun ayağına göre. */
	private static final double STEP = 1.25, DROP = 2.6;
	private static final double WALKING = 0.35, RUNNING = 4.9, GROUND_EVERY = 0.05;
	private static final double WALL = Double.POSITIVE_INFINITY, AIR = Double.NEGATIVE_INFINITY;

	/** Bir oyuncunun petinin o anki hali. */
	static final class Follower {
		double x, y, z, floor, speed;
		float yaw;
		CosmeticPack.State from = CosmeticPack.State.IDLE, state = CosmeticPack.State.IDLE;
		double since, born, last, spotX, spotZ;
		private double playerX, playerZ, speedX, speedZ, groundAt;
		private int groundX, groundZ;
	}

	private Pets() {}

	/**
	 * Oyuncunun petini o karede ilerletir ve çizer. x, y, z: oyuncunun ayağının o karedeki yeri; yaw: gövdesinin yönü (derece).
	 * Görünmez, ölü ya da uzaktaki oyuncu için çağrılmaz.
	 */
	public static void draw(UUID id, double x, double y, double z, float yaw, boolean sneaking, Ground ground, Sink sink) {
		if (!CosmeticsModule.showsPets()) return;
		Cosmetics.Wearer w = Cosmetics.wearer(id);
		if (w == null) return;
		Cosmetics.Item pet = null;
		for (Cosmetics.Item i : w.items) if (i.slot.equals("pet") && i.pack != null && i.ready()) pet = i;
		if (pet == null) {
			w.pet = null;
			return;
		}
		double now = System.nanoTime() / 1e9;
		Follower f = w.pet = follow(w.pet, now, x, y, z, yaw, sneaking, ground);
		CosmeticPack.State from = known(pet.pack, f.from), to = known(pet.pack, f.state);
		float blend = (float) Math.min(1, (now - f.since) / 0.2), size = SCALE * (float) Math.min(1, 0.2 + (now - f.born) / 0.3);
		List<CosmeticPack.Mesh> meshes = pet.pack.mesh(from, to, blend, Platform.devShots() ? 0.75 : now);
		for (CosmeticPack.Mesh m : meshes) {
			sink.mesh(f.x, f.y, f.z, pet.texture, world(m.vertices, f.yaw, size), false);
			if (pet.emissive != null) sink.mesh(f.x, f.y, f.z, pet.emissive, world(CosmeticPack.bright(m.vertices, true), f.yaw, size), true);
		}
	}

	/** Petin animasyonu olmayan halleri: koşan yürür, havada giden koşar. */
	static CosmeticPack.State known(CosmeticPack pack, CosmeticPack.State s) {
		if (s == CosmeticPack.State.FLY && !pack.has(s)) s = CosmeticPack.State.SPRINT;
		if (s == CosmeticPack.State.SPRINT && !pack.has(s)) s = CosmeticPack.State.WALK;
		return s;
	}

	/** Model uzayından (y aşağı, ayak 1,5) petin durduğu noktaya göre dünya yönüne. */
	static float[] world(float[] v, float yaw, float size) {
		float[] out = new float[v.length];
		double a = Math.toRadians(180 - yaw);
		float sin = (float) Math.sin(a), cos = (float) Math.cos(a);
		for (int i = 0; i < v.length; i += CosmeticPack.STRIDE) {
			float x = -v[i] * size, z = v[i + 2] * size, nx = -v[i + 5], nz = v[i + 7];
			out[i] = x * cos + z * sin;
			out[i + 1] = (1.5f - v[i + 1]) * size;
			out[i + 2] = z * cos - x * sin;
			out[i + 3] = v[i + 3];
			out[i + 4] = v[i + 4];
			out[i + 5] = nx * cos + nz * sin;
			out[i + 6] = -v[i + 6];
			out[i + 7] = nz * cos - nx * sin;
		}
		return out;
	}

	/** Peti now anına ilerletir; f null ise ya da oyuncu uzağa ışınlandıysa yanında belirir. */
	static Follower follow(Follower f, double now, double px, double py, double pz, float bodyYaw, boolean sneaking, Ground ground) {
		boolean fresh = f == null || now - f.last > 2 || Math.hypot(px - f.x, pz - f.z) > LOST || Math.abs(py - f.y) > LOST;
		if (fresh) {
			f = new Follower();
			spot(f, px, py, pz, bodyYaw, ground);
			f.x = f.spotX;
			f.z = f.spotZ;
			double floor = floor(ground, f.x, f.z, py);
			f.y = f.floor = floor == WALL || floor == AIR ? py : floor;
			f.yaw = towards(px - f.x, pz - f.z, bodyYaw);
			f.born = f.since = now;
			f.playerX = px;
			f.playerZ = pz;
			f.last = now;
			f.groundAt = now;
			return f;
		}
		double dt = Math.max(1e-4, Math.min(0.1, now - f.last));
		f.last = now;
		double vx = (px - f.playerX) / dt, vz = (pz - f.playerZ) / dt, steady = 1 - Math.exp(-8 * dt);
		boolean moves = Math.hypot(vx, vz) > 0.4;
		f.speedX += (vx - f.speedX) * steady;
		f.speedZ += (vz - f.speedZ) * steady;
		f.playerX = px;
		f.playerZ = pz;
		// Oyuncu durup çevresine bakarken pet yerinden kalkmaz.
		if (moves || Math.hypot(px - f.x, pz - f.z) > LEASH) spot(f, px, py, pz, bodyYaw, ground);

		double ox = f.x, oz = f.z, near = 1 - Math.exp(-FOLLOW * dt);
		// Hızın payı eklenmezse koşan oyuncunun gerisinde kalır ve arkadan bakan kameranın önünü kapatırdı.
		double lead = Math.min(0.85 / FOLLOW, LAG / Math.max(1e-3, Math.hypot(f.speedX, f.speedZ)));
		f.x += (f.spotX + f.speedX * lead - f.x) * near;
		f.z += (f.spotZ + f.speedZ * lead - f.z) * near;
		double lag = Math.hypot(f.spotX - f.x, f.spotZ - f.z);
		if (lag > LAG) {
			f.x = f.spotX + (f.x - f.spotX) * LAG / lag;
			f.z = f.spotZ + (f.z - f.spotZ) * LAG / lag;
		}
		double gap = Math.hypot(f.x - px, f.z - pz);
		if (gap < APART && gap > 1e-3) {
			f.x = px + (f.x - px) * APART / gap;
			f.z = pz + (f.z - pz) * APART / gap;
		}
		double dx = f.x - ox, dz = f.z - oz;
		f.speed += (Math.hypot(dx, dz) / dt - f.speed) * (1 - Math.exp(-12 * dt));

		int bx = (int) Math.floor(f.x), bz = (int) Math.floor(f.z);
		if (now - f.groundAt > GROUND_EVERY || bx != f.groundX || bz != f.groundZ) {
			f.groundAt = now;
			f.groundX = bx;
			f.groundZ = bz;
			double floor = floor(ground, f.x, f.z, py);
			// Duvarın içinden geçerken ve oyuncu yerdeyken bir boşluğun üstünden geçerken yüksekliğini korur.
			if (floor != WALL && floor != AIR) f.floor = floor;
			else if (floor(ground, px, pz, py) == AIR) f.floor = Double.NaN;
			else if (Double.isNaN(f.floor) || Math.abs(f.floor - py) > DROP) f.floor = py;
		}
		boolean air = Double.isNaN(f.floor);
		f.y += ((air ? py : f.floor) - f.y) * (1 - Math.exp(-CLIMB * dt));

		boolean going = f.speed > WALKING;
		float want = going && Math.hypot(dx, dz) > 1e-5 ? towards(dx, dz, f.yaw) : going ? f.yaw : towards(px - f.x, pz - f.z, f.yaw);
		f.yaw += (float) (Math.IEEEremainder(want - f.yaw, 360) * (1 - Math.exp(-TURN * dt)));

		CosmeticPack.State next = air ? CosmeticPack.State.FLY : going ? f.speed > RUNNING ? CosmeticPack.State.SPRINT : CosmeticPack.State.WALK
			: sneaking ? CosmeticPack.State.SNEAK : CosmeticPack.State.IDLE;
		// Hız sınırda gidip gelirken yürüyüşle koşu arasında titremesin.
		if (next != f.state && now - f.since > 0.2) {
			f.from = f.state;
			f.state = next;
			f.since = now;
		}
		return f;
	}

	/** Minecraft yönü (0: +z, 90: -x); hareket yoksa verilen yön. */
	private static float towards(double dx, double dz, float otherwise) {
		return dx * dx + dz * dz < 1e-10 ? otherwise : (float) Math.toDegrees(Math.atan2(-dx, dz));
	}

	/** Oyuncunun çevresinde petin durabileceği ilk yer; hiçbiri uygun değilse oyuncunun dibi. */
	private static void spot(Follower f, double px, double py, double pz, float yaw, Ground ground) {
		double a = Math.toRadians(yaw), sin = Math.sin(a), cos = Math.cos(a);
		double[] air = null;
		for (double[] s : SPOTS) {
			// Minecraft'ta ön (-sin, cos), sağ (-cos, -sin).
			double x = px - cos * s[0] + sin * s[1], z = pz - sin * s[0] - cos * s[1], floor = floor(ground, x, z, py);
			if (floor == WALL) continue;
			if (floor != AIR) {
				f.spotX = x;
				f.spotZ = z;
				return;
			}
			if (air == null) air = new double[] { x, z };
		}
		f.spotX = air == null ? px + sin * 0.3 : air[0];
		f.spotZ = air == null ? pz - cos * 0.3 : air[1];
	}

	/** Oyuncunun yüksekliğinden (py) aşağı ilk yüzey; basılamayacak kadar yüksekse WALL, yakında yüzey yoksa ya da su altındaysa AIR. */
	static double floor(Ground ground, double x, double z, double py) {
		int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
		for (int y = (int) Math.floor(py + 1), low = (int) Math.floor(py - DROP - 1); y >= low; y--) {
			double top = ground.top(bx, y, bz, false);
			if (Double.isNaN(top)) {
				top = ground.top(bx, y, bz, true);
				if (Double.isNaN(top)) continue;
				if (!Double.isNaN(ground.top(bx, y + 1, bz, true))) return AIR;
			}
			return top > py + STEP ? WALL : top < py - DROP ? AIR : top;
		}
		return AIR;
	}
}
