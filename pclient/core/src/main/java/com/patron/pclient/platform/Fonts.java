package com.patron.pclient.platform;

import java.util.List;

/** Oyunun yazı tipi ölçüleri. */
public interface Fonts {
	int width(String s);

	/** Metni en çok maxWidth genişliğinde satırlara böler. */
	List<String> split(String s, int maxWidth);

	int lineHeight();

	/** Baştan en çok maxWidth genişliğe sığan kısım (biçim kodları korunmaz). */
	String substrByWidth(String s, int maxWidth);

	/** Biçimli metni (ServerEntry.motd gibi sürüm katmanı nesnesi ya da düz String) satırlara böler; Gfx.styledText ile çizilir. */
	java.util.List<Object> splitStyled(Object text, int maxWidth);
}
