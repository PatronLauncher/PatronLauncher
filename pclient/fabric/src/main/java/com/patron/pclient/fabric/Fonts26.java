package com.patron.pclient.fabric;

import com.patron.pclient.platform.Fonts;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;

/** Minecraft 26.3 yazı tipi ölçüleri. */
public final class Fonts26 implements Fonts {
	public static final Fonts26 INSTANCE = new Fonts26();

	private Fonts26() {}

	@Override public int width(String s) { return Minecraft.getInstance().font.width(s); }

	@Override public int lineHeight() { return Minecraft.getInstance().font.lineHeight; }

	@Override public String substrByWidth(String s, int maxWidth) { return Minecraft.getInstance().font.plainSubstrByWidth(s, maxWidth); }

	@Override public List<String> split(String s, int maxWidth) {
		List<String> out = new ArrayList<>();
		for (FormattedCharSequence line : Minecraft.getInstance().font.split(FormattedText.of(s), maxWidth)) out.add(text(line));
		return out;
	}

	static String text(FormattedCharSequence seq) {
		StringBuilder b = new StringBuilder();
		seq.accept((index, style, codepoint) -> {
			b.appendCodePoint(codepoint);
			return true;
		});
		return b.toString();
	}
}
