package com.patron.pclient.lf;

import com.patron.pclient.gui.PcScreen;
import com.patron.pclient.platform.ScreenRef;
import com.patron.pclient.platform.Screens;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.SettingsScreen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.gui.screen.options.LanguageOptionsScreen;
import net.minecraft.client.gui.screen.world.SelectWorldScreen;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.util.Identifier;

/** Minecraft 1.8.9 ekran yönetimi. PClient ekranları (çekirdek) HostScreen189 içinde açılır. */
public final class Screens189 implements Screens {
	/** Bir Minecraft ekranını çekirdeğe ScreenRef olarak taşır. */
	public static final class Vanilla implements ScreenRef {
		final Screen screen;

		Vanilla(Screen screen) { this.screen = screen; }
	}

	private static MinecraftClient mc() { return MinecraftClient.getInstance(); }

	/** ScreenRef → açılacak Minecraft ekranı. */
	public static Screen unwrap(ScreenRef ref) {
		if (ref == null) return null;
		if (ref instanceof Vanilla) return ((Vanilla) ref).screen;
		if (ref instanceof PcScreen) return HostScreen189.of((PcScreen) ref);
		throw new IllegalArgumentException("Bilinmeyen ekran: " + ref);
	}

	public static ScreenRef wrap(Screen screen) {
		if (screen == null) return null;
		return screen instanceof HostScreen189 ? ((HostScreen189) screen).screen() : new Vanilla(screen);
	}

	@Override public void open(ScreenRef screen) { mc().setScreen(unwrap(screen)); }

	@Override public ScreenRef current() { return wrap(mc().currentScreen); }

	/** 1.8.9 ekranlarında kapatma yöntemi yok: barındırılan ekran kendi üst ekranını açar, vanilla ekran oyuna döner. */
	@Override public void close() {
		Screen s = mc().currentScreen;
		if (s instanceof HostScreen189) ((HostScreen189) s).screen().onClose();
		else if (s != null) mc().setScreen(null);
	}

	@Override public ScreenRef vanilla(String which) {
		Screen parent = mc().currentScreen;
		switch (which) {
			case "title": return new Vanilla(new TitleScreen());
			case "options": return new Vanilla(new SettingsScreen(parent, mc().options));
			case "multiplayer": return new Vanilla(new MultiplayerScreen(parent));
			case "singleplayer": return new Vanilla(new SelectWorldScreen(parent));
			case "language": return new Vanilla(new LanguageOptionsScreen(parent, mc().options, mc().getLanguageManager()));
			default: throw new IllegalArgumentException("Bilinmeyen Minecraft ekranı: " + which);
		}
	}

	@Override public void playClick() {
		//#if MC >= 1.12
		//$ mc().getSoundManager().play(PositionedSoundInstance.method_12521(net.minecraft.sound.Sounds.UI_BUTTON_CLICK, 1.0F));
		//#else
		mc().getSoundManager().play(PositionedSoundInstance.master(new Identifier("gui.button.press"), 1.0F));
		//#endif
	}
}
