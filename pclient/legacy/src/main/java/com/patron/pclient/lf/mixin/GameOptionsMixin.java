package com.patron.pclient.lf.mixin;

import com.patron.pclient.config.LegacyOptions;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.option.GameOptions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Oyun klasörü bütün sürümlerde ortak: bu sürüm ayarlarını kendi dosyasına yazar (options.txt'yi eski biçimle bozmaz),
 * her kayıttan sonra ortak ayarlar options.txt'ye çevrilir.
 */
@Mixin(GameOptions.class)
public abstract class GameOptionsMixin {
	@ModifyConstant(method = "<init>(Lnet/minecraft/client/MinecraftClient;Ljava/io/File;)V", constant = @Constant(stringValue = "options.txt"))
	private String pclient$legacyFile(String name) {
		return LegacyOptions.FILE;
	}

	@Inject(method = "save", at = @At("RETURN"))
	private void pclient$shareOptions(CallbackInfo ci) {
		LegacyOptions.push(FabricLoader.getInstance().getGameDir());
	}
}
