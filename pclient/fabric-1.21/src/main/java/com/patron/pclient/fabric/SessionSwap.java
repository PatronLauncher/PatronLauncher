package com.patron.pclient.fabric;

//#if MC >= 1.18
import com.mojang.authlib.minecraft.UserApiService;
//#endif
import com.mojang.authlib.yggdrasil.YggdrasilAuthenticationService;
import com.patron.pclient.mixin.MinecraftSessionAccessor;
import com.patron.pclient.platform.Async;
import com.patron.pclient.platform.Platform;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.User;
//#if MC >= 1.19
import net.minecraft.client.multiplayer.ProfileKeyPairManager;
import net.minecraft.client.multiplayer.chat.report.ReportEnvironment;
import net.minecraft.client.multiplayer.chat.report.ReportingContext;
//#endif

/** Minecraft 1.21.11 oturum değiştirme (launcher'dan seçilen hesaba oyun içinde geçiş). */
final class SessionSwap {
	//#if MC >= 1.18
	private record Prepared(User user, UserApiService api, boolean local) {}
	//#elif MC >= 1.16
	//$ // 1.18 öncesi hesap servisi yalnızca sosyal etkileşim (engelleme) servisidir.
	//$ private record Prepared(User user, com.mojang.authlib.minecraft.SocialInteractionsService api, boolean local) {}
	//#else
	//$ // 1.16 öncesi hesaba bağlı servis yok.
	//$ private record Prepared(User user, Object api, boolean local) {}
	//#endif

	private SessionSwap() {}

	static void run(String name, String uuid, String token, String xuid, boolean local, Runnable done) {
		Prepared prepared = prepare(name, uuid, token, xuid, local);
		Minecraft.getInstance().execute(() -> {
			apply(prepared);
			done.run();
		});
	}

	private static UUID parseUuid(String text) {
		// Tiresiz biçim (launcher böyle verir); authlib'in yardımcısı eski sürümlerde yok.
		String dashed = text.contains("-") ? text
			: text.replaceFirst("(\\p{XDigit}{8})(\\p{XDigit}{4})(\\p{XDigit}{4})(\\p{XDigit}{4})(\\p{XDigit}{12})", "$1-$2-$3-$4-$5");
		return UUID.fromString(dashed);
	}

	/** Ağ gerektiren hazırlık arka planda yapılır; oyun durumu yalnızca oyun iş parçacığında değişir. */
	private static Prepared prepare(String name, String uuid, String token, String xuid, boolean local) {
		Minecraft mc = Minecraft.getInstance();
		//#if MC >= 1.21.9
		User user = new User(name, parseUuid(uuid), token,
			xuid.isEmpty() ? Optional.empty() : Optional.of(xuid), mc.getUser().getClientId());
		//#elif MC >= 1.20.2
		//$ User user = new User(name, parseUuid(uuid), token,
		//$ 	xuid.isEmpty() ? Optional.empty() : Optional.of(xuid), mc.getUser().getClientId(), User.Type.MSA);
		//#elif MC >= 1.18
		//$ User user = new User(name, parseUuid(uuid).toString().replace("-", ""), token,
		//$ 	xuid.isEmpty() ? Optional.empty() : Optional.of(xuid), mc.getUser().getClientId(), User.Type.MSA);
		//#else
		//$ User user = new User(name, parseUuid(uuid).toString().replace("-", ""), token, local ? "legacy" : "msa");
		//#endif
		//#if MC >= 1.18
		UserApiService api = UserApiService.OFFLINE;
		//#elif MC >= 1.16
		//$ com.mojang.authlib.minecraft.SocialInteractionsService api = new com.mojang.authlib.minecraft.OfflineSocialInteractions();
		//#else
		//$ Object api = null;
		//#endif
		//#if MC >= 1.16
		if (!local) {
			try {
				//#if MC >= 1.18
				api = new YggdrasilAuthenticationService(mc.getProxy()).createUserApiService(token);
				//#else
				//$ api = new YggdrasilAuthenticationService(mc.getProxy()).createSocialInteractionsService(token);
				//#endif
			} catch (Exception e) {
				// Sohbet imzası olmadan da oyuna girilebilir; oturumun kendisi geçerlidir.
				Platform.log().warn("Hesap servisleri başlatılamadı", e);
			}
		}
		//#endif
		return new Prepared(user, api, local);
	}

	private static void apply(Prepared p) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level != null) return;
		MinecraftSessionAccessor a = (MinecraftSessionAccessor) mc;
		var api = p.api;
		User user = p.user;
		a.pclient$setUser(user);
		//#if MC >= 1.18
		a.pclient$setUserApiService(api);
		//#elif MC >= 1.16
		//$ a.pclient$setSocialInteractionsService(api);
		//#endif
		//#if MC >= 1.20.2
		a.pclient$setProfileFuture(CompletableFuture.supplyAsync(
			//#if MC >= 1.21.9
			() -> mc.services().sessionService().fetchProfile(user.getProfileId(), true), Async.io()));
			//#else
			//$ () -> mc.getMinecraftSessionService().fetchProfile(user.getProfileId(), true), Async.io()));
			//#endif
		a.pclient$setUserPropertiesFuture(CompletableFuture.supplyAsync(() -> {
			try {
				return api.fetchProperties();
			} catch (Exception e) {
				Platform.log().warn("Hesap özellikleri alınamadı", e);
				return UserApiService.OFFLINE_PROPERTIES;
			}
		}, Async.io()));
		//#else
		//$ // 1.20.2 öncesi: profil özellikleri (kostüm vb.) ilk istekte yeniden alınır.
		//$ a.pclient$profileProperties().clear();
		//#endif
		//#if MC >= 1.19
		a.pclient$setProfileKeyPairManager(p.local ? ProfileKeyPairManager.EMPTY_KEY_MANAGER
			: ProfileKeyPairManager.create(api, user, mc.gameDirectory.toPath()));
		a.pclient$setReportingContext(ReportingContext.create(ReportEnvironment.local(), api));
		//#endif
		Platform.log().info("PClient hesabı değişti: {}", user.getName());
	}
}
