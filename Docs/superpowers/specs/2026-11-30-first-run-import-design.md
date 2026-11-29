# İlk açılış kurulumu ve başka launcher'dan içe aktarma — tasarım

## Neden

Kullanıcı: "oyuncu direkt eski .minecraft dosyalarını yeni #PatronLauncher dosyasına aktarmak isteyebilir ya da başka
bir klasör yolu seçmek isteyebilir… oyuncular eğer önceden başka bir client/launcher kullanıyorsa eski özelliklerini
direkt aktarmayı sağlayan… bir ekran bence lazım." Referans: OneClient'ın kurulum sihirbazı (Şartlar → "Where should
OneClient live?" → "Bring over your Minecraft files": dünyalar, ayarlar, ekran görüntüleri, sunucular kopyalanır;
modlar/kaynak paketleri/shader'lar geride kalır).

Amaç oyuncuyu elde tutmak: başka launcher'dan gelen oyuncu dünyalarını, sunucularını ve tuşlarını ilk dakikada bulur.

## Bugünkü durum

- İlk açılışta yalnızca dil kartı var (`appearance.tsx`, `prefs.language === null` iken).
- Veri klasörü sabit: `%APPDATA%\#PatronLauncher` (ya da geliştirme ortam değişkenleri). Seçilemiyor.
- Launcher `.minecraft`'a hiç yazmıyor; çakışma riski yok. İçe aktarma kodu yok.
- Kullanıcının makinesinde `.minecraft`'ı resmi launcher, TLauncher, SKLauncher ve Lunar paylaşıyor: 10 dünya (381 MB),
  `servers.dat`, `options.txt`, ekran görüntüleri (134 MB), kaynak paketleri (951 MB).

## Hedefler

1. İlk açılış sihirbazı: **Dil → Veri klasörü → İçe aktar**. Üstte adım çubuğu, Geri/Devam düğmeleri.
2. İçe aktarma hem **PClient'a** hem **yeni bir launcher profiline** yapılabilir (iki kutu, ikisi de işaretli gelir).
3. Mevcut kullanıcılar için aynı içe aktarma ekranı **Ayarlar → Genel → "Başka launcher'dan içe aktar"** ile açılır.

Hedef dışı: veri klasörünü sonradan taşımak (sonraya); modları ya da hesapları içe aktarmak; Prism/CurseForge/Modrinth
App için ayrı tanıma kodu (elle klasör seçimi bunları kapsar).

Anti-hedef: kaynak klasörde herhangi bir değişiklik; yarım kopyalanmış dünya; PClient'ın önerilen ayarlarının
kaybolması; mevcut kullanıcı verisinin üzerine yazılması.

## Yaklaşım

- **Seçilen:** kopyalama (kaynağa salt okunur), hedef başına ayrı kopya. Bedeli disk: dünyalar iki hedefe iki kez yazılır.
- Elenen: sabit bağlantı/junction ile tek kopya — iki farklı Minecraft sürümü aynı dünyaya yazar, bozulma riski.
- Elenen: taşıma — kaynak launcher'ı bozar.

## Tasarım

### Sihirbaz (arayüz)

- `prefs.language === null` ya da `prefs.setup_pending === true` iken gösterilir. Mevcut kullanıcıda (dil seçili,
  alan yok) hiç görünmez.
- **Adım 1 — Dil:** bugünkü dil ızgarası. Devam → dil kaydedilir, `setup_pending: true`.
- **Adım 2 — Veri klasörü:** "Varsayılan" kartı (yol gösterilir) ve "Başka klasör seç" düğmesi. Yalnızca taze kurulumda
  (hesap yok, özel profil yok) gösterilir; değilse atlanır. Başka klasör seçilirse launcher yeniden başlar ve sihirbaz
  3. adımdan devam eder.
