package com.patron.pclient.module;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Yeni oyuncunun varsayılan profili tek yerde: hangi modüller açık başlar ve HUD öğeleri nerede durur. HUD düzeni
 * oyuncunun HUD düzenleyicide hazırladığı düzendir (2026-12-01); konumlar ekranın boş alanına göre 0..1 oranıdır.
 * Burada olmayan modüller kapalı başlar; konumu olmayan HUD modülleri kendi kurucusundaki konumu kullanır.
 * "Varsayılana döndür" ve profil sıfırlama da bu tabloya döner; kayıtlı profillere dokunulmaz.
 */
public final class DefaultLayout {
	private static final Map<String, double[]> HUD = new HashMap<>();
	private static final Set<String> ON = new HashSet<>();

	static {
		// Sol sütun
		hud("playtime", 0.0045, 0.0076);
		hud("coords", 0.0046, 0.0537);
		hud("stopwatch", 0.0044, 0.1565);
		hud("worldtime", 0.0046, 0.1927);
		hud("fps", 0.0044, 0.229);
		hud("cps", 0.0044, 0.3378);
		hud("session", 0.0046, 0.3889);
		hud("ping", 0.0043, 0.4485);
		hud("keystrokes", 0.0045, 0.6096);
		hud("effects", 0.0045, 0.9327);
		hud("helditem", 0.0046, 0.9922);
		hud("sprint", 0.004, 0.995);
		// Üst orta
		hud("clock", 0.3853, 0.0076);
		hud("direction", 0.5, 0.0078);
		hud("day", 0.6201, 0.0076);
		hud("serverip", 0.4994, 0.0592);
		hud("target", 0.4994, 0.0973);
		hud("combo", 0.4989, 0.5);
		hud("schematics", 0.5, 0.27);
		// Sağ sütun
		hud("minimap", 0.9954, 0.009);
		hud("players", 0.9955, 0.1985);
		hud("items", 0.9957, 0.2747);
		// Kalan malzemeler: yeri hazır, oyuncu açarsa görünür.
		HUD.put("buildMaterials", new double[] {0.9957, 0.52});
		hud("saturation", 0.9952, 0.8111);
		hud("armor", 0.9956, 0.9911);
		// HUD dışında yalnızca gündelik oyunda işe yarayanlar.
		ON.add("zoom");
		ON.add("waypoints");
		ON.add("pclientbadge");
		ON.add("cosmetics");
	}

	private DefaultLayout() {}

	private static void hud(String id, double x, double y) {
		HUD.put(id, new double[] {x, y});
		ON.add(id);
	}

	/** Modül yeni profilde açık mı başlar. */
	public static boolean enabled(String id) { return ON.contains(id); }

	/** Varsayılan konum {x, y} ya da düzende yoksa null. */
	public static double[] position(String id) {
		double[] p = HUD.get(id);
		return p == null ? null : p.clone();
	}

	public static int hudCount() { return HUD.size(); }

	public static Set<String> enabledIds() { return Collections.unmodifiableSet(ON); }
}
