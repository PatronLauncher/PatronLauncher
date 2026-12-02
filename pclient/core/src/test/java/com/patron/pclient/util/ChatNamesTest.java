package com.patron.pclient.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Sohbette adın geçince vurgu: oyuncunun kendi mesajı vurgulanmaz, başkasının mesajında adı geçerse vurgulanır. */
class ChatNamesTest {
	@Test
	void ownMessagesAreNotMentions() {
		assertFalse(ChatNames.mentions("<Justt_> merhaba", "Justt_"));
		assertFalse(ChatNames.mentions("[OYUNCU] Justt_ » a", "Justt_"));
		assertFalse(ChatNames.mentions("[VIP] justt_: selam", "Justt_"));
	}

	@Test
	void othersNamingThePlayerAreMentions() {
		assertTrue(ChatNames.mentions("[OYUNCU] Ali » selam Justt_", "Justt_"));
		assertTrue(ChatNames.mentions("<Ali> justt_ nerdesin", "Justt_"));
		// Kendi mesajında kendi adını yazmak da anılma sayılmaz; başkası yazınca sayılır.
		assertFalse(ChatNames.mentions("Justt_ » ben Justt_", "Justt_"));
		assertFalse(ChatNames.mentions("Ali » selam herkese", "Justt_"));
		assertFalse(ChatNames.mentions("Ali » Justt_2 geldi", "Justt_"));
	}

	@Test
	void headAndNameIndexMatchTheBadgeRules() {
		assertEquals("[12:30] [VIP] Dev_1 »", ChatNames.head("[12:30] [VIP] Dev_1 » selam: x"));
		assertEquals(6, ChatNames.nameIndex("[VIP] Dev_1 »", "Dev_1"));
		assertEquals(-1, ChatNames.nameIndex("[VIP] Dev_12 »", "Dev_1"));
	}
}
