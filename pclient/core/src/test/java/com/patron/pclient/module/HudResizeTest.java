package com.patron.pclient.module;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.patron.pclient.gui.PcScreenTest;
import com.patron.pclient.modules.CoordinatesModule;
import com.patron.pclient.platform.FakeGame;
import com.patron.pclient.platform.FakeTextures;
import com.patron.pclient.platform.Platform;
import com.patron.pclient.platform.RecordingGfx;
import java.nio.file.Paths;
import org.junit.jupiter.api.Test;

/** HUD düzenleyicide köşe tutamacıyla boyutlandırma. */
class HudResizeTest {
	private static HudModule drawn() {
		Platform.init(FakeGame.install(), new PcScreenTest.FakeScreens(), new FakeTextures(), RecordingGfx.FONTS, Paths.get("build", "tmp", "hud-resize"));
		CoordinatesModule m = new CoordinatesModule();
		m.render(new RecordingGfx(), true);
		return m;
	}

	@Test
	void draggingTheCornerScalesWithTheDistanceFromTheAnchor() {
		// Başlangıç 40x16 (ölçek 1), sabit köşe (100,50): fare 2 kat uzağa gidince ölçek 2.
		assertEquals(2.0, HudModule.cornerScale(1.0, 40, 16, 100, 50, 180, 82), 1e-9);
		// Yarı uzaklık yarı ölçek; ters yöne sürüklemek de mesafe sayılır.
		assertEquals(0.5, HudModule.cornerScale(1.0, 40, 16, 100, 50, 80, 42), 1e-9);
		// Ölçek 1.5'ken başlanırsa oran ona göre uygulanır.
		assertEquals(1.0, HudModule.cornerScale(1.5, 60, 24, 0, 0, 40, 16), 1e-9);
	}

	@Test
	void resizingKeepsTheOppositeEdgeInPlace() {
		HudModule m = drawn();
		int sw = 400, sh = 300;
		m.fx = 1;
		m.fy = 0;
		m.resize(1.5, true, false, sw, sh);
		assertEquals(1.5, m.scale.get(), 1e-9);
		assertEquals(sw, m.x(sw) + m.scaledW(), "sağ kenar ekranın sağında kalmalı");
		assertEquals(0, m.y(sh));

		m.moveTo(50, 60, sw, sh);
		int bottom = m.y(sh) + m.scaledH();
		m.resize(0.8, false, true, sw, sh);
		assertEquals(50, m.x(sw), "sol kenar yerinde kalmalı");
		assertEquals(bottom, m.y(sh) + m.scaledH(), 1, "alt kenar yerinde kalmalı");
	}
}
