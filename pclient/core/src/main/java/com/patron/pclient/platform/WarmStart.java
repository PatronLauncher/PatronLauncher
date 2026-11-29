package com.patron.pclient.platform;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/**
 * Hazır bekleyen oyun: launcher PClient'ı gizli pencereyle önceden açar (-Dpclient.warm=true). Oyun ana menüde
 * sessiz ve düşük kare hızıyla bekler; launcher standart girdiye "SHOW" yazınca pencere görünür. Satırlar:
 * "SHOW", "SHOW server <adres>", "QUIT". Gizliyken girdi kapanırsa (launcher kapandı ya da çöktü) oyun kendini kapatır.
 */
public final class WarmStart {
	/** Launcher'ın verdiği sistem özelliği: bu oyun hazır bekleyen oyundur. */
	public static final String PROPERTY = "pclient.warm";
	/** Gizliyken kare sınırı. */
	public static final int HIDDEN_FPS = 5;
	/** Gizli oyun ana menüye ulaşınca çıktıya bir kez yazılır (launcher "hazır" sayar). */
	public static final String READY_MARKER = "PCLIENT_WARM_READY";

	private static volatile boolean warm, hidden;
	private static boolean warmAnnounced, readyAnnounced;
	/** Menü yüklenmeden gelen "SHOW server": menüye ulaşınca bağlanılır (yükleme sonu ana menüyü açar). */
	private static String pendingServer;

	private WarmStart() {}

	/** Açılışta bir kez: bu oyun hazır bekleyen oyun mu. */
	public static void begin(boolean warmStart) {
		warm = warmStart;
		hidden = warmStart;
		warmAnnounced = false;
		readyAnnounced = false;
		pendingServer = null;
	}

	/** Pencere henüz gösterilmedi (gizli oluşturulur, ses ve kare hızı kısılır). */
	public static boolean hidden() { return hidden; }

	/** Hazır bekleyen oyunsa launcher'ın komutlarını arka planda okur. */
	public static void start(InputStream in) {
		if (!warm) return;
		Thread reader = new Thread(() -> read(in), "PClient warm start");
		reader.setDaemon(true);
		reader.start();
	}

	/** Girdi kapanana kadar satırları işler, sonra girdinin kapandığını bildirir. */
	static void read(InputStream in) {
		try (BufferedReader lines = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
			for (String line; (line = lines.readLine()) != null;) handle(line);
		} catch (IOException e) {
			Platform.log().warn("Launcher bağlantısı okunamadı: {}", e.toString());
		}
		endOfInput();
	}

	/** Launcher'dan gelen tek satır; oyun iş parçacığında uygulanır. Soğuk açılmış oyunda yok sayılır. */
	public static void handle(String line) {
		if (!warm || line == null) return;
		String text = line.trim();
		if (text.equals("QUIT")) {
			Platform.game().execute(() -> Platform.game().quit());
			return;
		}
		if (!text.equals("SHOW") && !text.startsWith("SHOW server ")) return;
		String server = text.startsWith("SHOW server ") ? text.substring("SHOW server ".length()).trim() : "";
		Platform.game().execute(() -> {
			if (hidden) {
				hidden = false;
				Platform.game().showWindow();
			}
			if (server.isEmpty()) return;
			if (menuReached()) Platform.game().connect(server, null);
			else pendingServer = server;
		});
	}

	/** Launcher gitti: oyun hâlâ gizliyse kimse göremeyeceği için kapanır; oynanıyorsa sürer. */
	public static void endOfInput() {
		if (warm && hidden) Platform.game().execute(() -> Platform.game().quit());
	}

	private static synchronized boolean menuReached() { return warmAnnounced || readyAnnounced; }

	/** Menüye ulaşıldıysa bekleyen sunucuya bağlanır (oyun iş parçacığında, her açılış tikinde çağrılır). */
	public static void connectPending() {
		String server;
		synchronized (WarmStart.class) {
			if (pendingServer == null || !(warmAnnounced || readyAnnounced)) return;
			server = pendingServer;
			pendingServer = null;
		}
		Platform.game().connect(server, null);
	}

	/**
	 * Menüye ya da dünyaya ulaşılan tikte yazılacak işaret; yazılacak bir şey yoksa null. Gizli oyun bir kez
	 * {@link #READY_MARKER}, gösterildikten sonra bir kez {@link Hooks#READY_MARKER} yazar.
	 */
	public static synchronized String readyMarker() {
		if (hidden) {
			if (warmAnnounced) return null;
			warmAnnounced = true;
			return READY_MARKER;
		}
		if (readyAnnounced) return null;
		readyAnnounced = true;
		return Hooks.READY_MARKER;
	}
}
