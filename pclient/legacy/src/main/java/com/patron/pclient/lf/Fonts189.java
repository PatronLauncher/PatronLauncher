package com.patron.pclient.lf;

import com.patron.pclient.platform.Fonts;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;

import java.util.ArrayList;
import java.util.List;

/** Minecraft 1.8.9 yazı tipi: metinler § kodlu String'dir. */
public final class Fonts189 implements Fonts {
	public static final Fonts189 INSTANCE = new Fonts189();

	private Fonts189() {}

	private static TextRenderer font() { return MinecraftClient.getInstance().textRenderer; }

	@Override public int width(String s) { return s == null ? 0 : font().getStringWidth(s); }

	@Override public List<String> split(String s, int maxWidth) { return font().wrapLines(s == null ? "" : s, Math.max(1, maxWidth)); }

	@Override public int lineHeight() { return font().fontHeight; }

	@Override public String substrByWidth(String s, int maxWidth) { return s == null ? "" : font().trimToWidth(s, Math.max(0, maxWidth)); }

	@Override public List<Object> splitStyled(Object text, int maxWidth) {
		return new ArrayList<Object>(split(text == null ? "" : String.valueOf(text), maxWidth));
	}
}
