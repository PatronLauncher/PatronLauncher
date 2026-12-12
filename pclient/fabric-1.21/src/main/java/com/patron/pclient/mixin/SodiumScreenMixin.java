//#if MC >= 1.15 && MC < 1.21.9
//$ package com.patron.pclient.mixin;
//$
//$ import com.patron.pclient.L;
//$ import com.patron.pclient.fabric.RecommendedPrompt;
//$ import net.minecraft.client.gui.components.Button;
//$ import net.minecraft.client.gui.screens.Screen;
//$ import net.minecraft.network.chat.Component;
//$ import org.spongepowered.asm.mixin.Mixin;
//$ import org.spongepowered.asm.mixin.Pseudo;
//$ import org.spongepowered.asm.mixin.injection.At;
//$ import org.spongepowered.asm.mixin.injection.Inject;
//$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//$
//$ /**
//$  * Sodium'un ayar eklentisi 0.8'de (1.21.9+, SodiumOptions) geldi; öncesinde "Önerilen ayarlar" düğmesi Sodium'un görüntü
//$  * ayarlarında sol alta konur. Sodium yoksa ya da ekranı değişmişse hiçbir şey yapmaz.
//$  */
//$ @Pseudo
//$ @Mixin(targets = { "me.jellysquid.mods.sodium.client.gui.SodiumOptionsGUI", "net.caffeinemc.mods.sodium.client.gui.SodiumOptionsGUI" }, remap = false)
//$ public abstract class SodiumScreenMixin extends Screen {
//$ 	protected SodiumScreenMixin(Component title) { super(title); }
//$
//$ 	@Inject(method = "rebuildGUI", at = @At("TAIL"), remap = false, require = 0)
//$ 	private void pclient$recommended(CallbackInfo ci) {
//$ 		String label = "PClient: " + L.t("settings.recommended");
//$ 		int w = font.width(label) + 14;
		//#if MC >= 1.19.3
//$ 		addRenderableWidget(Button.builder(Component.literal(label), b -> RecommendedPrompt.open(this)).bounds(6, height - 30, w, 20).build());
		//#elif MC >= 1.17
//$ 		addRenderableWidget(new Button(6, height - 30, w, 20, Component.literal(label), b -> RecommendedPrompt.open(this)));
		//#else
//$ 		Button button = addButton(new Button(6, height - 26, w, 20, Component.literal(label), b -> RecommendedPrompt.open(this)));
//$ 		RecommendedPrompt.draw(this, button);
		//#endif
//$ 	}
//$ }
//#endif
