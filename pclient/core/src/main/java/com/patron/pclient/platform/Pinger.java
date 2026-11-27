package com.patron.pclient.platform;

/** Bir ekranın sunucu ping'leyicisi: ping arka planda yapılır, sonuç kayda yazılır. Ekran kapanınca stop. */
public interface Pinger {
	/** Kayıt henüz ping'lenmediyse ping'ler. */
	void ping(ServerEntry entry);

	/** Oyun tikinde çağrılır (açık bağlantıları ilerletir). */
	void tick();

	void stop();
}
