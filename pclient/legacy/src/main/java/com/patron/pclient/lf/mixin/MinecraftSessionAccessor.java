package com.patron.pclient.lf.mixin;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.Session;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Oyun içinden hesap değiştirme: oyunun oturumu (son alan) launcher'dan gelen hesapla değiştirilir. */
@Mixin(MinecraftClient.class)
public interface MinecraftSessionAccessor {
	@Mutable
	@Accessor("session")
	void pclient$setSession(Session session);
}
