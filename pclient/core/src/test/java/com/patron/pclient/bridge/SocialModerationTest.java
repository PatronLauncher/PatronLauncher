package com.patron.pclient.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.patron.pclient.platform.FakeGame;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** Oyun içi mesaj menüsü: yanıt, silme, bildirme ve panel bildirimleri sitenin biçimiyle çalışır. */
class SocialModerationTest {
	private static final String CHAT = "{\"messages\":["
		+ "{\"id\":1,\"from\":\"alex\",\"body\":\"selam\",\"at\":10},"
		+ "{\"id\":2,\"from\":\"me\",\"body\":\"naber\",\"at\":11,\"reply\":{\"id\":1,\"from\":\"alex\",\"body\":\"selam\",\"deleted\":false}},"
		+ "{\"id\":3,\"from\":\"alex\",\"body\":\"\",\"at\":12,\"deleted\":true},"
		+ "{\"id\":4,\"from\":\"alex\",\"body\":\"\",\"at\":13,\"gif\":{\"src\":\"https://patronlauncher.net/api/social/gif/media?u=x\",\"w\":120,\"h\":90}}"
		+ "],\"canSend\":true,\"iBlocked\":false,\"with\":{\"username\":\"alex\",\"displayUsername\":\"Alex\"}}";

	@AfterEach
	void reset() {
		Social.close();
	}

	private static FakeBridge chatWithAlex(String reply) throws Exception {
		FakeGame.install();
		FakeBridge bridge = new FakeBridge().on("/v1/social/api", 200, reply);
		Social.open("alex");
		FakeBridge.await(() -> Social.messages().size() == 4);
		return bridge;
	}

	private static JsonObject json(String s) { return (JsonObject) new JsonParser().parse(s); }

	@Test
	void messagesCarryReplyDeletedAndGif() throws Exception {
		try (FakeBridge bridge = chatWithAlex(CHAT)) {
			Social.Message reply = Social.messages().get(1);
			assertEquals(1, reply.reply().id());
			assertEquals("selam", reply.reply().body());
			assertFalse(reply.reply().mine());
			assertTrue(Social.messages().get(2).deleted());
			assertEquals("", Social.messages().get(2).body());
			assertEquals("https://patronlauncher.net/api/social/gif/media?u=x", Social.messages().get(3).gifUrl());
			assertNull(Social.messages().get(0).gifUrl());
		}
	}

	@Test
	void deletedEventBlanksTheMessageAndItsQuotes() throws Exception {
		try (FakeBridge bridge = chatWithAlex(CHAT)) {
			Social.reply(Social.messages().get(0));
			Social.handle(json("{\"type\":\"message-deleted\",\"with\":\"alex\",\"id\":1}"));
			Social.Message gone = Social.messages().get(0);
			assertTrue(gone.deleted());
			assertEquals("", gone.body());
			assertTrue(Social.messages().get(1).reply().deleted());
			assertEquals("", Social.messages().get(1).reply().body());
			// Silinen mesaja yanıt yazılmaz.
			assertNull(Social.replyTo());
		}
	}

	@Test
	void sendCarriesTheQuotedMessageOnce() throws Exception {
		try (FakeBridge bridge = chatWithAlex(CHAT)) {
			Social.reply(Social.messages().get(0));
			Social.send("evet");
			FakeBridge.await(() -> String.valueOf(bridge.bodies.get("/v1/social/api")).contains("/api/social/messages"));
			JsonObject req = json(bridge.bodies.get("/v1/social/api"));
			assertEquals("/api/social/messages", req.get("path").getAsString());
			assertEquals(1, req.getAsJsonObject("body").get("replyTo").getAsLong());
			assertNull(Social.replyTo());
		}
	}

	@Test
	void deletedMessagesCannotBeQuoted() throws Exception {
		try (FakeBridge bridge = chatWithAlex(CHAT)) {
			Social.reply(Social.messages().get(2));
			assertNull(Social.replyTo());
		}
	}

	@Test
	void reportSendsOnlyTheMessageIdReasonAndNote() throws Exception {
		try (FakeBridge bridge = chatWithAlex(CHAT)) {
			Social.report(1, "other", "  rahatsız ediyor  ");
			FakeBridge.await(() -> String.valueOf(bridge.bodies.get("/v1/social/api")).contains("/api/social/report"));
			JsonObject req = json(bridge.bodies.get("/v1/social/api"));
			assertEquals("POST", req.get("method").getAsString());
			JsonObject body = req.getAsJsonObject("body");
			assertEquals(3, body.entrySet().size());
			assertEquals(1, body.get("messageId").getAsLong());
			assertEquals("other", body.get("reason").getAsString());
			assertEquals("rahatsız ediyor", body.get("note").getAsString());
		}
	}

	@Test
	void unsendUsesThePostRoute() throws Exception {
		try (FakeBridge bridge = chatWithAlex(CHAT)) {
			Social.unsend(2);
			FakeBridge.await(() -> String.valueOf(bridge.bodies.get("/v1/social/api")).contains("/api/social/unsend"));
			JsonObject req = json(bridge.bodies.get("/v1/social/api"));
			assertEquals("POST", req.get("method").getAsString());
			assertEquals(2, req.getAsJsonObject("body").get("id").getAsLong());
		}
	}

	@Test
	void noticesAndMuteAreRead() throws Exception {
		FakeGame.install();
		long until = System.currentTimeMillis() / 1000 + 3600;
		String reply = "{\"notices\":[{\"id\":\"n1\",\"kind\":\"mute\",\"body\":\"spam\",\"until\":" + until + ",\"createdAt\":1}],\"mutedUntil\":" + until + "}";
		try (FakeBridge bridge = new FakeBridge().on("/v1/social/api", 200, reply)) {
			Social.refreshNotices();
			FakeBridge.await(() -> !Social.notices().isEmpty());
			assertTrue(Social.muted());
			assertEquals("mute", Social.notices().get(0).kind());
			assertEquals(until, Social.notices().get(0).until());
			Social.dismissNotice("n1");
			assertTrue(Social.notices().isEmpty());
		}
	}
}
