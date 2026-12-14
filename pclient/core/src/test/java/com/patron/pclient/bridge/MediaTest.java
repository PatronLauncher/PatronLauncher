package com.patron.pclient.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.patron.pclient.platform.FakeGame;
import org.junit.jupiter.api.Test;

/** Müzik düğmeleri: basılan düğmenin sonucu, oynatıcının geç gelen eski durumuyla geri dönmez. */
class MediaTest {
	private static final String NOW = "/v1/media/now";

	private static String state(boolean playing, long position) {
		return "{\"title\":\"Song\",\"artists\":\"A\",\"image\":null,\"duration_ms\":200000,\"progress_ms\":" + position + ",\"is_playing\":" + playing
			+ ",\"shuffle\":false,\"device\":\"Player\",\"volume\":50}";
	}

	/** Sorguyu sürekli çağırarak (her kare gibi) verilen süre boyunca koşulun hep doğru kaldığını denetler. */
	private static void holds(long ms, java.util.function.BooleanSupplier ok) throws InterruptedException {
		for (long end = System.currentTimeMillis() + ms; System.currentTimeMillis() < end; Thread.sleep(10)) {
			Media.poll(1500);
			assertTrue(ok.getAsBoolean());
		}
	}

	private static void polled(java.util.function.BooleanSupplier done) throws InterruptedException {
		FakeBridge.await(() -> {
			Media.poll(0);
			return done.getAsBoolean();
		});
	}

	@Test
	void pausedStaysPausedWhileThePlayerStillReportsPlaying() throws Exception {
		FakeGame.install();
		try (FakeBridge bridge = new FakeBridge().on(NOW, 200, state(true, 10_000)).on("/v1/media/control", 200, "{\"ok\":true}")) {
			polled(() -> Media.track() != null && Media.track().playing());
			Media.control("pause", null);
			assertFalse(Media.track().playing());
			holds(1200, () -> !Media.track().playing());
			// Eski durum sürerken sık sorulur; oynatıcı onaylayınca gerçek durum geçerli olur.
			assertTrue(bridge.hits(NOW) >= 3, "sorgu sayısı " + bridge.hits(NOW));
			bridge.reply(NOW, state(false, 11_000));
			polled(() -> Media.track().progressMs() == 11_000);
			bridge.reply(NOW, state(true, 12_000));
			polled(() -> Media.track().playing());
			assertTrue(Media.track().playing(), "onaydan sonra oynatıcının durumu izlenir");
		}
	}

	@Test
	void seekKeepsItsPositionUntilThePlayerCatchesUp() throws Exception {
		FakeGame.install();
		try (FakeBridge bridge = new FakeBridge().on(NOW, 200, state(true, 10_000)).on("/v1/media/control", 200, "{\"ok\":true}")) {
			polled(() -> Media.track() != null && Media.track().progressMs() == 10_000);
			Media.control("seek", 90_000L);
			holds(1000, () -> Media.track().position() >= 90_000 && Media.track().position() < 93_000);
			bridge.reply(NOW, state(true, 91_000));
			polled(() -> Media.track().progressMs() == 91_000);
			assertEquals(91_000, Media.track().progressMs());
		}
	}

	@Test
	void aRefusedControlReturnsToThePlayersState() throws Exception {
		FakeGame.install();
		try (FakeBridge bridge = new FakeBridge().on(NOW, 200, state(true, 10_000)).on("/v1/media/control", 400, "{\"error\":\"olmadı\"}")) {
			polled(() -> Media.track() != null && Media.track().playing());
			Media.control("pause", null);
			polled(() -> Media.track().playing());
			assertTrue(Media.track().playing());
		}
	}
}
