package com.patron.pclient.fabric;

import com.patron.pclient.platform.Game;
import java.nio.file.Path;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;

/** Minecraft 26.3 oyun bilgileri. */
public final class Game26 implements Game {
	private static Minecraft mc() { return Minecraft.getInstance(); }

	@Override public String minecraftVersion() { return SharedConstants.getCurrentVersion().name(); }
	@Override public Path gameDir() { return mc().gameDirectory.toPath(); }
	@Override public String languageCode() { return mc().options.languageCode; }
	@Override public String clipboard() { return mc().keyboardHandler.getClipboard(); }
	@Override public void setClipboard(String s) { mc().keyboardHandler.setClipboard(s); }
	@Override public boolean inWorld() { return mc().level != null; }
	@Override public boolean isLocalServer() { return mc().isLocalServer(); }
	@Override public int fps() { return mc().getFps(); }
	@Override public boolean isKeyDown(int key) { return key != InputConstants.UNKNOWN.getValue() && InputConstants.isKeyDown(key); }
	@Override public String keyName(int key) { return InputConstants.Type.KEYBOARD.getOrCreate(key).getDisplayName().getString(); }
}
