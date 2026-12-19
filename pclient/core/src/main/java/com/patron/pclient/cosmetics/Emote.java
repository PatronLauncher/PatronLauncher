package com.patron.pclient.cosmetics;

import com.google.gson.JsonObject;

/**
 * Bir emote'un hareketi: oyuncunun altı gövde parçasını iki üst kemikle (root bütün oyuncu, waist belden yukarısı) oynatır.
 * İskelet sitenin derleyicisiyle ortaktır (PatronLauncherWeb src/lib/cosmetics/pack.ts, RIG). Oyun ve vitrin aynı hesabı kullanır.
 */
final class Emote {
	/** Parça başına 6 sayı: x, y, z (1/16 blok), dönüş x, y, z (radyan); parçalar CosmeticPack.Part sırasıyla, ilk altısı. */
	static final int LIMBS = 6, STRIDE = 6, VALUES = LIMBS * STRIDE;
	/** Tekrarlanmayan emote vitrinde bu kadar saniye bekleyip yeniden oynar. */
	private static final float REST = 0.9f;
	/** Durağan resimde gösterilen an (süresine oranı). */
	private static final float PEAK = 0.35f;
	/** root, waist, body, head, rightArm, leftArm, rightLeg, leftLeg. */
	private static final int[] PARENTS = { -1, 0, 1, 2, 2, 2, 0, 0 };
	/** Gövde parçasının iskeletteki kemiği. */
	private static final int[] BONE = { 3, 2, 4, 5, 6, 7 };
	private static final float[] ZERO = new float[3];

	final boolean loop;
	final float length;
	private final CosmeticPack pack;
	/** Kemiğin kendi hareketi var mı; üst kemiklerinden biriyle birlikte kımıldıyor mu. */
	private final boolean[] own, carried = new boolean[PARENTS.length];

	Emote(JsonObject json) {
		pack = new CosmeticPack(json);
		if (!pack.parented(PARENTS)) throw new IllegalArgumentException("emote iskeleti beklenen değil");
		length = pack.length();
		if (length <= 0) throw new IllegalArgumentException("emote süresi yok");
		loop = json.has("loop") && json.get("loop").getAsBoolean();
		own = pack.animated(PARENTS.length);
		for (int i = 0; i < PARENTS.length; i++) carried[i] = PARENTS[i] >= 0 && (own[PARENTS[i]] || carried[PARENTS[i]]);
	}

	/** Vitrinde sürekli oynarken geçen saniyenin emote içindeki yeri. */
	double showcase(double seconds) { return loop ? seconds : seconds % (length + REST); }

	double peak() { return length * PEAK; }

	/**
	 * Parçaların duruşunu emote'unkine çevirir. weight 0–1: girişte ve çıkışta oyunun duruşuyla karışım. Emote'un oynatmadığı
	 * parça oyunun hareketini korur (ör. selam verirken baş imlece bakar) ama üst kemikleriyle birlikte taşınır.
	 */
	void apply(float[] v, double seconds, float weight) {
		double t = loop ? seconds : Math.min(seconds, length - 1e-4);
		float[][] pose = pack.pose(CosmeticPack.State.IDLE, Math.max(0, t)), world = new float[PARENTS.length][];
		for (int i = 0; i < world.length; i++) {
			float[] p = pose[i];
			for (int k = 0; k < 3; k++) {
				// Tam bir tur sonunda başlangıç duruşuna eşittir: çıkışta geri sarılmasın.
				p[k] = (float) Math.IEEEremainder(p[k], 360) * weight;
				p[3 + k] *= weight;
			}
			world[i] = CosmeticPack.matrix(PARENTS[i] < 0 ? null : world[PARENTS[i]], pack.pivot(i), p);
		}
		for (int limb = 0; limb < LIMBS; limb++) {
			int bone = BONE[limb], at = limb * STRIDE;
			if (!own[bone] && !carried[bone]) continue;
			float[] p = new float[9];
			float keep = own[bone] ? 1 - weight : 1;
			for (int k = 0; k < 3; k++) {
				p[k] = (float) Math.toDegrees(v[at + 3 + k]) * keep + pose[bone][k];
				p[3 + k] = v[at + k] + pose[bone][3 + k];
				p[6 + k] = 1;
			}
			float[] m = CosmeticPack.matrix(world[PARENTS[bone]], ZERO, p);
			for (int k = 0; k < 3; k++) v[at + k] = m[k * 4 + 3];
			v[at + 3] = (float) Math.atan2(m[9], m[10]);
			v[at + 4] = (float) Math.asin(Math.max(-1, Math.min(1, -m[8])));
			v[at + 5] = (float) Math.atan2(m[4], m[0]);
		}
	}
}
