package com.patron.pclient.platform;

import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/** Ağ ve disk işleri için arka plan iş havuzu (oyunun kapanmasını engellemeyen iş parçacıkları). */
public final class Async {
	private static final AtomicInteger COUNT = new AtomicInteger();
	private static final ExecutorService IO = Executors.newCachedThreadPool(r -> {
		Thread t = new Thread(r, "pclient-io-" + COUNT.incrementAndGet());
		t.setDaemon(true);
		return t;
	});

	private static final ScheduledExecutorService TIMER = Executors.newSingleThreadScheduledExecutor(r -> {
		Thread t = new Thread(r, "pclient-timer");
		t.setDaemon(true);
		return t;
	});

	private Async() {}

	/** CompletableFuture.delayedExecutor (Java 9) karşılığı: işi gecikmeyle arka planda çalıştırır. */
	public static void later(long delay, TimeUnit unit, Runnable task) {
		TIMER.schedule(() -> IO.execute(task), delay, unit);
	}

	public static Executor io() { return IO; }

	/** İşi arka planda çalıştırır; fırlattığı hata geleceğe taşınır. */
	public static <T> CompletableFuture<T> io(Callable<T> work) {
		return CompletableFuture.supplyAsync(() -> {
			try {
				return work.call();
			} catch (RuntimeException e) {
				throw e;
			} catch (Exception e) {
				throw new CompletionException(e);
			}
		}, IO);
	}
}
