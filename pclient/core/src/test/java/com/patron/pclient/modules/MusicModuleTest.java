package com.patron.pclient.modules;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.patron.pclient.gui.PcScreenTest;
import com.patron.pclient.module.Module;
import com.patron.pclient.module.ModuleManager;
import com.patron.pclient.platform.FakeGame;
import com.patron.pclient.platform.Hooks;
import com.patron.pclient.platform.Platform;
import com.patron.pclient.platform.RecordingGfx;
import java.nio.file.Paths;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

/** Müzik modülü: kontrol tuşu ile ekrandaki oynatıcı kutusu birbirinden bağımsızdır. */
class MusicModuleTest {
	@Test
	void theKeyWorksWhileTheOnScreenPlayerIsHidden() {
		PcScreenTest.FakeScreens screens = new PcScreenTest.FakeScreens();
		Platform.init(FakeGame.install(), screens, null, RecordingGfx.FONTS, Paths.get("build", "test-config"));
		MusicModule music = new MusicModule();
		ModuleManager.init(Arrays.<Module>asList(music));
		music.setEnabled(true);
		assertTrue(music.visible(true));
		music.player.set(false);
		assertFalse(music.visible(true));
		assertTrue(Hooks.onKey(music.controlsKey.get()));
		assertEquals("MusicOverlayScreen", screens.current().getClass().getSimpleName());
	}
}
