package com.patron.pclient.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.patron.pclient.platform.FakeGame;
import org.junit.jupiter.api.Test;

/** Arkadaş tuşu (U) son mesaj atanın sohbetini açar: Social son gelen mesajın göndereni bir kez verir. */
class SocialLastMessageTest {
	private static JsonObject message(String with, boolean muted) {
		return (JsonObject) new JsonParser().parse("{\"type\":\"message\",\"with\":\"" + with + "\",\"muted\":" + muted
			+ ",\"message\":{\"id\":7,\"from\":\"" + with + "\",\"body\":\"selam\",\"at\":1}}");
	}

	@Test
	void theLastSenderIsGivenOnce() {
		FakeGame.install();
		assertNull(Social.takeLastIncoming());
		Social.handle(message("alex", false));
		assertEquals("alex", Social.takeLastIncoming());
		assertNull(Social.takeLastIncoming());
	}

	@Test
	void mutedSendersAreNotOffered() {
		FakeGame.install();
		Social.handle(message("spam", true));
		assertNull(Social.takeLastIncoming());
	}
}
