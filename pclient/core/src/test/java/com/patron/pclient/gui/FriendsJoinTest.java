package com.patron.pclient.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.patron.pclient.L;
import com.patron.pclient.bridge.Social;
import com.patron.pclient.platform.FakeGame;
import com.patron.pclient.platform.FakeTextures;
import com.patron.pclient.platform.Keys;
import com.patron.pclient.platform.Platform;
import com.patron.pclient.platform.RecordingGfx;
import java.nio.file.Paths;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

/** Arkadaşın sunucusuna katılma: dünyadayken önce onay, sonra çıkış ve bağlantı (bu sırayla); menüdeyken hemen bağlanır. */
class FriendsJoinTest {
	private static final Social.Person FRIEND = new Social.Person("1", "alex", "Alex",
		new Social.Presence(true, "26.3", "play.example.net"), false, false);

	private static FakeGame install(boolean inWorld) {
		FakeGame game = FakeGame.install();
		game.inWorld = inWorld;
		Platform.init(game, new PcScreenTest.FakeScreens(), new FakeTextures(), RecordingGfx.FONTS, Paths.get("build", "test-config"));
		return game;
	}

	/** Harf harf (aralıklı) çizilen etiketin ilk harfinin konumu; en son çizilen eşleşme. */
	private static int[] spacedAt(RecordingGfx g, String label) {
		for (int i = g.calls.size() - label.length(); i >= 0; i--) {
			boolean match = true;
			for (int k = 0; k < label.length() && match; k++)
				match = g.calls.get(i + k).startsWith("text " + label.charAt(k) + " ");
			if (!match) continue;
			String[] p = g.calls.get(i).split(" ");
			return new int[] { Integer.parseInt(p[2]), Integer.parseInt(p[3]) };
		}
		return null;
	}

	@Test
	void inAWorldJoinAsksFirstThenDisconnectsAndConnects() {
		FakeGame game = install(true);
		PClientFriendsScreen s = new PClientFriendsScreen(null);
		s.resize(640, 360);
		s.joinFriend(FRIEND);
		assertTrue(game.calls.isEmpty(), "onaydan önce bağlanmamalı");

		RecordingGfx g = new RecordingGfx();
		s.render(g, 0, 0);
		int[] ok = spacedAt(g, L.upper(L.t("friends.join")));
		assertNotNull(ok, "onay penceresi çizilmedi");
		s.mouseClicked(ok[0] + 1, ok[1] + 2, Keys.MOUSE_LEFT);
		assertEquals(Arrays.asList("disconnect", "connect play.example.net"), game.calls);
	}

	@Test
	void inTheMenusJoinConnectsAtOnce() {
		FakeGame game = install(false);
		PClientFriendsScreen s = new PClientFriendsScreen(null);
		s.resize(640, 360);
		s.joinFriend(FRIEND);
		assertEquals(Arrays.asList("connect play.example.net"), game.calls);
	}
}
