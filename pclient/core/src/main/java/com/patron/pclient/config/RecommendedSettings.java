package com.patron.pclient.config;

import com.patron.pclient.platform.Platform;
import com.patron.pclient.platform.VideoSettings;

/**
 * Önerilen video ayarları. Oyunun ayar dosyası (options.txt) yokken, yani ilk açılışta bir kez kendiliğinden uygulanır;
 * oyuncunun var olan ayarlarına dokunulmaz. Ayarlardaki "Önerilen ayarlar" düğmesi aynısını istenince uygular.
 */
public final class RecommendedSettings {
	private static final long LOW_MEMORY = 3L * 1024 * 1024 * 1024;
	/** Oyunun kare hızı ayarındaki "Sınırsız" değeri (kaydırıcının en sonu). */
	static final int UNLIMITED_FPS = 260;

	/** Ön yükleme anında options.txt yoktu (sürüm katmanının ön yükleme girişi bildirir). */
	private static volatile boolean freshOptions, applied;

	private RecommendedSettings() {}

	/** Oyuna ayrılan belleğe göre öneri: 3 GB'tan az bellekte görüş mesafesi kısalır. */
	public static VideoSettings forMemory(long maxMemoryBytes) {
		int render = maxMemoryBytes < LOW_MEMORY ? 8 : 12;
		return new VideoSettings(render, 8, UNLIMITED_FPS, false, true, true, true, false, true);
	}

	/** Sürüm katmanı Minecraft yüklenmeden önce çağırır: ayar dosyası yoksa ilk açılıştır. */
	public static void markFreshOptions(boolean fresh) { freshOptions = fresh; }

	/** Her oyun tikinde: ilk açılışsa, yükleme bitince bir kez uygular. */
	public static void onTick() {
		if (!freshOptions || applied || Platform.game().loading()) return;
		applied = true;
		Platform.log().info("İlk açılış: önerilen video ayarları uygulanıyor");
		apply();
	}

	/** Önerilen ayarları oyunun ayarlarına yazar ve kaydeder. Ana iş parçacığında. */
	public static void apply() {
		Platform.game().applyVideoSettings(forMemory(Runtime.getRuntime().maxMemory()));
	}

	/** Testler için. */
	static void reset() {
		freshOptions = false;
		applied = false;
	}
}
