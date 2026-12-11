package com.patron.pclient.platform;

import java.util.HashMap;
import java.util.Map;

/**
 * GLFW tuş kodu ↔ Minecraft 1.13+ options.txt tuş adı ("key.keyboard.space", "key.mouse.left"). Fare düğmeleri ayrı:
 * 0 sol, 1 sağ, 2 orta, sonra "key.mouse.4"…
 */
public final class GlfwKeyNames {
	public static final String UNKNOWN = "key.keyboard.unknown";
	private static final String KEYBOARD = "key.keyboard.", MOUSE = "key.mouse.";
	private static final Map<Integer, String> NAMES = new HashMap<>();
	private static final Map<String, Integer> CODES = new HashMap<>();

	private GlfwKeyNames() {}

	private static void name(int glfw, String name) {
		NAMES.put(glfw, name);
		CODES.put(name, glfw);
	}

	static {
		name(32, "space");
		name(39, "apostrophe");
		name(44, "comma");
		name(45, "minus");
		name(46, "period");
		name(47, "slash");
		for (char c = '0'; c <= '9'; c++) name(c, String.valueOf(c));
		name(59, "semicolon");
		name(61, "equal");
		for (char c = 'A'; c <= 'Z'; c++) name(c, String.valueOf(Character.toLowerCase(c)));
		name(91, "left.bracket");
		name(92, "backslash");
		name(93, "right.bracket");
		name(96, "grave.accent");
		name(161, "world.1");
		name(162, "world.2");
		name(256, "escape");
		name(257, "enter");
		name(258, "tab");
		name(259, "backspace");
		name(260, "insert");
		name(261, "delete");
		name(262, "right");
		name(263, "left");
		name(264, "down");
		name(265, "up");
		name(266, "page.up");
		name(267, "page.down");
		name(268, "home");
		name(269, "end");
		name(280, "caps.lock");
		name(281, "scroll.lock");
		name(282, "num.lock");
		name(283, "print.screen");
		name(284, "pause");
		for (int i = 1; i <= 25; i++) name(289 + i, "f" + i);
		for (int i = 0; i <= 9; i++) name(320 + i, "keypad." + i);
		name(330, "keypad.decimal");
		name(331, "keypad.divide");
		name(332, "keypad.multiply");
		name(333, "keypad.subtract");
		name(334, "keypad.add");
		name(335, "keypad.enter");
		name(336, "keypad.equal");
		name(340, "left.shift");
		name(341, "left.control");
		name(342, "left.alt");
		name(343, "left.win");
		name(344, "right.shift");
		name(345, "right.control");
		name(346, "right.alt");
		name(347, "right.win");
		name(348, "menu");
	}

	/** GLFW tuşu → ad; bilinmeyen tuş {@link #UNKNOWN}. */
	public static String key(int glfw) {
		String name = NAMES.get(glfw);
		return name == null ? UNKNOWN : KEYBOARD + name;
	}

	/** Klavye adı → GLFW tuşu; klavye adı değilse ya da bilinmiyorsa -1. */
	public static int keyCode(String name) {
		if (name == null || !name.startsWith(KEYBOARD)) return -1;
		Integer code = CODES.get(name.substring(KEYBOARD.length()));
		return code == null ? -1 : code;
	}

	/** GLFW fare düğmesi → ad. */
	public static String mouse(int button) {
		switch (button) {
			case 0: return MOUSE + "left";
			case 1: return MOUSE + "right";
			case 2: return MOUSE + "middle";
			default: return MOUSE + (button + 1);
		}
	}

	/** Fare adı → GLFW düğmesi; fare adı değilse -1. */
	public static int mouseButton(String name) {
		if (name == null || !name.startsWith(MOUSE)) return -1;
		String rest = name.substring(MOUSE.length());
		if (rest.equals("left")) return 0;
		if (rest.equals("right")) return 1;
		if (rest.equals("middle")) return 2;
		try {
			int n = Integer.parseInt(rest);
			return n >= 4 ? n - 1 : -1;
		} catch (NumberFormatException e) {
			return -1;
		}
	}
}
