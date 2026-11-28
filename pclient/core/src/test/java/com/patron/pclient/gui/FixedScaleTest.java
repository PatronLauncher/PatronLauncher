package com.patron.pclient.gui;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * PClient ekranları oyunun arayüz ölçeğinden bağımsız, hep ölçek 2'deki gibi çizilir. HUD düzenleyici istisnadır:
 * HUD öğeleri oyunda arayüz ölçeğiyle çizildiği için düzenleyici de aynı ölçekte kalmalı.
 */
class FixedScaleTest {
	@Test
	void pclientScreensUseTheFixedScale() {
		assertTrue(new PcScreenTest.OneButton().fixedScale());
	}

	@Test
	void hudEditorFollowsTheGameScale() {
		assertFalse(new HudEditorScreen(null).fixedScale());
	}
}
