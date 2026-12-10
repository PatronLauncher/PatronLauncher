package com.patron.pclient.lf;

import net.minecraft.client.MinecraftClient;

/**
 * "Eğilme: Aç/Kapat" (1.8.9 ve 1.12.2'de oyunda bu ayar yoktur; diğer sürümlerdeki Minecraft ayarıyla aynı
 * davranış): tuşa basınca eğilir, bir daha basınca kalkar. Dünyadan çıkınca ya da kapanınca bırakılır.
 */
public final class Crouch189 {
	private Crouch189() {}

	public static volatile boolean toggle;
	private static boolean latched;

	static void set(boolean on) {
		toggle = on;
		if (!on) latched = false;
	}

	/** Eğilme tuşuna oyundayken basıldı. */
	public static void pressed() { if (toggle) latched = !latched; }

	public static boolean down() {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.player == null) latched = false;
		return latched;
	}
}
