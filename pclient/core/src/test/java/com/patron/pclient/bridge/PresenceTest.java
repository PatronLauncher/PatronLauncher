package com.patron.pclient.bridge;

import static org.junit.jupiter.api.Assertions.assertThrows;

import com.patron.pclient.platform.FakeGame;
import java.util.Collections;
import java.util.UUID;
import java.util.concurrent.CompletionException;
import org.junit.jupiter.api.Test;

/** Ağ hatasında varlık sorgusu başarısız olur (boş liste dönmez): son bilinen PClient rozetleri kesintide kaybolmaz. */
class PresenceTest {
	@Test
	void networkFailureFailsTheExchange() {
		FakeGame.install();
		assertThrows(CompletionException.class,
			() -> Presence.exchange("http://127.0.0.1:1", new UUID(0, 1), Collections.singletonList(new UUID(0, 2))).join());
	}
}
