package com.patron.pclient.platform;

/** Doku kaydı: PClient varlıkları (assets/pclient/...) ve çalışırken üretilen PNG'ler (sunucu simgesi, kapak). */
public interface Textures {
	/** Oyunun kaynaklarındaki bir doku: "textures/gui/logo.png" (pclient) ya da "minecraft:textures/...". */
	Texture asset(String path);

	/** Görseli oyunun piksel biçimine hazırlar; ağır iş olduğu için arka plan iş parçacığında çağrılır. */
	Object prepare(java.awt.image.BufferedImage image);

	/** prepare() sonucunu doku olarak yükler (ana iş parçacığında); aynı anahtar eski dokunun yerini alır. Olmazsa null. */
	default Texture dynamic(String key, Object prepared) { return dynamic(key, prepared, true); }

	/** smooth false: pikseller keskin kalır (skin); true: küçültülünce yumuşatılır (kapak, simge). */
	Texture dynamic(String key, Object prepared, boolean smooth);

	/** Her karede değişen görüntü (ARGB, w×h): aynı anahtarın dokusu yerinde güncellenir. Ana iş parçacığında çağrılır. */
	Texture stream(String key, int[] argb, int w, int h);

	void release(Texture t);
}
