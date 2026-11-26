package com.patron.pclient.platform;

import java.util.List;

/** Oyunun yazı tipi ölçüleri. */
public interface Fonts {
	int width(String s);

	/** Metni en çok maxWidth genişliğinde satırlara böler. */
	List<String> split(String s, int maxWidth);

	int lineHeight();
}
