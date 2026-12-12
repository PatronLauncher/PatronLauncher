//#if MC < 1.15
//$ package com.patron.pclient.mixin;
//$
//$ import com.mojang.blaze3d.font.GlyphProvider;
//$ import java.util.List;
//$ import java.util.Map;
//$ import net.minecraft.resources.ResourceLocation;
//$ import net.minecraft.server.packs.resources.ResourceManager;
//$ import net.minecraft.util.profiling.ProfilerFiller;
//$ import org.spongepowered.asm.mixin.Mixin;
//$ import org.spongepowered.asm.mixin.injection.At;
//$ import org.spongepowered.asm.mixin.injection.Inject;
//$ import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//$
//$ /**
//$  * Metin stili yazı tipi taşımadığı için PClient logosunun karakteri varsayılan yazı tipine katılır. assets/minecraft/font/default.json
//$  * eklemek olmaz: Minecraft kendi dosyasını sınıf yolundan okur, aynı adlı dosya onu gölgeler ve bütün yazılar kaybolur.
//$  */
//$ @Mixin(targets = "net.minecraft.client.gui.font.FontManager$1")
//$ public abstract class FontManagerMixin {
//$ 	@Inject(method = "apply(Ljava/util/Map;Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/util/profiling/ProfilerFiller;)V", at = @At("HEAD"))
//$ 	private void pclient$badge(Map<ResourceLocation, List<GlyphProvider>> fonts, ResourceManager resources, ProfilerFiller profiler, CallbackInfo ci) {
//$ 		List<GlyphProvider> all = fonts.get(new ResourceLocation("default"));
//$ 		if (all == null) return;
//$ 		List<GlyphProvider> badge = fonts.remove(new ResourceLocation("pclient", "badge"));
//$ 		if (badge != null) all.addAll(badge.subList(1, badge.size())); // ilki Minecraft'ın "eksik karakter" sağlayıcısı
//$ 	}
//$ }
//#endif
