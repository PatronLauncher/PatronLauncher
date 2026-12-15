// Çekirdek durum mesajlarını Türkçe üretir. Burada bilinen kalıplar eşleştirilip seçili dile
// çevrilir; tanınmayan mesaj (ör. ham hata metni) olduğu gibi gösterilir.
import { msg, t } from "./i18n";

// Sıra önemlidir: daha özel kalıp, onu kapsayan genel kalıptan önce gelir.
const templates = [
  // Onarım
  msg("Onarım başladı…"),
  msg("Onarım tamamlandı."),
  msg("Arkada takılı kalan oyun kapatıldı."),
  msg("Bozuk ya da eksik oyun dosyası bulunmadı; dosyalar zaten sağlamdı."),
  msg("{count} bozuk ya da eksik oyun dosyası yeniden indirildi."),
  msg("PClient hazırlanamadı: PClient hâlâ açık. Oyunu kapatıp yeniden dene."),
  msg("Görünüm ayarları bozuktu; varsayılanlara döndürüldü."),
  msg("PClient {mc} dosyaları denetlendi ve onarıldı."),
  msg("PClient {mc} onarılamadı: {error}"),
  msg("{name} profilinin dosyaları denetlendi ve onarıldı."),
  msg("{name} profili onarılamadı: {error}"),
  msg("Dünyalara, oyun ayarlarına, hesaplara ve modlara dokunulmadı."),
  // Mod çökmesi düzeltmeleri (özel kalıp genelden önce)
  msg("{name} ve ona bağlı {count} mod kapatıldı."),
  msg("{name} kenara alındı ({folder} klasörü)."),
  msg("{name} uyumlu sürüme güncellendi."),
  msg("{name} yeniden indirilemedi: {error}"),
  msg("{name} yeniden indirildi."),
  msg("Eksik {name} kuruldu."),
  msg("{name} düzeltilemedi: {error}"),
  msg("{name} zaten kenarda."),
  msg("{name} kapatıldı."),
  msg("Mod sorunu düzeltiliyor…"),
  msg("Mod sorunu düzeltildi. Oyunu yeniden başlatabilirsin."),
  msg("Düzeltilecek bir oyun hatası yok."),
  // İçe aktarma (özel kalıp genelden önce)
  msg("İçe aktarılıyor: ekran görüntüleri ({count}) · {done}/{total} MB"),
  msg("İçe aktarılıyor: {what} · {done}/{total} MB"),
  msg("İçe aktarma başladı…"),
  msg("İçe aktarma tamamlandı: {worlds} dünya, {servers} sunucu, {shots} ekran görüntüsü."),
  msg("İçe aktarma iptal edildi; tamamlanan öğeler korundu."),
  msg("Diskte yeterli yer yok: {mb} MB daha gerekiyor."),
  msg("İçe aktarılacak bir hedef seç."),
  msg("İçe aktarılacak bir hedef seçilmedi."),
  msg("Bu klasörde Minecraft dosyaları bulunamadı (saves, options.txt ya da servers.dat)."),
  msg("Kaynak klasör bulunamadı."),
  msg("Başka bir işlem veya oyun çalışıyor."),
  msg("Önce oyunu kapat ve devam eden işlemin bitmesini bekle."),
  msg("Klasör yolu geçersiz."),
  msg("Bu klasör kullanılamaz (sistem ya da Minecraft klasörü). Başka bir klasör seç."),
  msg("Seçilen klasör dolu. Boş bir klasör seç."),
  msg("Bu klasöre yazılamıyor. Başka bir klasör seç."),
  msg("Hesap ya da profil eklendikten sonra veri klasörü buradan değiştirilemez."),
  msg("Ayarlar kaydedildi."),
  msg("Bu yerel hesap zaten var."),
  msg("Yerel hesap eklendi."),
  msg("Microsoft hesabı eklendi."),
  msg("Microsoft giriş sayfası açılıyor…"),
  msg("Microsoft giriş sayfası tarayıcıda açıldı. Girişi orada tamamla."),
  msg("Microsoft girişi bu derlemede henüz etkin değil: PatronLauncher uygulama kimliği eksik."),
  msg("Minecraft hesabı doğrulanıyor…"),
  msg("Giriş iptal edildi."),
  msg("Oturum hazırlanıyor…"),
  msg("Oturum kaldırılamadı: {error}"),
  msg("Oyun hazırlanıyor… İlk indirme biraz zaman alabilir."),
  msg("Kütüphaneler: {done} / {total}"),
  msg("Oyun kaynakları: {done} / {total}"),
  msg("Modlar: {done} / {total}"),
  msg("Profil ayarları yedeklendi."),
  msg("Profil ayarları yedeklendi. Son 10 farklı ayar yedeği saklanır."),
  msg("Minecraft başlatılıyor…"),
  msg("Minecraft çalışıyor · işlem {pid}"),
  msg("Minecraft açıldı. İyi oyunlar!"),
  msg("Oyun kapandı. Yeniden oynamaya hazır."),
  msg("İptal isteniyor; devam eden indirme tamamlanınca duracak."),
  msg("Java arşivi doğrulandı; kurulum hazırlanıyor…"),
  msg("Java {major} zaten PatronLauncher içinde kurulu."),
  msg("Java {major} indiriliyor: {done} / {total} dosya"),
  msg("Java {major}, Minecraft'ın resmî Java paketinden (Mojang) indiriliyor…"),
  msg("Java {major}, Eclipse Temurin resmî kaynağından indiriliyor…"),
  msg("Java {major} hazır: {path}. Oyuna Gir ile devam edebilirsiniz."),
  msg("Bu Minecraft sürümü Java {major} gerektiriyor ve bilgisayarında bulunamadı."),
  msg("Mod işlemi başlatıldı…"),
  msg("Mod indiriliyor: {name}"),
  msg("CurseForge'dan indiriliyor: {name}"),
  msg("OptiFine istemciye uygulanıyor…"),
  msg("PClient {version} kuruldu. Oyuna Gir ile hemen başlayabilirsin."),
  msg("Profil dosyaları indirildi ve doğrulandı."),
  msg("Profil dosyaları kopyalanıyor…"),
  msg("Profil indiriliyor ve doğrulanıyor…"),
  msg("Profil ve yükleyici hazırlanıyor…"),
  msg("Profil yeniden adlandırıldı."),
  msg("Profil yükleyicisi güncellendi."),
  msg("Sürüm listesi ve profil klasörleri hazır. Seçimleriniz korundu."),
  msg("Sürüm listesi yenileniyor…"),
  msg("Sürüm ortak depoya indiriliyor…"),
  msg("Önce bir hesap ekleyip seçin."),
  msg("Önce bir hesap ve oyun profili oluşturup seçin."),
  msg("Önce bir sürüm seçin."),
  msg("Önce bir Minecraft sürümü seçin."),
  msg("Bir sürüm seçin."),
  msg("Bir oyun profili seçin."),
  msg("Kaydedilemedi: {error}"),
  msg("Klasör açılamadı: {error}"),
  msg("Klasör açıldı: {path}"),
  msg("{name} hazırlanıyor: adım {step} / {total}"),
  msg("{name} kütüphaneleri: {done} / {total}"),
  msg("{name} kütüphaneleri indiriliyor…"),
  msg("{name} kurulum programı indiriliyor…"),
  msg("{name} hazırlanıyor…"),
  msg("{name} indiriliyor…"),
];

const patterns = templates.map((template) => {
  const names: string[] = [];
  const source = template
    .replace(/[.*+?^$()|[\]\\]/g, "\\$&")
    .replace(/\{(\w+)\}/g, (_, name: string) => {
      names.push(name);
      return "(.+?)";
    });
  return { template, names, regex: new RegExp(`^${source}$`, "s") };
});

/** Çekirdekten gelen durum satırını seçili dilde döndürür. */
export function statusText(status: string | undefined | null): string {
  if (!status) return "";
  for (const { template, names, regex } of patterns) {
    const match = regex.exec(status);
    if (match) return t(template, Object.fromEntries(names.map((name, i) => [name, match[i + 1]])));
  }
  return status;
}
