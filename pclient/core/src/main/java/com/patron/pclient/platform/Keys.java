package com.patron.pclient.platform;

/**
 * Tuş ve fare kodları: SDL scancode değerleri (Minecraft 26.x'in kendi kodları). PClient 1.2.0 ayarları, profilleri ve
 * paylaşılan profil kodları bu değerlerle yazıldı; bu yüzden çekirdek aynı uzayı kullanır. Başka kod kullanan sürüm
 * katmanları (GLFW: 1.14–1.21, LWJGL 2: 1.8.9/1.12.2) olayları buna çevirir.
 */
public final class Keys {
	/** Atanmamış tuş (oyunun UNKNOWN değeri; SDL_SCANCODE_UNKNOWN). */
	public static final int UNKNOWN = 0;
	public static final int A = 4, B = 5, C = 6, H = 11, J = 13, K = 14, N = 17, R = 21, T = 23, U = 24, V = 25, X = 27, Y = 28, Z = 29;
	public static final int ENTER = 40, ESCAPE = 41, BACKSPACE = 42, TAB = 43, SPACE = 44;
	public static final int F1 = 58, F12 = 69;
	public static final int INSERT = 73, HOME = 74, PAGE_UP = 75, DELETE = 76, END = 77, PAGE_DOWN = 78;
	public static final int RIGHT = 79, LEFT = 80, DOWN = 81, UP = 82;
	public static final int KP_ENTER = 88;
	public static final int LEFT_CONTROL = 224, LEFT_SHIFT = 225, LEFT_ALT = 226, RIGHT_CONTROL = 228, RIGHT_SHIFT = 229, RIGHT_ALT = 230;

	/** Fare düğmeleri (SDL): sol 1, orta 2, sağ 3. */
	public static final int MOUSE_LEFT = 1, MOUSE_MIDDLE = 2, MOUSE_RIGHT = 3;

	public static final int MOD_SHIFT = 1, MOD_CONTROL = 2, MOD_ALT = 4;

	private Keys() {}

	/** Basit ad: harf/rakam kendisi, F tuşları "F5", diğerleri İngilizce kısa ad. */
	public static String name(int key) {
		if (key >= A && key <= Z) return String.valueOf((char) ('A' + key - A));
		if (key >= 30 && key <= 38) return String.valueOf((char) ('1' + key - 30));
		if (key == 39) return "0";
		if (key >= F1 && key <= F12) return "F" + (key - F1 + 1);
		switch (key) {
			case SPACE: return "Space";
			case ESCAPE: return "Esc";
			case ENTER: return "Enter";
			case TAB: return "Tab";
			case BACKSPACE: return "Backspace";
			case DELETE: return "Delete";
			case LEFT_SHIFT: return "Left Shift";
			case RIGHT_SHIFT: return "Right Shift";
			case LEFT_CONTROL: return "Left Ctrl";
			case RIGHT_CONTROL: return "Right Ctrl";
			case LEFT_ALT: return "Left Alt";
			case RIGHT_ALT: return "Right Alt";
			case UP: return "Up";
			case DOWN: return "Down";
			case LEFT: return "Left";
			case RIGHT: return "Right";
			case UNKNOWN: return "";
			default: return "#" + key;
		}
	}
}
