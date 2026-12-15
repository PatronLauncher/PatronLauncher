package com.patron.pclient.platform;

/**
 * Kapanırken takılan oyunu sonlandırır. Java, kapanış kancalarının hepsi bitene kadar kapanmaz; bir kanca takılırsa
 * (1.8.9'da AWT, çökmeden sonra) oyun penceresiz açık kalır ve mod dosyalarını kilitler, bir daha hiçbir sürüm açılmaz.
 */
public final class ExitGuard {
	private static final long GRACE_MS = 8_000;
	/** Dünya hâlâ kaydediliyorsa tanınan süre. */
	private static final long SAVING_MS = 60_000;
	private static final long POLL_MS = 100;

	private ExitGuard() {}

	/** Açılışta bir kez, olabildiğince erken çağrılır. */
	public static void install() { install(GRACE_MS, SAVING_MS); }

	static void install(long graceMs, long savingMs) {
		Runtime.getRuntime().addShutdownHook(new Thread(() -> {
			Thread watch = new Thread(() -> watch(graceMs, savingMs), "PClient exit guard");
			watch.setDaemon(true);
			watch.start();
		}, "PClient exit guard start"));
	}

	private static void watch(long graceMs, long savingMs) {
		long started = System.nanoTime();
		while (!expired((System.nanoTime() - started) / 1_000_000, saving(), graceMs, savingMs)) {
			try {
				Thread.sleep(POLL_MS);
			} catch (InterruptedException e) {
				break;
			}
		}
		// Launcher çökmeyi çıktıdan tanır; burada yalnızca takılan kapanış tamamlanır.
		Runtime.getRuntime().halt(0);
	}

	static boolean expired(long elapsedMs, boolean saving, long graceMs, long savingMs) {
		return elapsedMs >= (saving ? savingMs : graceMs);
	}

	/** Tek oyunculu dünyanın sunucusu hâlâ çalışıyor (kapanırken dünyayı kaydeder). */
	private static boolean saving() {
		for (Thread t : Thread.getAllStackTraces().keySet()) if (t.getName().equals("Server thread") && t.isAlive()) return true;
		return false;
	}
}
