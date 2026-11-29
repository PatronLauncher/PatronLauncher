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
		boolean sent;
		try {
			Bridge.post("/v1/restart", target(key), 3000).get(4, TimeUnit.SECONDS);
			sent = true;
		} catch (Exception e) {
			sent = false;
		}
		if (key != null) game.disconnect();
		game.quit();
		return sent;
	}

	/** Ana menü açılınca çağrılır: kayıtlı bir hedef varsa bir kez oraya döner ve kaydı siler. */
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
		Game game = Platform.game();
		if (target.has("world")) game.execute(() -> game.openWorld(target.get("world").getAsString(), title));
		else if (target.has("server")) game.execute(() -> game.connect(target.get("server").getAsString(), title));
	}
}
