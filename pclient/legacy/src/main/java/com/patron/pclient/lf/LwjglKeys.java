package com.patron.pclient.lf;

import com.patron.pclient.platform.KeyCodes;
import com.patron.pclient.platform.Keys;
import com.patron.pclient.platform.Lwjgl2Keys;

/**
 * LWJGL 2 tuş kodları (Minecraft 1.8.9/1.12.2) ↔ çekirdeğin SDL kodları. Önce GLFW'ye çevrilir, gerisini KeyCodes yapar;
 * böylece ayarlar ve paylaşılan profiller her sürümde aynı tuşu gösterir. Oyunun tuş atamalarında fare düğmeleri
 * negatif koddur (düğme − 100).
 */
public final class LwjglKeys {
	private LwjglKeys() {}

	/** LWJGL tuşu → çekirdek (SDL) kodu; fare (negatif) ve bilinmeyen tuşlar Keys.UNKNOWN. */
	public static int toSdl(int lwjgl) {
		int glfw = Lwjgl2Keys.toGlfw(lwjgl);
		return glfw < 0 ? Keys.UNKNOWN : KeyCodes.fromGlfw(glfw);
	}

	/** Çekirdek (SDL) kodu → LWJGL tuşu; bilinmeyen tuş 0 (KEY_NONE). */
	public static int fromSdl(int sdl) {
		return Lwjgl2Keys.fromGlfw(KeyCodes.toGlfw(sdl));
	}

	/** LWJGL fare düğmesi (0 sol, 1 sağ, 2 orta) → çekirdek. */
	public static int mouse(int button) { return KeyCodes.mouseFromGlfw(button); }
}
