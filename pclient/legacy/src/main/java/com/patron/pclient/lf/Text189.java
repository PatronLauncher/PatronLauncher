package com.patron.pclient.lf;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;

/** 1.8.9 / 1.12.2 sohbet metni yardımcıları: metin stili yalnızca 16 sohbet rengini taşır. */
public final class Text189 {
	private Text189() {}

	/** PClient rozeti: yazı tipi karışımı bu özel karakterin yerine logoyu çizer (Unicode özel kullanım alanı). */
	public static final char BADGE = '';

	private static final Formatting[] COLORS = { Formatting.BLACK, Formatting.DARK_BLUE, Formatting.DARK_GREEN, Formatting.DARK_AQUA,
		Formatting.DARK_RED, Formatting.DARK_PURPLE, Formatting.GOLD, Formatting.GRAY, Formatting.DARK_GRAY, Formatting.BLUE, Formatting.GREEN,
		Formatting.AQUA, Formatting.RED, Formatting.LIGHT_PURPLE, Formatting.YELLOW, Formatting.WHITE };
	private static final int[] RGB = { 0x000000, 0x0000AA, 0x00AA00, 0x00AAAA, 0xAA0000, 0xAA00AA, 0xFFAA00, 0xAAAAAA, 0x555555, 0x5555FF,
		0x55FF55, 0x55FFFF, 0xFF5555, 0xFF55FF, 0xFFFF55, 0xFFFFFF };

	/** RGB renge en yakın sohbet rengi (diğer sürümler tam rengi kullanır). */
	public static Formatting nearest(int rgb) {
		int best = 0;
		long bestD = Long.MAX_VALUE;
		for (int i = 0; i < RGB.length; i++) {
			long dr = (rgb >> 16 & 255) - (RGB[i] >> 16 & 255), dg = (rgb >> 8 & 255) - (RGB[i] >> 8 & 255), db = (rgb & 255) - (RGB[i] & 255);
			long d = dr * dr + dg * dg + db * db;
			if (d < bestD) {
				bestD = d;
				best = i;
			}
		}
		return COLORS[best];
	}

	/** Adın anılınca çalan nota (diğer sürümlerdeki "pling" sesi). */
	public static void mentionSound() {
		//#if MC >= 1.12
		//$ MinecraftClient.getInstance().getSoundManager().play(PositionedSoundInstance.method_12521(net.minecraft.sound.Sounds.BLOCK_NOTE_PLING, 1.6f));
		//#else
		MinecraftClient.getInstance().getSoundManager().play(PositionedSoundInstance.master(new Identifier("note.pling"), 1.6f));
		//#endif
	}
}
