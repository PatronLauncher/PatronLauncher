package com.patron.pclient.lf;

import com.patron.pclient.config.ImportedOptions;
import com.patron.pclient.config.LegacyOptions;
import com.patron.pclient.config.RecommendedSettings;
import com.patron.pclient.platform.ExitGuard;
import com.patron.pclient.platform.WarmStart;
import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint;

/**
 * Minecraft yüklenmeden önce (modern sürümlerin ön yükleme girişiyle aynı sıra): ayar dosyası yoksa ilk açılıştır,
 * launcher'ın içe aktardığı ayarlar birleşir, sonra ortak ayarlar options.txt'den bu sürümün dosyasına çevrilir.
 */
public final class PClientLegacyPreLaunch implements PreLaunchEntrypoint {
	/** 1.11'den önce dil kodlarının ülke kısmı büyük harftir ("tr_TR"). */
	//#if MC >= 1.12
	//$ private static final boolean UPPER_CASE_COUNTRY = false;
	//#else
	private static final boolean UPPER_CASE_COUNTRY = true;
	//#endif

	@Override
	public void onPreLaunch() {
		ExitGuard.install();
		// Pencere oluşturulmadan önce: launcher bu oyunu gizli hazırlıyorsa pencere görünmez açılır.
		WarmStart.begin(Boolean.getBoolean(WarmStart.PROPERTY));
		Path dir = FabricLoader.getInstance().getGameDir();
		RecommendedSettings.markFreshOptions(!LegacyOptions.hasOptions(dir));
		ImportedOptions.merge(dir);
		LegacyOptions.pull(dir, UPPER_CASE_COUNTRY);
	}
}
