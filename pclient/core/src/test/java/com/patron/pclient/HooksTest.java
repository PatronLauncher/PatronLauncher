package com.patron.pclient;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.patron.pclient.module.Module;
import com.patron.pclient.module.ModuleManager;
import com.patron.pclient.modules.FullbrightModule;
import com.patron.pclient.modules.VisualModules;
import com.patron.pclient.modules.ZoomModule;
import com.patron.pclient.platform.FakeGame;
import com.patron.pclient.platform.FakePlayer;
import com.patron.pclient.platform.Hooks;
import com.patron.pclient.platform.Keys;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

/** Karışımların çağırdığı kancalar: modül açıkken değeri değiştirir, kapalıyken girdiyi aynen döndürür. */
class HooksTest {
	private static final ZoomModule ZOOM = new ZoomModule();
	private static final FullbrightModule FULLBRIGHT = new FullbrightModule();
	private static final VisualModules.NoHurtCam HURT_CAM = new VisualModules.NoHurtCam();

	private static FakeGame install() {
		FakeGame game = FakeGame.install();
		game.inWorld = true;
		game.player = new FakePlayer(0, 64, 0);
		ModuleManager.init(Arrays.<Module>asList(ZOOM, FULLBRIGHT, HURT_CAM));
		return game;
	}

	@Test
	void zoomDividesTheFovByTheFactorWhileTheKeyIsHeld() {
		FakeGame game = install();
		ZOOM.setEnabled(true);
		ZOOM.animate.set(false);
		ZOOM.factor.set(4.0);
		assertEquals(70f, Hooks.zoomFov(70f), 1e-4);
		game.keysDown.add(Keys.C);
		assertEquals(17.5f, Hooks.zoomFov(70f), 1e-4);
		game.keysDown.clear();
		assertEquals(70f, Hooks.zoomFov(70f), 1e-4);
	}

	@Test
	void fullbrightGivesItsStrengthOnlyWhenOn() {
		install();
		FULLBRIGHT.setEnabled(false);
		assertEquals(0f, Hooks.fullbright(), 1e-6);
		FULLBRIGHT.setEnabled(true);
		FULLBRIGHT.strength.set(60.0);
		assertEquals(0.6f, Hooks.fullbright(), 1e-6);
	}

	/** Işık haritası yalnızca oyun tikinde yenilenir (menüde oyun durur); güç değişince hemen yenilenmesi istenir. */
	@Test
	void fullbrightReportsAChangeOnceSoTheLightmapRefreshes() {
		install();
		FULLBRIGHT.setEnabled(true);
		Hooks.fullbrightChanged();
		assertFalse(Hooks.fullbrightChanged());
		FULLBRIGHT.setEnabled(false);
		assertTrue(Hooks.fullbrightChanged());
		assertFalse(Hooks.fullbrightChanged());
	}

	@Test
	void hurtCameraShakeIsOffOnlyWithTheModule() {
		install();
		HURT_CAM.setEnabled(false);
		assertTrue(Hooks.cameraShake());
		HURT_CAM.setEnabled(true);
		assertFalse(Hooks.cameraShake());
	}
}
