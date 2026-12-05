package com.patron.pclient.fabric;

import com.mojang.authlib.minecraft.UserApiService;
//#if MC >= 26.3
import com.mojang.authlib.services.MinecraftServicesDiscoveryService;
//#endif
import com.mojang.util.UndashedUuid;
import com.patron.pclient.mixin.MinecraftSessionAccessor;
import com.patron.pclient.platform.Async;
import com.patron.pclient.platform.Platform;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.User;
import net.minecraft.client.multiplayer.ProfileKeyPairManager;
import net.minecraft.client.multiplayer.chat.report.ReportEnvironment;
import net.minecraft.client.multiplayer.chat.report.ReportingContext;

/** Minecraft 26.3 oturum değiştirme (launcher'dan seçilen hesaba oyun içinde geçiş). */
final class SessionSwap {
	private record Prepared(User user, UserApiService api, boolean local) {}

	private SessionSwap() {}

	static void run(String name, String uuid, String token, String xuid, boolean local, Runnable done) {
		Prepared prepared = prepare(name, uuid, token, xuid, local);
		Minecraft.getInstance().execute(() -> {
			apply(prepared);
			done.run();
		});
	}

	private static UUID parseUuid(String text) {
		return text.contains("-") ? UUID.fromString(text) : UndashedUuid.fromStringLenient(text);
	}

	/** Ağ gerektiren hazırlık arka planda yapılır; oyun durumu yalnızca oyun iş parçacığında değişir. */
	private static Prepared prepare(String name, String uuid, String token, String xuid, boolean local) {
		Minecraft mc = Minecraft.getInstance();
		User user = new User(name, parseUuid(uuid), token,
			xuid.isEmpty() ? Optional.empty() : Optional.of(xuid), mc.getUser().getClientId());
		UserApiService api = UserApiService.OFFLINE;
		if (!local) {
			try {
				//#if MC >= 26.3
				api = MinecraftServicesDiscoveryService.create(mc.getProxy()).createUserApiService(token);
				//#else
				//$ api = new com.mojang.authlib.yggdrasil.YggdrasilAuthenticationService(mc.getProxy()).createUserApiService(token);
				//#endif
			} catch (RuntimeException e) {
				// Sohbet imzası olmadan da oyuna girilebilir; oturumun kendisi geçerlidir.
				Platform.log().warn("Hesap servisleri başlatılamadı", e);
			}
		}
		return new Prepared(user, api, local);
	}

	private static void apply(Prepared p) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level != null) return;
		MinecraftSessionAccessor a = (MinecraftSessionAccessor) mc;
		UserApiService api = p.api;
		User user = p.user;
		a.pclient$setUser(user);
		a.pclient$setUserApiService(api);
		a.pclient$setProfileFuture(CompletableFuture.supplyAsync(
			() -> mc.services().sessionService().fetchProfile(user.getProfileId(), true), Async.io()));
		a.pclient$setUserPropertiesFuture(CompletableFuture.supplyAsync(() -> {
			try {
				return api.fetchProperties();
			} catch (Exception e) {
				Platform.log().warn("Hesap özellikleri alınamadı", e);
				return UserApiService.OFFLINE_PROPERTIES;
			}
		}, Async.io()));
		a.pclient$setProfileKeyPairManager(p.local ? ProfileKeyPairManager.EMPTY_KEY_MANAGER
			: ProfileKeyPairManager.create(api, user, mc.gameDirectory.toPath()));
		a.pclient$setReportingContext(ReportingContext.create(ReportEnvironment.local(), api));
		Platform.log().info("PClient hesabı değişti: {}", user.getName());
	}
}
