# Onarım sistemi ve kaldırma ekranı — tasarım

## Neden

Kullanıcı: "oyuncu önemli bir dosyayı falan silerse… bunu otomatik olarak algılayacak… düzeltecek bir onarım sistemi…
oyuncu uygulamayı silmek isterse… güzel bir feedback ekranı… PatronLauncher sitesinin admin paneline düşsün… istemiyorsa
direkt kaldırsın uygulamayı ve PatronLauncher'a ait bütün dosyalar silinsin." Onay (2026-11-30): "kesinlikle kişisel
bilgi gönderilmesin… sen takıl kafana göre… Önerdiğin şekilde ilerleyelim." Site yayını da önceden onaylandı.

## 1) Onarım

Bugün: oyun dosyaları her açılışta özetle denetlenir (doğrulama önbelleği `verified`), eksikler yeniden iner; bozuk
`settings.json` yedekten okunur; mod çökmeleri `crash.rs` ile düzeltilir.

**Ayarlar → Genel → "Onar"** (`Action::Repair`, iş, ilerleme durum satırında):
1. Doğrulama önbelleği temizlenir (bir sonraki denetim her dosyanın özetini yeniden hesaplar).
2. PClient: `pclient::prepare` + seçili sürümün bütün dosyaları kurulum yolu (`game::install`) ile doğrulanır; bozuk/eksik
   olanlar yeniden iner. PClient jar'ı ve performans paketi yeniden yazılır.
3. Seçili launcher profili (varsa) aynı şekilde doğrulanır.
4. Java: gereken sürüm `java_status` ile denenir; eksik/bozuksa launcher'ın Java kurulumu çalışır.
5. Launcher kayıtları: `appearance.json` okunamıyorsa varsayılana sıfırlanır (bozuk dosya `.corrupt-<zaman>` olarak saklanır).
Dünyalara, ayarlara (`options.txt`, `config/`), hesaplara ve modlara dokunulmaz. Sonuç satırları pencerede gösterilir.

**Otomatik öneri:** oyun tanınmayan bir sebeple açılamazsa (mod çökmesi değilse) PClient'ın hata penceresinde ve
launcher'ın durum satırında "Onar" düğmesi çıkar.

## 2) Kaldırma ekranı (launcher)

- NSIS kaldırıcısı (`installerHooks`, `NSIS_HOOK_PREUNINSTALL`): güncelleme (`/UPDATE`) ya da sessiz kaldırma değilse
  `PatronLauncher.exe --uninstall-feedback` çalıştırılır ve beklenir.
- Bu kipte launcher yalnızca küçük bir pencere açar (çekirdek, köprü, hesap, Discord başlatılmaz):
  - "Neden ayrılıyorsun?" seçenekleri: yavaş · hata aldım/oyun açılmadı · başka launcher kullanacağım · ihtiyacım
    kalmadı · diğer; isteğe bağlı not (500 karakter).
  - **"Bütün verilerimi sil"** kutusu (işaretsiz gelir): veri klasörü (seçilmiş özel klasör dahil), varsayılan klasördeki
    işaretçi, Windows kimlik kasasındaki PatronLauncher kayıtları (Microsoft oturumları, CurseForge anahtarı, PatronLauncher
    hesabı).
  - Düğmeler: "Gönder ve kaldır", "Göndermeden kaldır". Pencereyi kapatmak = göndermeden devam.
- Çıkış kodu 10 = veriler silindi → kaldırıcı Tauri'nin uygulama verisi silme seçeneğini de işaretler (WebView önbelleği).
- **Ayarlar → Genel → "PatronLauncher'ı kaldır"**: onay sonrası Windows kaldırıcısını (`uninstall.exe`) başlatır ve
  launcher'ı kapatır; geri bildirim ekranı kaldırıcıdan gelir.

## 3) Site

- `POST /api/feedback/uninstall` (oturum gerektirmez): gövde `{reason, note, version, language}`; `reason` sabit
  listeden, not 500 karakter, sürüm/dil biçim denetimli. IP saklanmaz; kötüye kullanıma karşı IP özetiyle saatte 5 istek
  (özet yalnızca sınırlama tablosunda, 24 saat sonra silinir).
- D1 `ACCOUNTS` göçü `0013_uninstall_feedback.sql`: `uninstall_feedback(id, reason, note, version, language, createdAt)`,
  `feedback_rate(hash, at)`.
- Admin paneli: `/admin/feedback` ("Kaldırma geri bildirimleri"): sebep dağılımı (son 30 gün / tümü) ve not listesi
  (sayfalı). Yalnızca admin rolü.
- Yayın: göç uzaktan uygulanır, `npm run deploy`.

## Kişisel bilgi

Launcher yalnızca sebep, not, launcher sürümü ve arayüz dilini gönderir. Hesap adı, e-posta, makine kimliği, IP
saklanmaz. Not kutusunun altında "Kişisel bilgi yazma" uyarısı.

## Benim kararlarım

- Veri silme kutusu işaretsiz gelir (dünyalar geri gelmez).
- Geri bildirim gönderilemezse (internet yok) kaldırma yine sürer, bekletmez (5 sn zaman aşımı).
- Onarım Java'yı yalnızca çalışmıyorsa yeniden kurar.
- Admin sayfası yalnızca admin rolüne açık (destek ekibine değil).
