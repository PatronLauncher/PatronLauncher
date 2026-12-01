//#if MC >= 1.21.9
// Sodium'un ayar API'si (0.8+) yalnızca yeni sürümlerde var; eski sürümlerde bu sınıf derlenmez.
package com.patron.pclient.fabric;

import com.patron.pclient.L;
import com.patron.pclient.config.RecommendedSettings;
import net.caffeinemc.mods.sodium.api.config.ConfigEntryPoint;
import net.caffeinemc.mods.sodium.api.config.structure.ConfigBuilder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/**
 * Sodium'un görüntü ayarlarında "PClient" bölümü: "Önerilen ayarlar" düğmesi onay sorup önerileri uygular.
 * Yalnızca Sodium yüklüyse Sodium tarafından çağrılır (sodium:config_api_user girişi).
 */
public final class SodiumOptions implements ConfigEntryPoint {
	@Override public void registerConfigLate(ConfigBuilder b) {
		b.registerOwnModOptions()
			.setName("PClient")
			.addPage(b.createOptionPage()
				.setName(Component.literal(L.t("settings.performance")))
				.addOptionGroup(b.createOptionGroup()
					.addOption(b.createExternalButtonOption(Identifier.parse("pclient:recommended_settings"))
						.setName(Component.literal(L.t("settings.recommended")))
						.setTooltip(Component.literal(L.t("settings.recommendedText")))
						.setScreenConsumer(SodiumOptions::confirm))));
	}

	/** Onay penceresi; uygulanınca Sodium ekranı yeniden açılır ki yeni değerleri göstersin. */
	private static void confirm(Screen sodium) {
		Minecraft mc = Minecraft.getInstance();
		mc.setScreen(new ConfirmScreen(yes -> {
			if (yes) RecommendedSettings.apply();
			mc.setScreen(sodium);
		}, Component.literal(L.t("settings.recommendedTitle")), Component.literal(L.t("settings.recommendedText")),
			Component.literal(L.t("settings.recommendedApply")), Component.literal(L.t("common.cancel"))));
	}
}
//#endif
