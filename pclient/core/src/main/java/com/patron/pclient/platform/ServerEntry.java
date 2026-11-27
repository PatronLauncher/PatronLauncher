package com.patron.pclient.platform;

/**
 * Bir sunucu kaydı (kayıtlı ya da önerilen). Ping sonuçları arka planda gelir; değerler her okumada günceldir.
 * Sürüm katmanı oyunun kendi sunucu nesnesini sarar; aynı sunucu için hep aynı kayıt döner.
 */
public interface ServerEntry {
	enum State { INITIAL, PINGING, UNREACHABLE, INCOMPATIBLE, SUCCESSFUL }

	String name();

	String address();

	/** Adı ve adresi değiştirir (kaydetmek için ServerBook.save). */
	void set(String name, String address);

	State state();

	/** Bir sonraki çizimde yeniden ping'lenir. */
	void resetPing();

	long ping();

	/** Oyuncu bilgisi geldiyse true; online/max yalnızca o zaman anlamlıdır. */
	boolean hasPlayers();

	int online();

	int max();

	/** Biçimli MOTD (Fonts.splitStyled / Gfx.styledText ile); yoksa null. */
	Object motd();

	/** MOTD'nin düz metni; yoksa "". */
	String motdText();

	/** Sunucunun bildirdiği sürüm adı; yoksa null. */
	String version();

	/** Ping'le gelen PNG simge; yoksa null. */
	byte[] icon();
}
