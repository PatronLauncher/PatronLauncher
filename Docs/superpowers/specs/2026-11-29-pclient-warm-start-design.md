# PClient hazır bekleyen oyun (warm start) — tasarım

## Neden

Kullanıcı: "Hız elimizdeki en büyük koz… 30-40 saniyeyi 5-10 saniyeye çekemez miyiz?"

Ölçüm (i5-10400F, NVMe, Java 21, 1.21.11, ana menüye kadar; launcher'ın komutuyla kopya oyun klasöründe):

| Kurulum | Süre |
|---|---|
| Fabric + PClient | ~13,5 sn |
| + performans paketi | ~16 sn |
| + kullanıcının 11 modu | ~24 sn |

Soğuk açılışın tabanı Minecraft + Fabric'in kendisi (~13 sn): sınıf yükleme, mixin dönüşümü, kayıtlar, kaynaklar.
PClient'ın kendi payı 20-40 ms. Java CDS arşivi (Knot sınıflarını kapsamıyor, dinamik dökümde 4 dk takıldı) ve
ModernFix (1.21.11/26.3 Fabric sürümü yok) elendi. Tek ucuz kazanç `-Xms = -Xmx` (~0,5-1 sn, yapıldı: 40bc537).
5-10 sn hedefi soğuk açılışla mümkün değil; tek yol oyunu önceden açık tutmak.

## Hedef

"Oyna"ya basınca PClient ana menüsü **~1-2 sn** içinde görünür.

Hedef dışı: dünyaya giriş süresi, vanilla/diğer profil açılışları, soğuk açılışı ayrıca kısaltmak.
Anti-hedef: kullanıcının fark etmeden RAM/CPU/ses/GPU tüketen gizli bir süreç; yanlış hesapla açılan oyun.

## Yaklaşım (seçilen: A)

- **A. Gizli pencereyle önceden başlatma (seçildi).** Launcher PClient'ı gizli pencereyle başlatır; oyun ana menüye
  kadar yüklenip bekler. "Oyna" → stdin'e `SHOW` → pencere görünür. Tamamen bizim kodumuz; her sürümde çalışır.
- B. CRaC / süreç anlık görüntüsü — yalnız Linux; Windows'ta yok.
- C. Sadece soğuk açılış iyileştirmeleri — taban ~12 sn, hedefe ulaşmıyor.

## Tasarım

### Launcher (Rust)

- **Ne zaman hazırlanır:** launcher açıldıktan ~5 sn sonra ve oyun kapandıktan sonra, şu koşulların hepsi tutarsa:
  ayar açık, seçili hesap var, PClient kurulu ve son oynanan PClient sürümü belli, boşta bekleyen başka iş yok.
- **Ayar:** "Oyunu önceden hazırla" (Ayarlar → Performans). *Benim kararım:* RAM ≥ 12 GB ise varsayılan açık,
  altında kapalı; açıklamada "launcher açıkken ~1,5-2,5 GB RAM kullanır" yazar.
- **Başlatma:** `game::run` ile aynı komut + `-Dpclient.warm=true`; stdin borulanır. Bu süreç "oyun çalışıyor"
  sayılmaz (Discord etkinliği, "oyun açık" durumu, launcher küçültme yok) — `SHOW` gidene kadar.
- **Oyna:** hazır süreç `WARM_READY` yazdıysa stdin'e `SHOW\n` (sunucuya katılmada `SHOW server <host:port>`,
  hızlı yeniden başlatmadan dönüşte `SHOW world <ad>`). Bundan sonra normal oyun gibi izlenir. Hazır süreç henüz
  yükleniyorsa `SHOW` yine gönderilir; PClient menüye gelince pencereyi açar (soğuk açılıştan yine hızlı).
- **Geçersiz kılma (süreç kapatılıp gerekirse yeniden hazırlanır):** hesap değişti; PClient sürümü/Minecraft
  sürümü değişti; mod ya da performans paketi değişti (`pclient::prepare` senkron farkı); bellek/Java ayarı değişti;
  süreç 8 saatten eski (*benim kararım:* erişim belirteci tazeliği); launcher kapanıyor; ayar kapatıldı.
- **Kapatma:** stdin'e `QUIT\n`; 5 sn içinde çıkmazsa süreç sonlandırılır.
- Hazırlık hata verirse sessizce vazgeçilir ve "Oyna" soğuk açılışla çalışır (bugünkü davranış).

### PClient (Java, her iki katman: 26.3 ve 1.21.11)

- `pclient.warm=true` iken pencere **gizli oluşturulur** (GLFW_VISIBLE=false, pencere oluşturma mixin'i).
- Gizliyken: ses kapalı (ana ses 0, gösterilince eski değer), kare hızı ~5 FPS'e kısılır, ana menü müziği başlamaz.
- Ana menüye gelince stdout'a `WARM_READY` yazar (mevcut `PCLIENT_READY` yalnızca gösterilince yazılır; launcher
  "oyun açılıyor" bildirimini buna göre kapatır).
- Stdin dinleyici iş parçacığı: `SHOW [world <ad> | server <adres>]` → pencereyi göster + odakla, ses geri,
  hedef varsa `openWorld` / `connect`; `QUIT` → `game.quit()`.

### Hata ve kenar durumları

- Kullanıcı hazırlanırken başka hesap seçer → süreç kapatılır, yenisi hazırlanır.
- Hazır süreç kendiliğinden çökerse → kayıt edilir, bir sonraki "Oyna" soğuk açılır; ardışık 2 çökmede o oturumda
  yeniden denenmez.
- Hazır sürecin penceresi `SHOW` gelene kadar görev çubuğunda görünmez.

## Builder'a kalanlar

Mixin noktaları (Window oluşturma, ses, kare sınırı) sürüm katmanında seçilir; stdin protokolü satır tabanlı
UTF-8. Ölçüm betiği hazır açılışı da ölçecek şekilde genişletilir: "SHOW → ilk kare" ≤ 2 sn.
