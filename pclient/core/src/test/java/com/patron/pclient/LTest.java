package com.patron.pclient;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.patron.pclient.platform.FakeGame;
import org.junit.jupiter.api.Test;

/** Çeviriler çekirdekteki assets/pclient/lang dosyalarından okunur; Türkçe büyük harf kuralları korunur. */
class LTest {
	@Test
	void turkishUpperKeepsDottedI() {
		FakeGame game = FakeGame.install();
		game.language = "tr_tr";
		assertEquals("İSTEKLER", L.upper("istekler"));
		game.language = "en_us";
		assertEquals("ISTEKLER", L.upper("istekler"));
	}

	@Test
	void translatesFromCoreLanguageFiles() {
		FakeGame game = FakeGame.install();
		game.language = "tr_tr";
		assertEquals("Arkadaşlar", L.t("friends.tab.friends"));
		game.language = "en_us";
		assertEquals("Friends", L.t("friends.tab.friends"));
	}

	@Test
	void unknownLanguageFallsBackToEnglishAndUnknownKeyReturnsTheKey() {
		FakeGame game = FakeGame.install();
		game.language = "xx_xx";
		assertEquals("Friends", L.t("friends.tab.friends"));
		assertEquals("pclient.no.such.key", L.t("no.such.key"));
	}

	@Test
	void formatsArguments() {
		FakeGame game = FakeGame.install();
		game.language = "en_us";
		assertEquals("Playing on play.example.net", L.t("friends.playingOn", "play.example.net"));
	}
}
