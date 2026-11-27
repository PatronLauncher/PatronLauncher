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
	/** Oyundaki (Minecraft) hesabın adı ve UUID'si. */
	String playerName();

	java.util.UUID playerUuid();

	/** Metin kutusu odağı değişti: bazı sürümler (26.x/SDL) karakter girişini açıkça açıp kapatmayı ister. */
	void textInput(boolean on);

	void switchSession(String name, String uuid, String token, String xuid, boolean local, Runnable done);

	/** Şu anki dünyanın anahtarı ("sp:<klasör>" ya da "mp:<adres>"); dünyada değilken null. */
	String worldKey();

	/** Şu anki boyutun kimliği, ör. "minecraft:overworld"; dünyada değilken "". */
	String dimension();

	/** Oyuncunun konumu {x, y, z}; oyuncu yokken null. */
	double[] playerPos();

	/** Oyuncunun bulunduğu blok {x, y, z}; oyuncu yokken null. */
	int[] playerBlockPos();

	/** Sunucu adresi biçimce geçerli mi (ör. "play.example.net", "1.2.3.4:25566"). */
	boolean isValidAddress(String address);

	/** Bağlı olunan sunucunun adresi; sunucuda değilken (ya da tek oyunculuda) null. */
	String currentServer();

	/** Dünyadan/sunucudan çıkar (tek oyunculu dünya kaydedilir). */
	void disconnect();

	/** Sunucuya bağlanır (bağlantı ekranını açar). */
	void connect(String address);

	/** Arkadaş mesajı bildirim sesi. */
	void playMessageSound();

	/** Ekran kapanınca oyuna dönerken fareyi yeniden yakalar. */
	void grabMouse();
}
