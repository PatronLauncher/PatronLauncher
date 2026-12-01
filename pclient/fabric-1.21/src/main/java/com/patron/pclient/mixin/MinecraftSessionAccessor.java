package com.patron.pclient.mixin;

import com.mojang.authlib.minecraft.UserApiService;
//#if MC >= 1.20.2
import com.mojang.authlib.yggdrasil.ProfileResult;
//#endif
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.User;
import net.minecraft.client.multiplayer.ProfileKeyPairManager;
import net.minecraft.client.multiplayer.chat.report.ReportingContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Oyun içi hesap değiştirme: Minecraft'ın oturuma bağlı alanları. */
@Mixin(Minecraft.class)
public interface MinecraftSessionAccessor {
	@Mutable @Accessor("user") void pclient$setUser(User user);

	@Mutable @Accessor("userApiService") void pclient$setUserApiService(UserApiService service);

	//#if MC >= 1.20.2
	@Mutable @Accessor("profileFuture") void pclient$setProfileFuture(CompletableFuture<ProfileResult> future);

	@Mutable @Accessor("userPropertiesFuture") void pclient$setUserPropertiesFuture(CompletableFuture<UserApiService.UserProperties> future);
	//#else
	//$ @Accessor("profileProperties") com.mojang.authlib.properties.PropertyMap pclient$profileProperties();
	//#endif

	@Mutable @Accessor("profileKeyPairManager") void pclient$setProfileKeyPairManager(ProfileKeyPairManager manager);

	@Accessor("reportingContext") void pclient$setReportingContext(ReportingContext context);
}
