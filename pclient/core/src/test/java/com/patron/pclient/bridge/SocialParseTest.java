package com.patron.pclient.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.patron.pclient.platform.FakeGame;
import org.junit.jupiter.api.Test;

/** Sitenin /api/social/friends yanıtı (canlıdaki biçim) oyundaki listeye aynen dönüşür. */
class SocialParseTest {
	private static final String FRIENDS = "{\"friends\":["
		+ "{\"id\":\"1\",\"username\":\"justt2\",\"displayUsername\":\"justt2\",\"since\":1,\"presence\":{\"online\":true,\"playing\":{\"version\":\"26.3\",\"server\":\"play.chickennw.com\",\"since\":1}},\"blocked\":false,\"muted\":false},"
		+ "{\"id\":\"2\",\"username\":\"cekuuuu\",\"displayUsername\":\"Cekuuuu\",\"since\":1,\"presence\":{\"online\":true,\"playing\":null},\"blocked\":false,\"muted\":true},"
		+ "{\"id\":\"4\",\"username\":\"s2kci\",\"displayUsername\":\"s2kcipromaX\",\"since\":1,\"presence\":null,\"blocked\":true,\"muted\":false}"
		+ "],\"incoming\":[{\"id\":\"9\",\"username\":\"yeni\",\"displayUsername\":\"Yeni\",\"at\":1}],\"outgoing\":[],"
		+ "\"blocked\":[{\"id\":\"4\",\"username\":\"s2kci\",\"displayUsername\":\"s2kcipromaX\"}]}";

	@Test
	void friendsPresenceAndFlags() {
		FakeGame.install();
		Social.applyFriends((JsonObject) new JsonParser().parse(FRIENDS));
		assertEquals(3, Social.friends().size());
		Social.Person j = Social.friend("justt2");
		assertEquals("play.chickennw.com", j.presence().server());
		assertEquals("26.3", j.presence().version());
		assertTrue(j.presence().playing());
		Social.Person c = Social.friend("cekuuuu");
		assertTrue(c.muted());
		assertTrue(c.presence().online());
		assertFalse(c.presence().playing());
		Social.Person s = Social.friend("s2kci");
		assertTrue(s.blocked());
		assertNull(s.presence());
		assertEquals(1, Social.incoming().size());
		assertEquals("Yeni", Social.incoming().get(0).display());
		assertTrue(Social.isBlocked("s2kci"));
	}
}
