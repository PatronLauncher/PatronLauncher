package com.patron.pclient.fabric;

import com.patron.pclient.platform.Fonts;
import java.util.ArrayList;
import java.util.List;
//#if MC >= 1.16
import net.minecraft.ChatFormatting;
//#endif
import net.minecraft.client.Minecraft;
//#if MC >= 1.16
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;
//#endif

/** Minecraft 1.21.11 yazı tipi ölçüleri. */
public final class Fonts121 implements Fonts {
	public static final Fonts121 INSTANCE = new Fonts121();

	private Fonts121() {}

	@Override public int width(String s) { return Minecraft.getInstance().font.width(s); }

	@Override public int lineHeight() { return Minecraft.getInstance().font.lineHeight; }

	//#if MC >= 1.16
	@Override public String substrByWidth(String s, int maxWidth) { return Minecraft.getInstance().font.plainSubstrByWidth(s, maxWidth); }

	@Override public List<String> split(String s, int maxWidth) {
		List<String> out = new ArrayList<>();
		for (FormattedCharSequence line : Minecraft.getInstance().font.split(FormattedText.of(s), maxWidth)) out.add(text(line));
		return out;
	}

	@Override public List<Object> splitStyled(Object text, int maxWidth) {
		var font = Minecraft.getInstance().font;
		FormattedText source = text instanceof FormattedText t ? t : FormattedText.of(String.valueOf(text));
		return new ArrayList<>(font.split(source, maxWidth));
	}

	/**
	 * Satırın metni; biçim (kalın, renk…) § kodlarıyla korunur ki çekirdek String olarak bölüp çizebilsin
	 * (ör. "§l" ile başlayan başlık her satırda kalın kalır). Biçimsiz metinde kod eklenmez.
	 */
	static String text(FormattedCharSequence seq) {
		StringBuilder b = new StringBuilder();
		Style[] last = { Style.EMPTY };
		seq.accept((index, style, codepoint) -> {
			if (!style.equals(last[0])) {
				if (!last[0].isEmpty()) b.append("§r");
				appendCodes(b, style);
				last[0] = style;
			}
			b.appendCodePoint(codepoint);
			return true;
		});
		return b.toString();
	}

	private static void appendCodes(StringBuilder b, Style style) {
		if (style.getColor() != null) {
			for (ChatFormatting f : ChatFormatting.values()) {
				TextColor legacy = TextColor.fromLegacyFormat(f);
				if (legacy != null && legacy.getValue() == style.getColor().getValue()) {
					b.append(f.toString());
					break;
				}
			}
		}
		if (style.isObfuscated()) b.append("§k");
		if (style.isBold()) b.append("§l");
		if (style.isStrikethrough()) b.append("§m");
		if (style.isUnderlined()) b.append("§n");
		if (style.isItalic()) b.append("§o");
	}
	//#else
	//$ // 1.16 öncesi: biçim zaten § kodlarıyla String'de taşınır; bölme de String üzerinde yapılır.
	//$ @Override public String substrByWidth(String s, int maxWidth) { return Minecraft.getInstance().font.substrByWidth(s, maxWidth); }
	//$
	//$ @Override public List<String> split(String s, int maxWidth) { return new ArrayList<>(Minecraft.getInstance().font.split(s, maxWidth)); }
	//$
	//$ @Override public List<Object> splitStyled(Object text, int maxWidth) {
	//$ 	String source = text instanceof net.minecraft.network.chat.Component c ? c.getColoredString() : String.valueOf(text);
	//$ 	return new ArrayList<>(Minecraft.getInstance().font.split(source, maxWidth));
	//$ }
	//#endif
}
