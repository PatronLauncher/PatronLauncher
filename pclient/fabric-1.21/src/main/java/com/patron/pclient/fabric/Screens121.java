package com.patron.pclient.fabric;

import com.patron.pclient.platform.ScreenRef;
import com.patron.pclient.platform.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
//#if MC >= 1.20.5
import net.minecraft.client.gui.screens.options.LanguageSelectScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
//#else
//$ import net.minecraft.client.gui.screens.LanguageSelectScreen;
//$ import net.minecraft.client.gui.screens.OptionsScreen;
//#endif
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;

/** Minecraft 1.21.11 ekran yönetimi. PClient ekranları (çekirdek) HostScreen içinde açılır. */
public final class Screens121 implements Screens {
	/** Bir Minecraft ekranını çekirdeğe ScreenRef olarak taşır. */
	public record Vanilla(Screen screen) implements ScreenRef {}

	private static Minecraft mc() { return Minecraft.getInstance(); }

	/** ScreenRef → açılacak Minecraft ekranı. */
	public static Screen unwrap(ScreenRef ref) {
		if (ref == null) return null;
		if (ref instanceof Vanilla v) return v.screen();
		if (ref instanceof com.patron.pclient.gui.PcScreen pc) return HostScreen.of(pc);
		throw new IllegalArgumentException("Bilinmeyen ekran: " + ref);
	}

	@Override public void open(ScreenRef screen) { mc().setScreen(unwrap(screen)); }

	/** Minecraft ekranını çekirdeğe verir: barındırılan PClient ekranıysa ekranın kendisi. */
	public static ScreenRef wrap(Screen screen) {
		if (screen == null) return null;
		return screen instanceof HostScreen h ? h.screen() : new Vanilla(screen);
	}

	@Override public ScreenRef current() { return wrap(mc().screen); }

	@Override public void close() { if (mc().screen != null) mc().screen.onClose(); }

	@Override public ScreenRef vanilla(String which) {
		Screen parent = mc().screen;
		switch (which) {
			case "title": return new Vanilla(new TitleScreen());
			case "options": return new Vanilla(new OptionsScreen(parent, mc().options));
			case "multiplayer": return new Vanilla(new JoinMultiplayerScreen(parent));
			case "singleplayer": return new Vanilla(new SelectWorldScreen(parent));
			case "language": return new Vanilla(new LanguageSelectScreen(parent, mc().options, mc().getLanguageManager()));
			default: throw new IllegalArgumentException("Bilinmeyen Minecraft ekranı: " + which);
		}
	}

	@Override public void playClick() { mc().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F)); }
}
