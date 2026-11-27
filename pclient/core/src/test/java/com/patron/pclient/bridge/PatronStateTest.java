package com.patron.pclient.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

/**
 * Launcher'dan ilk cevap gelene kadar giriş durumu "bilinmiyor"dur: ekranlar bu sürede "giriş yap" yerine
 * "bağlanıyor" gösterir (girişli oyuncu yanlışlıkla giriş ekranına yönlendirilmesin).
 */
class PatronStateTest {
	@Test
	void stateIsUnknownUntilTheLauncherAnswers() {
		assertFalse(Patron.known());
		Patron.read(new JsonParser().parse("{\"state\":\"signed_in\",\"username\":\"justt_\"}"));
		assertTrue(Patron.known());
		assertEquals(Patron.State.SIGNED_IN, Patron.state());
		assertEquals("justt_", Patron.name());
	}
}
