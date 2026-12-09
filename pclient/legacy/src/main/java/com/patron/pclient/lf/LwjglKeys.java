package com.patron.pclient.lf;

import com.patron.pclient.platform.KeyCodes;
import com.patron.pclient.platform.Keys;

import java.util.HashMap;
import java.util.Map;

/**
 * LWJGL 2 tuş kodları (Minecraft 1.8.9/1.12.2) ↔ çekirdeğin SDL kodları. Önce GLFW'ye çevrilir, gerisini KeyCodes yapar;
 * böylece ayarlar ve paylaşılan profiller her sürümde aynı tuşu gösterir. Oyunun tuş atamalarında fare düğmeleri
 * negatif koddur (düğme − 100).
 */
public final class LwjglKeys {
	private static final Map<Integer, Integer> LWJGL_TO_GLFW = new HashMap<>(), GLFW_TO_LWJGL = new HashMap<>();

	private LwjglKeys() {}

	private static void map(int lwjgl, int glfw) {
		LWJGL_TO_GLFW.put(lwjgl, glfw);
		GLFW_TO_LWJGL.put(glfw, lwjgl);
	}

	private static void row(String glfwChars, int... lwjgl) {
		for (int i = 0; i < lwjgl.length; i++) map(lwjgl[i], glfwChars.charAt(i));
	}

	static {
		map(1, 256); // Esc
		row("1234567890", 2, 3, 4, 5, 6, 7, 8, 9, 10, 11);
		map(12, 45); // -
		map(13, 61); // =
		map(14, 259); // Backspace
		map(15, 258); // Tab
		row("QWERTYUIOP", 16, 17, 18, 19, 20, 21, 22, 23, 24, 25);
		map(26, 91); // [
		map(27, 93); // ]
		map(28, 257); // Enter
		map(29, 341); // sol Ctrl
		row("ASDFGHJKL", 30, 31, 32, 33, 34, 35, 36, 37, 38);
		map(39, 59); // ;
		map(40, 39); // '
		map(41, 96); // `
		map(42, 340); // sol Shift
		map(43, 92); // ters bölü
		row("ZXCVBNM", 44, 45, 46, 47, 48, 49, 50);
		map(51, 44); // ,
		map(52, 46); // .
		map(53, 47); // /
		map(54, 344); // sağ Shift
		map(55, 332); // tuş takımı *
		map(56, 342); // sol Alt
		map(57, 32); // boşluk
		map(58, 280); // Caps Lock
		for (int i = 0; i < 10; i++) map(59 + i, 290 + i); // F1–F10
		map(69, 282); // Num Lock
		map(70, 281); // Scroll Lock
		map(71, 327);
		map(72, 328);
		map(73, 329);
		map(74, 333); // tuş takımı -
		map(75, 324);
		map(76, 325);
		map(77, 326);
		map(78, 334); // tuş takımı +
		map(79, 321);
		map(80, 322);
		map(81, 323);
		map(82, 320);
		map(83, 330); // tuş takımı .
		map(86, 161); // ISO ek tuşu (< >)
		map(87, 300); // F11
		map(88, 301); // F12
		map(156, 335); // tuş takımı Enter
		map(157, 345); // sağ Ctrl
		map(181, 331); // tuş takımı /
		map(183, 283); // Print Screen
		map(184, 346); // sağ Alt
		map(197, 284); // Pause
		map(199, 268); // Home
		map(200, 265); // yukarı
		map(201, 266); // Page Up
		map(203, 263); // sol
		map(205, 262); // sağ
		map(207, 269); // End
		map(208, 264); // aşağı
		map(209, 267); // Page Down
		map(210, 260); // Insert
		map(211, 261); // Delete
		map(219, 343); // sol Windows
		map(220, 347); // sağ Windows
		map(221, 348); // menü
	}

	/** LWJGL tuşu → çekirdek (SDL) kodu; fare (negatif) ve bilinmeyen tuşlar Keys.UNKNOWN. */
	public static int toSdl(int lwjgl) {
		Integer glfw = LWJGL_TO_GLFW.get(lwjgl);
		return glfw == null ? Keys.UNKNOWN : KeyCodes.fromGlfw(glfw);
	}

	/** Çekirdek (SDL) kodu → LWJGL tuşu; bilinmeyen tuş 0 (KEY_NONE). */
	public static int fromSdl(int sdl) {
		Integer lwjgl = GLFW_TO_LWJGL.get(KeyCodes.toGlfw(sdl));
		return lwjgl == null ? 0 : lwjgl;
	}

	/** LWJGL fare düğmesi (0 sol, 1 sağ, 2 orta) → çekirdek. */
	public static int mouse(int button) { return KeyCodes.mouseFromGlfw(button); }
}
