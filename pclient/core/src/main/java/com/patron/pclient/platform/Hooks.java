package com.patron.pclient.platform;

import com.patron.pclient.module.ModuleManager;
import com.patron.pclient.modules.CameraModules;
import com.patron.pclient.modules.FullbrightModule;
import com.patron.pclient.modules.PerformanceModules;
import com.patron.pclient.modules.VisualModules;
import com.patron.pclient.modules.ZoomModule;

/**
 * Sürüm katmanının karışımlarının çekirdeğe girdiği tek yer: her karışım buradaki bir yöntemi çağırır. Oyunun nesneleri
 * buraya gelmez; karışım gereken sayıyı ya da doğruluk değerini kendisi okur. Modül kapalıyken girdi aynen döner.
 */
public final class Hooks {
	private Hooks() {}

	/** Görüş açısı (Camera.calculateFov dönüşü): yakınlaştırma tuşu basılıyken bölünür. */
	public static float zoomFov(float fov) { return ModuleManager.get(ZoomModule.class).modifyFov(fov); }

	/** Yakınlaştırırken tekerlek olayı; true: olay tüketildi (oyuna gitmez). */
	public static boolean zoomScroll(double amount) { return ModuleManager.get(ZoomModule.class).onScroll(amount); }

	/** Işık haritasına uygulanacak gece görüşü gücü (0: etkisiz). */
	public static float fullbright() { return FullbrightModule.intensity(); }

	/** Hasar alınca kamera sarsılsın mı? */
	public static boolean cameraShake() { return !VisualModules.NoHurtCam.active(); }

	/** Yanarken ekrandaki ateşin aşağı kaydırılacağı miktar (0: etkisiz). */
	public static float fireShift() { return VisualModules.LowFire.shift(); }

	/** Vanilla nişangah gizlensin mi (özel nişangah açık). */
	public static boolean customCrosshair() { return VisualModules.Crosshair.replacesVanilla(); }

	/** Serbest bakış açıkken kamera açısı bunlardan gelir. */
	public static boolean freelook() { return CameraModules.Freelook.instance().active(); }

	public static float freelookYaw() { return CameraModules.Freelook.instance().yaw(); }

	public static float freelookPitch() { return CameraModules.Freelook.instance().pitch(); }

	/** Serbest bakışta fare hareketi; true: oyuncu dönmez. */
	public static boolean freelookTurn(double dx, double dy) {
		CameraModules.Freelook f = CameraModules.Freelook.instance();
		if (!f.active()) return false;
		f.turn(dx, dy);
		return true;
	}

	/** Parçacık atlansın mı (parçacık azaltma). */
	public static boolean dropParticle() { return PerformanceModules.Particles.drop(); }

	/** FPS artırıcı açık mı (kapalıyken karışım hiçbir şey okumadan çıkar). */
	public static boolean fpsBoost() { return PerformanceModules.FpsBoost.active(); }

	/** Varlık çizilmesin mi (uzaklık kamera karesi). */
	public static boolean skipEntity(boolean player, boolean armorStand, double distanceSq) {
		return PerformanceModules.FpsBoost.skipEntity(player, armorStand, distanceSq);
	}

	/** Blok varlığı çizilmesin mi. */
	public static boolean skipBlockEntity(boolean beacon, int x, int y, int z) {
		return PerformanceModules.FpsBoost.skipBlockEntity(beacon, x, y, z);
	}

	/** Sohbet mesajlarının başına eklenecek saat; kapalıyken null. */
	public static String chatTimePrefix() { return VisualModules.ChatTweaks.prefix(); }

	public static int chatTimeColor() { return VisualModules.ChatTweaks.prefixColor(); }
}
