package com.patron.pclient.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.patron.pclient.platform.FakeGame;
import com.patron.pclient.platform.VideoSettings;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Önerilen video ayarları: değerler, yalnızca ilk açılışta bir kez, ve düğmeyle uygulama. */
class RecommendedSettingsTest {
	private static final long GB = 1024L * 1024 * 1024;
	private FakeGame game;

	@BeforeEach
	void setUp() {
		game = FakeGame.install();
		RecommendedSettings.reset();
	}

	@Test
	void valuesForANormalMemoryBudget() {
		VideoSettings s = RecommendedSettings.forMemory(4 * GB);
		assertEquals(12, s.renderDistance());
		assertEquals(8, s.simulationDistance());
		// 260 = oyunun "Sınırsız" değeri: kare hızı sınırlanmaz.
		assertEquals(260, s.maxFps());
		assertFalse(s.vsync());
		assertTrue(s.fancyGraphics());
		assertTrue(s.fastClouds());
		assertTrue(s.reducedParticles());
		assertFalse(s.entityShadows());
		assertTrue(s.throttleOnlyWhenMinimized());
	}

	@Test
	void lowMemoryGetsAShorterRenderDistance() {
		assertEquals(8, RecommendedSettings.forMemory(2 * GB).renderDistance());
		assertEquals(12, RecommendedSettings.forMemory(3 * GB).renderDistance());
	}

	@Test
	void firstRunAppliesOnceAfterLoading() {
		RecommendedSettings.markFreshOptions(true);
		game.loading = true;
		RecommendedSettings.onTick();
		assertNull(game.videoSettings);
		game.loading = false;
		RecommendedSettings.onTick();
		RecommendedSettings.onTick();
		assertEquals(1, game.calls.stream().filter("video"::equals).count());
	}

	@Test
	void existingOptionsAreLeftAlone() {
		RecommendedSettings.markFreshOptions(false);
		RecommendedSettings.onTick();
		assertNull(game.videoSettings);
	}

	@Test
	void applyUsesTheRecommendedValues() {
		RecommendedSettings.apply();
		assertEquals(RecommendedSettings.forMemory(Runtime.getRuntime().maxMemory()), game.videoSettings);
	}
}
