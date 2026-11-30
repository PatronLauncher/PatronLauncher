# Uyumsuz mod hatasının otomatik onarımı — tasarım

## Neden

Kullanıcı: "oyuncu öyle bir mod indirdiği zaman… Incompatible mods hatasıyla karşılacak. Oyuncu bu hatanın ne anlama
geldiğini anlamayabilir… bu hata yüzünden oyuncuyu kaybedebiliriz… oyuncuya bir uyarı pop-up'ı çıkartalım falan
otomatik düzeltelim o hatayı." Onaylanan öneri: launcher günlüğü okur, Fabric'in İngilizce penceresi yerine anlaşılır
bir pencere gösterir; **[Otomatik düzelt]** önce Fabric'in önerisini uygular (uyumlu sürüm / eksik kütüphane), olmazsa
sorunlu modu **kapatır** (silmez); oyun yeniden açılır.

## Bugünkü durum

- Oyun hata koduyla kapanınca yalnızca "Minecraft hata koduyla kapandı… patronlauncher-game.log" yazılır.
- Fabric hatayı günlüğe yazar ve kendi Swing penceresini açar. Gerçek örnekler (kullanıcının günlüklerinden):
  - `Fix: add [], remove [], replace [[sodium 0.9.3-beta.4+mc26.3] -> add:sodium 0.9- (...)]` + insan metni
    `Mod 'Sodium' (sodium) 0.9.3… is incompatible with version 1.11.7 or earlier of mod 'Iris' (iris)…`
  - Cosmetica ↔ Capes (`breaks capes @ [*]`).
  - Bozuk jar: `Error analyzing [C:\…\mods\malilib-fabric-1.21.11-0.27.1.jar]: java.util.zip.ZipException`.
- `-Dfabric.noGui=true` Fabric'in penceresini kapatır (Fabric Loader 0.20.1 `SystemProperties`).
- Mod sınıfları: PClient oyun klasöründe `PClient.jar` ve `PatronPerf-*.jar` (temel), `PatronMod-*` (oyun içi
  mağaza; depo `pclient/mods/<mc>/mods.lock.json`, `pclient_mods::toggle/install`), diğerleri elle atılmış. Launcher
  Fabric profillerinde `instances/<id>/mods` + `mods.lock.json` (`mods::toggle`), diğerleri elle atılmış.

## B maddesi (ayarların sürümler arası paylaşımı) — ölçüm sonucu, kod değişikliği yok

PClient'ın bütün sürümleri tek oyun klasörünü (`pclient/game`) kullanır: `options.txt` ve `config/pclient/*`
(HUD, profiller, modüller) ortaktır. Kopya klasörde ölçüldü: 26.3'ün yazdığı `options.txt` (version 5023) 1.21.11'de,
1.21.11'in yazdığı (4671, FOV 0,25) 26.3'te hatasız okundu; FOV, dil, görüş mesafesi, `onboardAccessibility:false`
korundu. Kullanıcının 58 oyun günlüğünde "Failed to load options" yok. Gözlenen "ilk açılış" ekranı geçmişte bir
kereye özgü bir durumdu; yeniden üretilemedi.

## Tasarım

### Algılama (Rust, `crash.rs`)

- Fabric/Quilt ile açılan oyun hata koduyla kapanınca oyun klasöründeki `patronlauncher-game.log` (yoksa
  `logs/latest.log`) okunur (son 2 MB).
- `parse(log) -> Option<Diagnosis>`:
  - **Uyumsuzluk:** `Incompatible mods found!` ya da `Mod resolution failed`. `Reason`/`Immediate reason`
    satırlarındaki `<TÜR> <id> <sürüm> {depends|breaks… <id> @` → ilgili mod kimlikleri; `Fix:` satırından `remove`
    ve `replace` kimlikleri ile `add:` (eksik bağımlılık) kimlikleri; `Mod 'Ad' (id)` satırlarından görünen adlar;
    `FormattedException` sonrası insan metni (ayrıntılar).
  - **Bozuk dosya:** `Error analyzing [<yol>]` → dosya adları.

### Düzeltme planı

Oyun klasöründeki jar'ların `fabric.mod.json` kimlikleri okunup dosyalara eşlenir ve sınıflanır (temel / mağaza /
elle). Plan, sırayla:
1. Bozuk dosya: mağaza modu → aynı projeyi yeniden kur; elle atılmış → kenara al.
2. Eksik bağımlılık (`add`): Modrinth'te o kimlikle proje varsa kur (mağazaya); yoksa onu isteyen kullanıcı modunu kapat.
3. `replace`/`remove` hedefleri kullanıcı moduysa: mağaza → daha yeni uyumlu sürüm varsa güncelle, yoksa kapat; elle →
   kenara al.
4. Hedefler yalnızca temel modsa ama ilgili kullanıcı modu varsa: en son kurulan ilgili kullanıcı modunu kapat.
5. İşlenecek kullanıcı modu yoksa (yalnızca temel modlar): otomatik düzeltme sunulmaz; pencere ayrıntıları gösterir.

"Kapatmak": mağaza modu manifestte `enabled=false` (ona bağlı etkin modlar da kapatılır); elle atılmış jar oyun
klasöründeki `patron-disabled-mods/` klasörüne taşınır. Temel modlara dokunulmaz.

### Arayüz

- Çekirdek `Snapshot.crash: Option<CrashReport>`. Hata satırı yerine pencere: "Oyun açılamadı: **Iris** modu,
  kurulu **Sodium** sürümüyle uyumsuz." Planın sade dökümü ("Sodium güncellenecek", "Cosmetica kapatılacak — Modlar
  listesinden yeniden açabilirsin"). Düğmeler: **Otomatik düzelt**, **Ayrıntılar** (Fabric metni), **Kapat**.
- Otomatik düzelt → planı uygular → aynı oyunu (PClient ya da profil) yeniden başlatır. Tekrar çökerse yeni tanıyla
  pencere yine gelir (döngü yok, her adım bir tıklama).
- Bütün Fabric/Quilt açılışlarına (hazır oyun dahil) `-Dfabric.noGui=true` eklenir.

## Kenar durumları

- Günlükte tanınan blok yoksa bugünkü hata satırı kalır.
- Oyun açıkken ya da başka iş sürerken düzeltme başlatılmaz.
- İnternet yoksa güncelleme/kurulum adımı başarısız olur → o mod kapatılır.
- Mağaza modu kapatılırken ona bağlı etkin modlar da kapatılır; özet bunu söyler.

## Benim kararlarım

- Her düzeltme tek tıklamayla bir adım; otomatik döngü yok.
- Temel modlar (PClient, performans paketi) asla kapatılmaz/silinmez.
- Kenara alınan elle atılmış modlar silinmez; klasör adı özet penceresinde yazar.
- B maddesi için kod yazılmadı (ölçüm sorun göstermedi).
