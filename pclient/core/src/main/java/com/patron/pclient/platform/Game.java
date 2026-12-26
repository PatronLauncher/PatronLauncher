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

	/** Klavye tuşu şu an basılı mı (çekirdeğin SDL kodu; sürüm katmanı kendi koduna çevirir). */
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

	/** Silinecek paketin dosyası açık tutuluyorsa kapatır (eski sürümler paket listesindeki dosyaları açık bırakır). */
	default void releaseResourcePack(String id) {}

	/**
	 * Oyun oturumunu launcher'dan gelen hesaba geçirir. Ağ gerektiren hazırlık çağıran iş parçacığında, oyun durumu
	 * ana iş parçacığında değişir; bir dünyadaysa değişmez. Bitince done ana iş parçacığında çağrılır.
	 */
	/** Oyundaki (Minecraft) hesabın adı ve UUID'si. */
	String playerName();

	java.util.UUID playerUuid();

	/** Dünyadaki karakterin UUID'si, sunucunun gördüğü haliyle (çevrimdışı sunucularda hesabınkinden farklıdır); dünyada değilken null. */
	java.util.UUID characterUuid();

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

	/** Sunucuya bağlanır (bağlantı ekranını açar; "İptal" parent ekranına döner). */
	void connect(String address, ScreenRef parent);

	/** Ametist çınlaması (mesaj bildirimi, menü açılışı). */
	void playChime(float pitch, float volume);

	/** Ekran kapanınca oyuna dönerken fareyi yeniden yakalar. */
	void grabMouse();

	/** Oyunun kendi çeviri anahtarı (ör. "menu.returnToGame") oyunun diliyle. */
	String translate(String key);

	boolean hasTranslation(String key);

	/** Eşya kimliğinden ("minecraft:oak_log") Gfx.item'a verilecek eşya; dünya yokken null. */
	Object itemStack(String id);

	/** "survival" | "creative" oyun modunun oyundaki uzun adı. */
	String gameModeName(String mode);

	/** "peaceful" | "easy" | "normal" | "hard" zorluğunun oyundaki adı. */
	String difficultyName(String difficulty);

	/** Tek oyunculu dünyalar (oyunun sıralamasıyla); arka planda okunur. */
	java.util.concurrent.CompletableFuture<java.util.List<WorldInfo>> worlds();

	/** Dünyayı açar; açılamazsa parent ekranına dönülür. */
	void openWorld(String id, ScreenRef parent);

	/** Dünyayı siler; olmazsa false. */
	boolean deleteWorld(String id);

	/** Yeni dünya oluşturup açar; ad kullanılamıyorsa false. "İptal"/hata parent'a döner. */
	boolean createWorld(NewWorld world, ScreenRef parent);

	/** Oyunun kayıtlı sunucuları (her çağrıda dosyadan okunmuş yeni liste). */
	ServerBook serverBook();

	/** Kaydedilmemiş yeni sunucu kaydı (önerilen sunucular, doğrudan bağlanma, ekleme formu). */
	ServerEntry newServer(String name, String address);

	/** Ekrana ait yeni ping'leyici. */
	Pinger newPinger();

	/** Sunucu kaydıyla bağlanır (kaynak paketi tercihleri kayıtla gider); "İptal" parent'a döner. */
	void join(ServerEntry server, ScreenRef parent);

	/** Yüklü modlar (oyunun mod yükleyicisinden). */
	java.util.List<ModInfo> mods();

	/** Modun simgesi (PNG); yoksa hata. */
	byte[] modIcon(String id) throws java.io.IOException;

	/** Ana menüdeki oyuncu modeli (her ekran kendi örneğini tutar). */
	PlayerModel playerModel();

	/** Oyunu kapatır. */
	void quit();

	/** Oyuncunun durumu; oyuncu yokken null. */
	PlayerView player();

	/** Dünyanın gün saati (Overworld, tik); dünya yokken -1. */
	long dayTime();

	/** Bu dünyanın nesnesi; boyut ya da dünya değişince başka bir nesne döner (süre sayaçları için). */
	Object levelToken();

	/** Tek oyunculu dünyanın adı; tek oyunculuda değilken null. */
	String singleplayerWorldName();

	/** Sunucudaki oyuncu sayısı; bağlantı yokken -1. */
	int onlinePlayers();

	/** Oyuncunun sunucudaki gecikmesi (ms); sunucuda değilken ya da tek oyunculuda -1. */
	int ping();

	/** Oyunun tuş ataması ("forward", "left", "back", "right", "attack", "use", "jump") basılı mı ve etiketi. */
	boolean keyDown(String key);

	String keyLabel(String key);

	/** Bir ekran açık mı (tuş kısayolları yalnızca oyundayken çalışır). */
	boolean screenOpen();

	/** Sohbete mesaj ya da komut ("/" ile) gönderir; bağlantı yoksa false. */
	boolean sendChat(String text);

	/** Koş tuşunu basılı tutar/bırakır. */
	void setSprintDown(boolean down);

	/** Oyunun "Eğilme: Aç/Kapat" ayarı. */
	boolean toggleCrouch();

	void setToggleCrouch(boolean on);

	/** Önizleme etkisi (ör. HUD düzenleyicide); oyunun diliyle adlandırılır. */
	EffectInfo effect(String id, int amplifier, int durationTicks);

	/** Eşya kimliğinden bilgi (önizleme); dünya yokken null. */
	ItemInfo item(String id);

	/** Yakındaki ateşlenmiş TNT'leri tikte toplar (range blok). */
	void trackTnt(double range);

	/** Toplanan TNT'lerin ekrandaki yeri ve kalan fitili: {x, y, fuseTicks}; ekran dışındakiler yok. */
	java.util.List<int[]> tntMarks(int screenWidth, int screenHeight);

	/** Oyunun "Sinematik Kamera" ayarı (yakınlaştırırken yumuşatma). */
	boolean smoothCamera();

	void setSmoothCamera(boolean on);

	/** Kamera görünümü: "first" | "back" | "front". */
	String cameraView();

	void setCameraView(String view);

	/** Kameranın dünyadaki konumu {x, y, z}; kamera hazır değilken null. */
	double[] cameraPos();

	/** Dünyadaki noktanın ekrandaki yeri {x, y}; kameranın arkasında ya da ekran dışındaysa null. */
	int[] project(double x, double y, double z, int screenWidth, int screenHeight);

	/** Araç çubuğunda (hotbar üstü) kısa mesaj. */
	void actionBar(String text);

	/** Hata ayıklama görüntüsünün ("entity_hitboxes" | "chunk_borders") durumu (sürüm katmanının nesnesi); yoksa null. */
	Object debugStatus(String entry);

	/** Görüntüyü hep açık yapar. */
	void forceDebug(String entry);

	void setDebugStatus(String entry, Object status);

	/** Yağmuru ve fırtınayı yalnızca bu ekranda kaldırır. */
	void clearWeather();

	/** Saldırı bekleme süresi (0..1; 1 hazır). */
	float attackStrength();

	/** Açık ekran sohbet ekranı mı. */
	boolean chatScreenOpen();

	/** Oyun kaynakları yüklüyor mu (yükleme ekranı açık). */
	boolean loading();

	/** Video ayarlarını oyunun ayarlarına yazar ve kaydeder (önerilen ayarlar). */
	void applyVideoSettings(VideoSettings settings);

	/** Hazır bekleyen oyunun gizli penceresini gösterir, öne getirir ve ses düzeylerini yeniler (oyun iş parçacığında). */
	void showWindow();

	/**
	 * Oyunun kaynaklarındaki dosya ("minecraft:textures/block/stone.png"), etkin kaynak paketleriyle; yoksa null. Yapıların
	 * önizlemesi blokları oyunun dokularıyla çizer.
	 */
	default byte[] resource(String path) { return null; }

	/** Kaynaklar (paketler) her yeniden yüklendiğinde değişen bir nesne; önizleme dokuları buna bakarak yenilenir. */
	default Object resources() { return null; }
}
