package com.patron.pclient.builds;

/** Son karede çizen kamera: yeri, yönü ve görüş açısı. Sürüm katmanı hayaleti çizerken verir; fare ışını buradan hesaplanır. */
public final class Eye {
	public final double x, y, z, lookX, lookY, lookZ;
	private final double upX, upY, upZ, rightX, rightY, rightZ, tan, aspect;

	/** look ve up birim ve birbirine diktir; tan: dikey görüş açısının yarısının tanjantı; aspect: genişlik / yükseklik. */
	public Eye(double x, double y, double z, double lookX, double lookY, double lookZ, double upX, double upY, double upZ, double tan, double aspect) {
		this.x = x;
		this.y = y;
		this.z = z;
		this.lookX = lookX;
		this.lookY = lookY;
		this.lookZ = lookZ;
		this.upX = upX;
		this.upY = upY;
		this.upZ = upZ;
		rightX = lookY * upZ - lookZ * upY;
		rightY = lookZ * upX - lookX * upZ;
		rightZ = lookX * upY - lookY * upX;
		this.tan = tan;
		this.aspect = aspect;
	}

	/** Ekrandaki noktadan (0–1, sol üst 0) dünyaya giden birim yön. */
	public double[] ray(double px, double py) {
		double a = (px * 2 - 1) * tan * aspect, b = (1 - py * 2) * tan;
		double dx = lookX + rightX * a + upX * b, dy = lookY + rightY * a + upY * b, dz = lookZ + rightZ * a + upZ * b, n = Math.sqrt(dx * dx + dy * dy + dz * dz);
		return new double[] { dx / n, dy / n, dz / n };
	}

	/** Ekranın köşesinin bakış yönüyle açısı; koşma ve yakınlaşmadaki oynamalar için biraz geniş. */
	double cone() { return Math.min(Math.PI / 2, Math.atan(tan * Math.sqrt(1 + aspect * aspect)) + Math.toRadians(12)); }

	/** Işının geçtiği hücreler sırayla verilir; ziyaretçi true dönünce durur. */
	public interface Visitor {
		/** face: hücreye girilen yüzün ekseni (0 x, 1 y, 2 z; ilk hücrede -1). */
		boolean visit(int x, int y, int z, int face);
	}

	public void walk(double[] dir, double reach, Visitor visitor) {
		int[] at = { (int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z) };
		double[] from = { x, y, z }, next = new double[3], step = new double[3];
		for (int i = 0; i < 3; i++) {
			step[i] = dir[i] == 0 ? Double.POSITIVE_INFINITY : Math.abs(1 / dir[i]);
			next[i] = dir[i] == 0 ? Double.POSITIVE_INFINITY : (dir[i] > 0 ? at[i] + 1 - from[i] : from[i] - at[i]) * step[i];
		}
		int face = -1;
		while (!visitor.visit(at[0], at[1], at[2], face)) {
			face = next[0] < next[1] ? next[0] < next[2] ? 0 : 2 : next[1] < next[2] ? 1 : 2;
			if (next[face] > reach) return;
			at[face] += dir[face] > 0 ? 1 : -1;
			next[face] += step[face];
		}
	}
}
