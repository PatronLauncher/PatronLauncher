package com.patron.pclient.platform;

import java.nio.file.Path;

/** Çekirdeğin çalışan oyundan istediği bilgiler ve işlemler; her ihtiyaç için bir yöntem eklenir. */
public interface Game {
	String minecraftVersion();

	Path gameDir();

	/** Oyunun dil kodu, ör. "tr_tr". */
	String languageCode();

	String clipboard();

	void setClipboard(String s);

	boolean inWorld();

	boolean isLocalServer();

	int fps();

	/** Klavye tuşu şu an basılı mı (GLFW kodu). */
	boolean isKeyDown(int key);

	/** Tuşun oyundaki görünen adı (oyunun diliyle). */
	String keyName(int key);
}
