package com.patron.pclient.platform;

/** Tuş ve fare kodları (GLFW değerleri). Eski sürüm katmanları kendi kodlarını bunlara çevirir. */
public final class Keys {
	public static final int UNKNOWN = -1;
	public static final int SPACE = 32;
	public static final int ESCAPE = 256, ENTER = 257, TAB = 258, BACKSPACE = 259, INSERT = 260, DELETE = 261;
	public static final int RIGHT = 262, LEFT = 263, DOWN = 264, UP = 265, PAGE_UP = 266, PAGE_DOWN = 267, HOME = 268, END = 269;
	public static final int F1 = 290, F12 = 301;
	public static final int KP_ENTER = 335;
	public static final int LEFT_SHIFT = 340, LEFT_CONTROL = 341, LEFT_ALT = 342, RIGHT_SHIFT = 344, RIGHT_CONTROL = 345, RIGHT_ALT = 346;
	public static final int A = 65, C = 67, J = 74, K = 75, N = 78, R = 82, T = 84, U = 85, V = 86, Y = 89, Z = 90;

	public static final int MOUSE_LEFT = 0, MOUSE_RIGHT = 1, MOUSE_MIDDLE = 2;

	public static final int MOD_SHIFT = 1, MOD_CONTROL = 2, MOD_ALT = 4;

	private Keys() {}

	/** Basit ad: harf/rakam kendisi, F tuşları "F5", diğerleri İngilizce kısa ad. */
	public static String name(int key) {
		if (key >= 'A' && key <= 'Z' || key >= '0' && key <= '9') return String.valueOf((char) key);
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
