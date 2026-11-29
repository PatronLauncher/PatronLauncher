package com.patron.pclient.bridge;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.patron.pclient.platform.Game;
import com.patron.pclient.platform.Platform;
import com.patron.pclient.platform.ScreenRef;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

/**
 * Hızlı yeniden başlatma: launcher'a dönülecek yer (dünya ya da sunucu) bildirilir, oyun kaydedilip
 * kapanır, launcher PClient'ı yeniden açar ve PClient ana menüye gelince oyuncuyu oraya geri götürür.
 */
public final class QuickRestart {
	private QuickRestart() {}

	private static Path file() { return Platform.game().gameDir().resolve("pclient").resolve("resume.json"); }

	/** worldKey ("sp:<klasör>" ya da "mp:<adres>") için launcher'a gönderilecek hedef; menüdeyken boş. */
	public static JsonObject target(String worldKey) {
		JsonObject body = new JsonObject();
		if (worldKey == null) return body;
		if (worldKey.startsWith("sp:")) body.addProperty("world", worldKey.substring(3));
		else if (worldKey.startsWith("mp:")) body.addProperty("server", worldKey.substring(3));
		return body;
	}

	/**
	 * Launcher'a yeniden başlatmayı bildirir, dünyadan çıkar (tek oyunculu dünya kaydedilir) ve oyunu
	 * kapatır. Launcher'a ulaşılamadıysa oyun yine kapanır ve false döner (değişiklikler sonraki açılışta).
	 */
	public static boolean restart() {
		Game game = Platform.game();
		String key = game.worldKey();
		JsonObject body = target(key);
		// Launcher bu sürecin kapanmasını bekler; yeni oyun eskisi kaydını bitirmeden açılmaz.
		long pid = pid();
		if (pid > 0) body.addProperty("pid", pid);
		boolean sent;
		try {
			Bridge.post("/v1/restart", body, 3000).get(4, TimeUnit.SECONDS);
			sent = true;
		} catch (Exception e) {
			sent = false;
		}
		if (key != null) game.disconnect();
		game.quit();
		return sent;
	}

	/** Dönüş kaydının geçerli sayıldığı süre: yarıda kalmış bir yeniden başlatma sonraki açılışı etkilemesin. */
	private static final long MAX_AGE_SECONDS = 300;

	/** Bu JVM'in süreç kimliği (Java 8: "pid@makine"); okunamazsa -1. */
	static long pid() {
		try {
			String name = java.lang.management.ManagementFactory.getRuntimeMXBean().getName();
			return Long.parseLong(name.substring(0, name.indexOf('@')));
		} catch (RuntimeException e) {
			return -1;
		}
	}

	/** Kayıt bu oyuna mı ait ve taze mi (launcher yazdığı anı ve Minecraft sürümünü ekler). */
	private static boolean fresh(JsonObject target) {
		if (!target.has("at") || !target.has("minecraft")) return false;
		long age = System.currentTimeMillis() / 1000 - target.get("at").getAsLong();
		return age >= -60 && age <= MAX_AGE_SECONDS && Platform.game().minecraftVersion().equals(target.get("minecraft").getAsString());
	}

	/** Ana menü açılınca çağrılır: kayıtlı taze bir hedef varsa bir kez oraya döner; kayıt her durumda silinir. */
	public static void resume(ScreenRef title) {
		Path file = file();
		if (!Files.isRegularFile(file)) return;
		JsonObject target;
		try {
			target = new JsonParser().parse(new String(Files.readAllBytes(file), StandardCharsets.UTF_8)).getAsJsonObject();
			Files.delete(file);
		} catch (IOException | RuntimeException e) {
			try {
				Files.deleteIfExists(file);
			} catch (IOException ignored) {
				// Silinemeyen bozuk kayıt bir sonraki açılışta yine yok sayılır.
			}
			return;
		}
		if (!fresh(target)) return;
		Game game = Platform.game();
		if (target.has("world")) game.execute(() -> game.openWorld(target.get("world").getAsString(), title));
		else if (target.has("server")) game.execute(() -> game.connect(target.get("server").getAsString(), title));
	}
}
