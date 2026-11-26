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

	/** İşi oyunun ana iş parçacığında çalıştırır (oyun durumu yalnızca orada değişir). */
	void execute(Runnable task);

	void openUri(String uri);

	void openPath(Path path);

	boolean isModLoaded(String modId);

	/** PClient'ın kendi sürümü, ör. "1.2.0". */
	String modVersion();

	/** Kaynak paketi (ör. "file/Paket.zip") seçili mi. */
	boolean resourcePackActive(String id);

	/** Kaynak paketini açar/kapatır ve kaynakları yeniden yükler; paket eklenemezse false. */
	boolean toggleResourcePack(String id);

	/**
	 * Oyun oturumunu launcher'dan gelen hesaba geçirir. Ağ gerektiren hazırlık çağıran iş parçacığında, oyun durumu
	 * ana iş parçacığında değişir; bir dünyadaysa değişmez. Bitince done ana iş parçacığında çağrılır.
	 */
	void switchSession(String name, String uuid, String token, String xuid, boolean local, Runnable done);
}
