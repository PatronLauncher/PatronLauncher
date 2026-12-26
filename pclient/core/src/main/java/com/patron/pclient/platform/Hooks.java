package com.patron.pclient.platform;

import com.patron.pclient.config.PClientConfig;
import com.patron.pclient.gui.EmoteWheelScreen;
import com.patron.pclient.gui.MusicOverlayScreen;
import com.patron.pclient.gui.PClientFriendsScreen;
import com.patron.pclient.gui.PClientHomeScreen;
import com.patron.pclient.module.ModuleManager;
import com.patron.pclient.modules.MusicModule;
import com.patron.pclient.modules.CameraModules;
import com.patron.pclient.modules.CosmeticsModule;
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

	/** Launcher'ın "oyun açılıyor" bildirimini kapatması için verilen işaret (oyun çıktısında aranır). */
	public static final String READY_MARKER = "PCLIENT_READY";
	/** Launcher Discord etkinliği için oyun çıktısındaki bu işaretleri okur. */
	private static final String SERVER_JOIN_MARKER = "PCLIENT_SERVER_JOIN", SERVER_LEFT_MARKER = "PCLIENT_SERVER_LEFT";
	private static String currentServer;

	/** Her oyun tikinde: açılış işareti (bir kez) ve sunucu değişimi bildirimi. */
	public static void onTick() {
		announceReady();
		trackServer();
		com.patron.pclient.config.RecommendedSettings.onTick();
		com.patron.pclient.builds.Workshop.tick();
		com.patron.pclient.gui.BuildControls.tick();
	}

	/**
	 * Yükleme ekranı bitip ilk menü ya da dünya göründüğünde bir kez işaret yazar. Hazır bekleyen oyun önce
	 * gizliyken "hazır bekliyor", gösterilince asıl açılış işaretini yazar.
	 */
	private static void announceReady() {
		if (Platform.game().loading() || !Platform.game().screenOpen() && !Platform.game().inWorld()) return;
		String marker = WarmStart.readyMarker();
		if (marker != null) Platform.log().info("{} PClient {} açıldı", marker, Platform.game().modVersion());
		WarmStart.connectPending();
	}

	/** Bağlı olunan sunucu değiştiğinde launcher'a bildirir (tik başına yalnızca karşılaştırma). */
	private static void trackServer() {
		String ip = Platform.game().inWorld() ? Platform.game().currentServer() : null;
		if (ip == null ? currentServer == null : ip.equals(currentServer)) return;
		currentServer = ip;
		if (ip == null) Platform.log().info(SERVER_LEFT_MARKER);
		else Platform.log().info("{} {}", SERVER_JOIN_MARKER, ip);
	}

	/**
	 * Oyundayken (ekran yok, oyuncu var) basılan tuş: müzik kontrolleri, emote çarkı, arkadaşlar ya da PClient menüsü açılır.
	 * true: tuş tüketildi, oyuna gitmez.
	 */
	public static boolean onKey(int key) {
		if (key == Keys.UNKNOWN) return false;
		// Modül yalnızca ekrandaki kutuyu açıp kapatır; oynatıcı tuşu her zaman çalışır.
		if (key == ModuleManager.get(MusicModule.class).controlsKey.get()) {
			Platform.screens().open(new MusicOverlayScreen());
			return true;
		}
		if (CosmeticsModule.opensWheel(key)) {
			Platform.screens().open(new EmoteWheelScreen());
			return true;
		}
		// Yapı yerleştirilirken oklar, PgUp/PgDn, R ve Enter yapıyı yönetir.
		if (com.patron.pclient.gui.BuildControls.key(key)) return true;
		if (com.patron.pclient.modules.BuildsModule.opens(key)) {
			com.patron.pclient.modules.BuildsModule.open();
			return true;
		}
		if (key == PClientConfig.get().friendsKey) {
			Platform.screens().open(new PClientFriendsScreen(null, com.patron.pclient.bridge.Social.takeLastIncoming()));
			return true;
		}
		if (key != PClientConfig.get().menuKey) return false;
		Platform.screens().open(new PClientHomeScreen());
		return true;
	}

	/** Görüş açısı (Camera.calculateFov dönüşü): yakınlaştırma tuşu basılıyken bölünür. */
	public static float zoomFov(float fov) { return ModuleManager.get(ZoomModule.class).modifyFov(fov); }

	/** Oyundaki tekerlek olayı: yapı taşınırken döndürür, yakınlaştırırken oranı değiştirir; true: olay tüketildi (oyuna gitmez). */
	public static boolean zoomScroll(double amount) {
		if (com.patron.pclient.gui.BuildControls.scroll(amount)) return true;
		return ModuleManager.get(ZoomModule.class).onScroll(amount);
	}

	/**
	 * Oyundayken (ekran yok, oyuncu var) basılan fare düğmesi (Keys.MOUSE_*): yapı taşınırken sol tık yapıyı bırakır, kolay
	 * yerleştirmede sağ tık gereken bloğu koyar. true: tıklama oyuna gitmez.
	 */
	public static boolean onClick(int button) { return com.patron.pclient.gui.BuildControls.click(button); }

	/** Fare düğmesi bırakıldı (oyunda ya da ekranda): kolay yerleştirmede basılı tutarak koyma biter. */
	public static void onRelease(int button) { com.patron.pclient.gui.BuildControls.release(button); }

	/** Işık haritasına uygulanacak gece görüşü gücü (0: etkisiz). */
	public static float fullbright() { return FullbrightModule.intensity(); }

	private static float lastFullbright = -1;

	/**
	 * Fullbright gücü son sorudan beri değişti mi? Oyun ışık haritasını yalnızca tikte yeniler; menüde (oyun duraklamışken)
	 * açıp kapatınca etki takılı kalmasın diye karışım değişimde yenilemeyi zorlar.
	 */
	public static boolean fullbrightChanged() {
		float now = fullbright();
		if (now == lastFullbright) return false;
		lastFullbright = now;
		return true;
	}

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

	/** Duvar arkasındaki varlıklar atlansın mı (yalnızca Sodium'un olmadığı sürümlerde; modül kapalıyken de geçerli). */
	public static boolean wallCulling() { return PerformanceModules.FpsBoost.culling(); }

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

	/** Minecraft'ın "sınırsız" kare hızı değeri. */
	private static final int UNLIMITED_FPS = 260;
	/** Ekranın yenileme hızı bilinmiyorsa menülerde kullanılacak üst sınır. */
	private static final int UNKNOWN_DISPLAY_FPS = 144;

	/**
	 * Minecraft dünya dışındaki menülerde kare hızını 60'a sabitler. PClient oyuncunun "en yüksek FPS" ayarını kullanır;
	 * menüde ekranın gösterebileceğinden fazla kare çizmek yalnızca ekran kartını ısıtacağı için yenileme hızını geçmez.
	 */
	public static int menuFramerate(int playerLimit, int refreshRate) {
		int display = refreshRate >= 30 ? refreshRate : UNKNOWN_DISPLAY_FPS;
		return playerLimit >= UNLIMITED_FPS ? display : Math.min(playerLimit, display);
	}
}
