package com.patron.pclient.fabric;

import com.patron.pclient.config.RecommendedSettings;
import java.nio.file.Files;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint;

/** Minecraft yüklenmeden önce: oyunun ayar dosyası yoksa ilk açılıştır ve önerilen ayarlar uygulanacaktır. */
public final class PClientPreLaunch implements PreLaunchEntrypoint {
	@Override public void onPreLaunch() {
		com.patron.pclient.platform.ExitGuard.install();
		// Pencere oluşturulmadan önce: launcher bu oyunu gizli hazırlıyorsa pencere görünmez açılır.
		com.patron.pclient.platform.WarmStart.begin(Boolean.getBoolean(com.patron.pclient.platform.WarmStart.PROPERTY));
		RecommendedSettings.markFreshOptions(!Files.exists(FabricLoader.getInstance().getGameDir().resolve("options.txt")));
		// Önerilen ayarların "ilk açılış" kararından sonra: launcher'ın içe aktardığı tuş/ses/FOV ayarları birleşir.
		com.patron.pclient.config.ImportedOptions.merge(FabricLoader.getInstance().getGameDir());
	}
}
