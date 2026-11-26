package com.patron.pclient.platform;

/** Doku kaydı: PClient varlıkları (assets/pclient/...) ve çalışırken üretilen PNG'ler (sunucu simgesi, kapak). */
public interface Textures {
	/** assets/pclient/ altındaki bir dosya, ör. "textures/gui/logo.png". */
	Texture asset(String path);

	/** Aynı anahtar yeniden verilirse eski doku değiştirilir; PNG okunamazsa null. */
	Texture dynamic(String key, byte[] png);

	void release(Texture t);
}
