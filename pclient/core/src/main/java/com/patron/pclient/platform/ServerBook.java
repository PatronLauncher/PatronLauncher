package com.patron.pclient.platform;

/** Oyunun kayıtlı sunucuları (Çok Oyunculu listesi); oyunun kendi dosyasında saklanır. */
public interface ServerBook {
	/** Dosyadan yeniden okur. */
	void load();

	void save();

	int size();

	ServerEntry get(int index);

	/** Adresi verilen kayıtlı sunucu; yoksa null. */
	ServerEntry find(String address);

	/** Listeye ekler (Game.newServer ile oluşturulan kayıt). */
	void add(ServerEntry entry);

	void remove(ServerEntry entry);
}
