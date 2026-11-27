package com.patron.pclient.util;

/** Açıları -180..180 aralığına sarar (Minecraft Mth.wrapDegrees ile aynı sonuç). */
public final class Angles {
	private Angles() {}

	public static float wrap(float degrees) {
		float f = degrees % 360.0F;
		if (f >= 180.0F) f -= 360.0F;
		if (f < -180.0F) f += 360.0F;
		return f;
	}

	public static double wrap(double degrees) {
		double d = degrees % 360.0;
		if (d >= 180.0) d -= 360.0;
		if (d < -180.0) d += 360.0;
		return d;
	}
}
