package com.patron.pclient.gui;

import com.patron.pclient.platform.Gfx;

/** Gfx üzerinde sık kullanılan çizim kısayolları. */
public final class Draw {
	private Draw() {}

	public static void centeredText(Gfx g, String s, int cx, int y, int argb, boolean shadow) {
		g.text(s, cx - g.fonts().width(s) / 2, y, argb, shadow);
	}

	public static void scaledText(Gfx g, String s, float x, float y, float scale, int argb, boolean shadow) {
		g.push();
		g.translate(x, y);
		g.scale(scale, scale);
		g.text(s, 0, 0, argb, shadow);
		g.pop();
	}
}
