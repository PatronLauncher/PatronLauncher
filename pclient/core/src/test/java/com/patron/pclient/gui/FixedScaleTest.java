package com.patron.pclient.gui;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * PClient ekranları ve HUD oyunun arayüz ölçeğinden bağımsız, hep ölçek 2'deki gibi çizilir. HUD de sabit ölçekte
 * çizildiği için HUD düzenleyici de sabit ölçektedir; konumlar oyundaki HUD ile örtüşür.
 */
class FixedScaleTest {
	@Test
	void pclientScreensUseTheFixedScale() {
		assertTrue(new PcScreenTest.OneButton().fixedScale());
	}

	@Test
	void hudEditorUsesTheFixedScaleLikeTheHud() {
		assertTrue(new HudEditorScreen(null).fixedScale());
	}
}