- **Adım 3 — İçe aktar:** bulunan kaynak kartı ("Minecraft · .minecraft — 10 dünya, 12 sunucu, ayarlar, 54 ekran
  görüntüsü"), "Başka klasör seç", "Aktarma". Seçenekler: hedef kutuları (PClient, Yeni profil · sürüm), "Kaynak
  paketleri ve shader'lar (950 MB)" kutusu (işaretsiz gelir). Toplam boyut ve boş disk alanı gösterilir.
  Kaynak bulunduysa "Kopyala" seçili gelir (*benim kararım*: kaynak değişmediği için zararsız; özelliğin amacı bu).
- Kopyalama sırasında ilerleme (öğe ve MB) ve İptal; bitince özet ("8 dünya, 12 sunucu, ayarlar aktarıldı; 2 dünya
  zaten vardı, adı değiştirildi"). Bitir → `setup_pending: false`.
- Ayarlar'daki düğme aynı içe aktarma bileşenini modal olarak açar.

### Veri klasörü seçimi (Rust)

- Konum işaretçisi: varsayılan kökte `data-location.json` (`{"path": "<mutlak yol>"}`). `data_root()` sırası:
  ortam değişkenleri → işaretçi → varsayılan. İşaretçideki klasör yoksa yine o yol döner; açılış hatası mevcut
  "yüklenemedi" akışıyla gösterilir (sessizce boş veriyle açılmaz).
- Eski veri taşıma (`migration::ensure_for_root`) yalnızca varsayılan kökte çalışır.
- Seçilen klasör doğrulaması: mutlak yol; Windows ve Program Files altında değil; `.minecraft` içinde değil;
  yazılabilir (deneme dosyası). Boşsa ya da zaten bir PatronLauncher veri klasörüyse (`settings.json` var) olduğu gibi
  kullanılır; doluysa içine `PatronLauncher` alt klasörü açılır (o da boş/yok olmalı). Varsayılan kökün kendisi
  seçilirse işaretçi silinir.
- Geçiş: yeni köke `appearance.json` (dil + `setup_pending: true`) ve varsa `settings.json`/`.bak` kopyalanır,
  işaretçi atomik yazılır, uygulama yeniden başlar (`AppHandle::restart`). Varsayılan kökteki diğer dosyalara
  dokunulmaz.
- Klasör seçme penceresi: `tauri-plugin-dialog` (Rust tarafından, `blocking_pick_folder`).

### İçe aktarma (Rust, `import.rs`)

- **Kaynak bulma:** `%APPDATA%\.minecraft`. Elle seçilen klasörde `saves/`, `options.txt` ya da `servers.dat` yoksa
  `.minecraft` ve `minecraft` alt klasörlerine bakılır (Prism/MultiMC örnekleri); hiçbiri yoksa "Minecraft klasörü
  değil" hatası.
- **Tarama:** dünyalar (`saves/*/level.dat` olan klasörler, boyutlarıyla), sunucu sayısı, `options.txt` var mı, ekran
  görüntüsü sayısı/boyutu, kaynak paketi ve shader boyutu, son oynanan sürüm. Bağlantılar/junction'lar izlenmez.
- **Son oynanan sürüm:** `launcher_profiles.json`'da `lastUsed` en yeni profilin `lastVersionId`'si;
  `latest-release`/`latest-snapshot` → sürüm listesindeki en yeni kararlı sürüm; özel adlar (ör.
  `fabric-loader-0.16.10-1.21.4`) → içinde geçen en uzun bilinen sürüm kimliği; bulunamazsa en yeni kararlı sürüm.
- **Kopyalananlar:** dünyalar (`session.lock` hariç), ekran görüntüleri, sunucu listesi, ayarlar; isteğe bağlı kaynak
  paketleri ve shader'lar. **Asla:** modlar, hesap dosyaları, `config/`.
- **Hedef — yeni profil:** sihirbaz profili oluşturur (vanilla, adı "Minecraft (içe aktarıldı)", sürüm yukarıdaki),
  `options.txt` ve `servers.dat` olduğu gibi kopyalanır.
- **Hedef — PClient:** dünyalar/ekran görüntüleri/paketler `pclient/game` altına. Sunucular mevcut listeyle birleşir
  (aynı adres iki kez eklenmez; `host` küçük harfe, `:25565` atılarak karşılaştırılır). Ayarlar doğrudan
  `options.txt`'ye yazılmaz: süzülmüş satırlar `pclient/game/patron-import-options.txt` dosyasına yazılır, PClient bir
  sonraki açılışta birleştirir (aşağıda). Süzgeç (önek): `key_`, `mouseSensitivity`, `mouseWheelSensitivity`,
  `invertYMouse`, `rawMouseInput`, `discrete_mouse_scroll`, `fov`, `fovEffectScale`, `soundCategory_`, `lang`,
  `autoJump`, `toggleCrouch`, `toggleSprint`, `chatScale`, `chatWidth`, `chatOpacity`, `chatLineSpacing`, `guiScale`,
  ve kaynağın `version` satırı. Görüntü/performans ayarları PClient'ın önerdiği değerlerde kalır.
  İçe aktarmadan sonra bekleyen hazır oyun kapatılır (eski listeyle devralınmasın).
- **Ad çakışması:** aynı adlı dünya/paket klasörü varsa "Ad (içe aktarıldı)", sonra "Ad (içe aktarıldı 2)"…; aynı adlı
  ve aynı boyutlu dosya atlanır, farklıysa "ad (2).png".
- **Güvenlik:** her dünya önce hedefteki gizli bir hazırlık klasörüne kopyalanır, bitince tek adımda yeniden
  adlandırılır; hata/iptalde hazırlık klasörü silinir. Kaynak dosyalar yalnızca okunur. Başlamadan boş disk alanı
  kontrol edilir (gereken × hedef sayısı + 500 MB pay). Oyun açıkken ya da başka iş sürerken başlatılmaz.
- **İptal:** dosyalar arasında ve büyük dosyalarda 8 MB'de bir kontrol edilir; tamamlanmış öğeler kalır.
- **Sunucu dosyası (NBT):** sıkıştırılmamış NBT; küçük bir okuyucu/yazıcı (`nbt.rs`) tüm etiket türlerini gidiş-dönüş
  korur. Okunamayan dosya içe aktarmayı durdurmaz; özette "sunucu listesi okunamadı" yazar.

### PClient (Java)

- Ön yüklemede, `RecommendedSettings.markFreshOptions` **sonrasında**, `ImportedOptions.merge(gameDir)`:
  `patron-import-options.txt` varsa satırları `options.txt`'ye birleştirir (aynı anahtar değişir, yenisi eklenir;
  `version` satırı yalnızca `options.txt` yoksa yazılır), sonra dosyayı siler. Böylece taze kurulumda önerilen video
  ayarları yine uygulanır, içe aktarılan tuşlar/ses/FOV korunur. İki sürüm katmanının ön yükleme girişi çağırır.

## Kenar durumları

- Kaynakta dünya/sunucu yok: kart "aktarılacak bir şey yok" der, Kopyala devre dışı.
- Disk yetersiz: başlatılmaz, eksik miktar yazılır.
- Sürüm listesi yüklenmemişse "Yeni profil" kutusu devre dışı ("sürüm listesi yüklenemedi").
- Daha yeni sürümde oynanmış dünya: Minecraft'ın kendi uyarısı yeterli; ayrıca bir şey yapılmaz.
- Taşınan veri klasörü sürücüsü takılı değil: launcher mevcut yükleme hatasını gösterir.
- Kaldırıcı (4. iş) işaretçiyi bilmelidir — orada ele alınacak.

## Benim kararlarım

- Veri klasörü yalnızca ilk kurulumda seçilir; sonradan taşıma ertelendi.
- "Kopyala" kaynak bulunduğunda seçili gelir; paketler kutusu işaretsiz gelir.
- Yeni profil vanilla açılır (modlar aktarılmadığı için yükleyici gerekmez).
- Kopyalama ilerlemesi mevcut durum satırı/etkinlik akışıyla bildirilir.
