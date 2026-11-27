package com.patron.pclient.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.patron.pclient.L;
import com.patron.pclient.platform.FakeGame;
import com.patron.pclient.platform.FakeTextures;
import com.patron.pclient.platform.Keys;
import com.patron.pclient.platform.Platform;
import com.patron.pclient.platform.RecordingGfx;
import com.patron.pclient.platform.ServerEntry;
import java.nio.file.Paths;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

/** Sunucu ekleme formu: adres geçersizken Kaydet çalışmaz; geçerliyken yazılan ad ve adresle sunucu döner. */
class ServerEditTest {
	private static FakeGame install() {
		FakeGame game = FakeGame.install();
		Platform.init(game, new PcScreenTest.FakeScreens(), new FakeTextures(), RecordingGfx.FONTS, Paths.get("build", "test-config"));
		return game;
	}

	private static void type(PcScreen s, String text) {
		for (int i = 0; i < text.length(); i++) s.charTyped(text.charAt(i), 0);
	}

	private static void clickSave(PcScreen s) {
		RecordingGfx g = new RecordingGfx();
		s.render(g, 0, 0);
		int[] at = g.spacedAt(L.up("common.save"));
		assertNotNull(at, "Kaydet çizilmedi");
		s.mouseClicked(at[0] + 1, at[1] + 2, Keys.MOUSE_LEFT);
	}

	/** Ad kutusu odaktayken ad yazılır; sonra adres kutusunun yer tutucu metnine tıklanıp adres yazılır. */
	private static void fill(PcScreen s, String name, String address) {
		type(s, name);
		RecordingGfx g = new RecordingGfx();
		s.render(g, 0, 0);
		for (String c : g.calls) if (c.startsWith("text play.example.com ")) {
			String[] p = c.split(" ");
			s.mouseClicked(Integer.parseInt(p[2]) + 1, Integer.parseInt(p[3]) + 1, Keys.MOUSE_LEFT);
		}
		type(s, address);
	}

	@Test
	void invalidAddressKeepsSaveDisabled() {
		FakeGame game = install();
		game.addressesValid = false;
		AtomicReference<ServerEntry> added = new AtomicReference<>();
		PcScreen s = PClientServerEditScreen.add(null, added::set);
		s.resize(640, 360);
		fill(s, "Benim", "oyna.example.net");
		clickSave(s);
		assertNull(added.get());
	}

	@Test
	void validAddressSavesTheTypedServer() {
		install();
		AtomicReference<ServerEntry> added = new AtomicReference<>();
		PcScreen s = PClientServerEditScreen.add(null, added::set);
		s.resize(640, 360);
		fill(s, "Benim Sunucum", "oyna.example.net");
		clickSave(s);
		assertNotNull(added.get(), "sunucu eklenmedi");
		assertEquals("Benim Sunucum", added.get().name());
		assertEquals("oyna.example.net", added.get().address());
	}
}
