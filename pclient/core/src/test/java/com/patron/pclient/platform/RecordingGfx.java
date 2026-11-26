package com.patron.pclient.platform;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Çizim çağrılarını metin olarak kaydeden test yüzeyi. Yazı tipi: her karakter 6 piksel, satır 9 piksel. */
public class RecordingGfx implements Gfx {
	public final List<String> calls = new ArrayList<>();
	public int width = 640, height = 360;

	public static final Fonts FONTS = new Fonts() {
		@Override public int width(String s) { return s == null ? 0 : s.length() * 6; }
		@Override public int lineHeight() { return 9; }
		@Override public String substrByWidth(String s, int maxWidth) { return s.substring(0, Math.min(s.length(), Math.max(0, maxWidth) / 6)); }
		@Override public List<String> split(String s, int maxWidth) {
			List<String> out = new ArrayList<>();
			StringBuilder line = new StringBuilder();
			for (String word : s.split(" ")) {
				String next = line.length() == 0 ? word : line + " " + word;
				if (width(next) > maxWidth && line.length() > 0) {
					out.add(line.toString());
					line = new StringBuilder(word);
				} else line = new StringBuilder(next);
			}
			if (line.length() > 0) out.add(line.toString());
			return out;
		}
	};

	private void log(Object... parts) {
		StringBuilder b = new StringBuilder();
		for (Object p : parts) b.append(b.length() == 0 ? "" : " ").append(p);
		calls.add(b.toString());
	}

	@Override public int width() { return width; }
	@Override public int height() { return height; }
	@Override public void fill(int x1, int y1, int x2, int y2, int argb) { log("fill", x1, y1, x2, y2, Integer.toHexString(argb)); }
	@Override public void gradient(int x1, int y1, int x2, int y2, int top, int bottom) { log("gradient", x1, y1, x2, y2); }
	@Override public void outline(int x, int y, int w, int h, int argb) { log("outline", x, y, w, h); }
	@Override public void text(String s, int x, int y, int argb, boolean shadow) { log("text", s, x, y); }
	@Override public void push() { log("push"); }
	@Override public void pop() { log("pop"); }
	@Override public void translate(float x, float y) { log("translate", x, y); }
	@Override public void scale(float x, float y) { log("scale", x, y); }
	@Override public void rotate(float radians) { log("rotate", radians); }
	@Override public void scissor(int x1, int y1, int x2, int y2) { log("scissor", x1, y1, x2, y2); }
	@Override public void endScissor() { log("endScissor"); }
	@Override public void blit(Texture t, int x, int y, float u, float v, int w, int h, int regionW, int regionH, int texW, int texH) { log("blit", x, y, w, h); }
	@Override public void item(Object stack, int x, int y) { log("item", x, y); }
	@Override public void nextLayer() { log("nextLayer"); }
	@Override public Fonts fonts() { return FONTS; }

	public List<String> calls() { return calls; }

	public static List<String> list(String... s) { return Arrays.asList(s); }
}
