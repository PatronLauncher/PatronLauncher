//#if MC >= 1.15
// Sodium 1.14.4'e hiç çıkmadı.
package com.patron.pclient.fabric;

import com.patron.pclient.L;
import com.patron.pclient.config.RecommendedSettings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Sodium'un görüntü ayarlarındaki "Önerilen ayarlar" düğmesi: onay sorar, uygular ve Sodium ekranına döner. */
public final class RecommendedPrompt {
	private RecommendedPrompt() {}

	public static void open(Screen sodium) {
		Minecraft mc = Minecraft.getInstance();
		mc.setScreen(new ConfirmScreen(yes -> {
			if (yes) RecommendedSettings.apply();
			mc.setScreen(yes ? fresh(sodium) : sodium);
		}, Component.literal(L.t("settings.recommendedTitle")), Component.literal(L.t("settings.recommendedText")),
			Component.literal(L.t("settings.recommendedApply")), Component.literal(L.t("common.cancel"))));
	}

	//#if MC < 1.17
	//$ /** 1.16.5'in Sodium'u (0.2) Minecraft'ın düğmelerini değil yalnızca kendi "drawable" listesini çizer. */
	//$ @SuppressWarnings("unchecked")
	//$ public static void draw(Screen sodium, net.minecraft.client.gui.components.Button button) {
	//$ 	try {
	//$ 		var field = sodium.getClass().getDeclaredField("drawable");
	//$ 		field.setAccessible(true);
	//$ 		((java.util.List<Object>) field.get(sodium)).add(button);
	//$ 	} catch (ReflectiveOperationException e) {
	//$ 		PClientFabric.LOG.warn("Sodium ekranına düğme konamadı: {}", String.valueOf(e));
	//$ 	}
	//$ }
	//#endif

	/** Eski Sodium ekranı değerleri açılışta okur: yeni değerleri göstermesi için ekran baştan kurulur (0.8+ kendisi yeniler). */
	static Screen fresh(Screen sodium) {
		//#if MC < 1.21.9
		//$ try {
		//$ 	var type = sodium.getClass();
		//$ 	var field = type.getDeclaredField("prevScreen");
		//$ 	field.setAccessible(true);
		//$ 	var constructor = type.getDeclaredConstructor(Screen.class);
		//$ 	constructor.setAccessible(true);
		//$ 	return (Screen) constructor.newInstance(field.get(sodium));
		//$ } catch (ReflectiveOperationException e) {
		//$ 	PClientFabric.LOG.warn("Sodium ekranı yenilenemedi: {}", String.valueOf(e));
		//$ }
		//#endif
		return sodium;
	}
}
//#endif
