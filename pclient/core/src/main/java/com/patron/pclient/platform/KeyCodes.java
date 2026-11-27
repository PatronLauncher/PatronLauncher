package com.patron.pclient.platform;

import java.util.HashMap;
import java.util.Map;

/**
 * GLFW tuş kodları ↔ çekirdeğin SDL scancode'ları. GLFW kullanan sürüm katmanları (Minecraft 1.14–1.21) oyunun
 * olaylarını çekirdeğe bununla çevirir, çekirdeğin sorduğu tuşu da oyuna geri çevirir; böylece ayarlar, profiller ve
 * paylaşılan kodlar her sürümde aynı tuşu gösterir. SDL değerleri Minecraft 26.x InputConstants'tan alınmıştır.
 */
public final class KeyCodes {
	private static final Map<Integer, Integer> GLFW_TO_SDL = new HashMap<>(), SDL_TO_GLFW = new HashMap<>();

	private KeyCodes() {}

	private static void map(int glfw, int sdl) {
		GLFW_TO_SDL.put(glfw, sdl);
		SDL_TO_GLFW.put(sdl, glfw);
	}

	static {
		for (int i = 0; i < 26; i++) map('A' + i, 4 + i); // A–Z
		for (int i = 1; i <= 9; i++) map('0' + i, 29 + i); // 1–9
		map('0', 39);
		map(32, 44); // boşluk
		map(39, 52); // '
		map(44, 54); // ,
		map(45, 45); // -
		map(46, 55); // .
		map(47, 56); // /
		map(59, 51); // ;
		map(61, 46); // =
		map(91, 47); // [
		map(92, 49); // \
		map(93, 48); // ]
		map(96, 53); // `
		map(161, 100); // ISO ek tuşu (< >)
		map(256, 41); // Esc
		map(257, 40); // Enter
		map(258, 43); // Tab
		map(259, 42); // Backspace
		map(260, 73); // Insert
		map(261, 76); // Delete
		map(262, 79); // sağ
		map(263, 80); // sol
		map(264, 81); // aşağı
		map(265, 82); // yukarı
		map(266, 75); // Page Up
		map(267, 78); // Page Down
		map(268, 74); // Home
		map(269, 77); // End
		map(280, 57); // Caps Lock
		map(281, 71); // Scroll Lock
		map(282, 83); // Num Lock
		map(283, 70); // Print Screen
		map(284, 72); // Pause
		for (int i = 0; i < 12; i++) map(290 + i, 58 + i); // F1–F12
		for (int i = 0; i < 12; i++) map(302 + i, 104 + i); // F13–F24
		map(320, 98); // tuş takımı 0
		for (int i = 1; i <= 9; i++) map(320 + i, 88 + i); // tuş takımı 1–9
		map(330, 99); // tuş takımı .
		map(331, 84); // tuş takımı /
		map(332, 85); // tuş takımı *
		map(333, 86); // tuş takımı -
		map(334, 87); // tuş takımı +
		map(335, 88); // tuş takımı Enter
		map(336, 103); // tuş takımı =
		map(340, 225); // sol Shift
		map(341, 224); // sol Ctrl
		map(342, 226); // sol Alt
		map(343, 227); // sol Windows
		map(344, 229); // sağ Shift
		map(345, 228); // sağ Ctrl
		map(346, 230); // sağ Alt
		map(347, 231); // sağ Windows
		map(348, 101); // menü
	}

	/** GLFW tuşu → çekirdek (SDL) kodu; bilinmeyen tuş Keys.UNKNOWN. */
	public static int fromGlfw(int glfwKey) {
		Integer sdl = GLFW_TO_SDL.get(glfwKey);
		return sdl == null ? Keys.UNKNOWN : sdl;
	}

	/** Çekirdek (SDL) kodu → GLFW tuşu; bilinmeyen ya da atanmamış tuş -1 (GLFW_KEY_UNKNOWN). */
	public static int toGlfw(int sdlKey) {
		Integer glfw = SDL_TO_GLFW.get(sdlKey);
		return glfw == null ? -1 : glfw;
	}

	/** GLFW fare düğmesi (0 sol, 1 sağ, 2 orta) → çekirdek (SDL: 1 sol, 3 sağ, 2 orta); diğerleri aynen +1. */
	public static int mouseFromGlfw(int glfwButton) {
		if (glfwButton == 0) return Keys.MOUSE_LEFT;
		if (glfwButton == 1) return Keys.MOUSE_RIGHT;
		if (glfwButton == 2) return Keys.MOUSE_MIDDLE;
		return glfwButton + 1;
	}

	public static int mouseToGlfw(int button) {
		if (button == Keys.MOUSE_LEFT) return 0;
		if (button == Keys.MOUSE_RIGHT) return 1;
		if (button == Keys.MOUSE_MIDDLE) return 2;
		return button - 1;
	}
}
