package com.patron.pclient.fabric;

import com.patron.pclient.platform.ScreenRef;
import com.patron.pclient.platform.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.options.LanguageSelectScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;

/** Minecraft 26.3 ekran yönetimi. PClient ekranları (çekirdek) HostScreen içinde açılır. */
public final class Screens26 implements Screens {
	/** Bir Minecraft ekranını çekirdeğe ScreenRef olarak taşır. */
	public record Vanilla(Screen screen) implements ScreenRef {}

	private static Minecraft mc() { return Minecraft.getInstance(); }

	/** ScreenRef → açılacak Minecraft ekranı. */
	public static Screen unwrap(ScreenRef ref) {
		if (ref == null) return null;
		if (ref instanceof Vanilla v) return v.screen();
		throw new IllegalArgumentException("Bilinmeyen ekran: " + ref);
	}

	@Override public void open(ScreenRef screen) { mc().gui.setScreen(unwrap(screen)); }

	@Override public ScreenRef current() { return mc().gui.screen() == null ? null : new Vanilla(mc().gui.screen()); }

	@Override public void close() { if (mc().gui.screen() != null) mc().gui.screen().onClose(); }

	@Override public ScreenRef vanilla(String which) {
		Screen parent = mc().gui.screen();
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
