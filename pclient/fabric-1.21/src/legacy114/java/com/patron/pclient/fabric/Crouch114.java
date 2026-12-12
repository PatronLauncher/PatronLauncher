package com.patron.pclient.fabric;

import net.minecraft.client.Minecraft;

/**
 * "Eğilme: Aç/Kapat" (1.15'te gelen Minecraft ayarının 1.14.4 karşılığı; 1.8.9'daki Crouch189 ile aynı davranış): tuşa
 * basınca eğilir, bir daha basınca kalkar. Dünyadan çıkınca ya da kapanınca bırakılır.
 */
public final class Crouch114 {
	private Crouch114() {}

	public static volatile boolean toggle;
	private static boolean latched;

	static void set(boolean on) {
		toggle = on;
		if (!on) latched = false;
	}

	/** Eğilme tuşuna oyundayken basıldı. */
	public static void pressed() { if (toggle) latched = !latched; }

	public static boolean down() {
		if (Minecraft.getInstance().player == null) latched = false;
		return latched;
	}
}
