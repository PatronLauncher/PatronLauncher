//! Arka planda çalışma: Windows açılışında sessizce başlama ve kapatınca sistem tepsisinde kalma. Böylece
//! hazır bekleyen oyun her zaman hazır olur ve "Oyna" ~1 saniyede açılır. Varsayılan, hazır oyunla aynı kural:
//! 12 GB ve üstü bellekte açık.
use std::path::Path;

/// Windows açılışında launcher'ı pencere açmadan başlatan argüman.
pub const ARG: &str = "--background";

/// Kayıtlı seçim yoksa bilgisayarın belleğine göre.
pub fn effective(choice: Option<bool>, total_mb: Option<u64>) -> bool {
    choice.unwrap_or_else(|| crate::model::warm_default(total_mb))
}

/// Başlangıç kaydının değeri: tırnaklı yol ve arka plan argümanı.
pub fn run_value(exe: &Path) -> String {
    format!("\"{}\" {ARG}", exe.display())
}

/// Görünüm ayarlarındaki seçime göre arka planda çalışma açık mı.
pub fn enabled(root: &Path) -> bool {
    effective(crate::appearance::Preferences::load(root).background, crate::storage::memory().map(|m| m.total_mb))
}

fn reg(args: &[&str]) -> bool {
    use std::os::windows::process::CommandExt;
    std::process::Command::new("reg")
        .args(args)
        .creation_flags(0x0800_0000)
        .output()
        .is_ok_and(|o| o.status.success())
}

/// Windows başlangıç kaydını seçimle eşitler. Yalnızca kurulu launcher için (kaldırıcının yanında); geliştirme
/// kopyaları başlangıca eklenmez.
pub fn sync_autostart(root: &Path) {
    const KEY: &str = r"HKCU\Software\Microsoft\Windows\CurrentVersion\Run";
    const NAME: &str = "PatronLauncher";
    let Ok(exe) = std::env::current_exe() else { return };
    if !exe.parent().is_some_and(|dir| dir.join("uninstall.exe").is_file()) {
        return;
    }
    if enabled(root) {
        let value = run_value(&exe);
        reg(&["add", KEY, "/v", NAME, "/t", "REG_SZ", "/d", &value, "/f"]);
    } else {
        reg(&["delete", KEY, "/v", NAME, "/f"]);
    }
}

/// Sistem tepsisindeki menü ve "arka planda çalışıyor" bildirimi.
pub struct TrayText {
    pub open: &'static str,
    pub quit: &'static str,
    pub running: &'static str,
    pub hint: &'static str,
}

/// Launcher'da seçili dilde (Windows'un dilinde değil); seçilmemişse İngilizce.
pub fn tray_text(language: Option<&str>) -> TrayText {
    match language.unwrap_or("en") {
        "tr" => TrayText {
            open: "PatronLauncher'ı aç",
            quit: "Tamamen kapat",
            running: "PatronLauncher arka planda çalışıyor",
            hint: "Oyun hazır bekliyor. Tamamen kapatmak için saatin yanındaki simgeye sağ tıkla.",
        },
        "de" => TrayText {
            open: "PatronLauncher öffnen",
            quit: "Beenden",
            running: "PatronLauncher läuft im Hintergrund",
            hint: "Dein Spiel bleibt bereit. Zum vollständigen Beenden klicke mit der rechten Maustaste auf das Symbol neben der Uhr.",
        },
        "es" => TrayText {
            open: "Abrir PatronLauncher",
            quit: "Salir",
            running: "PatronLauncher se está ejecutando en segundo plano",
            hint: "Tu juego sigue listo. Para salir por completo, haz clic derecho en el icono junto al reloj.",
        },
        "pt" => TrayText {
            open: "Abrir PatronLauncher",
            quit: "Sair",
            running: "O PatronLauncher está em execução em segundo plano",
            hint: "Seu jogo continua pronto. Para sair completamente, clique com o botão direito no ícone ao lado do relógio.",
        },
        "fr" => TrayText {
            open: "Ouvrir PatronLauncher",
            quit: "Quitter",
            running: "PatronLauncher fonctionne en arrière-plan",
            hint: "Ton jeu reste prêt. Pour quitter complètement, fais un clic droit sur l'icône à côté de l'horloge.",
        },
        "it" => TrayText {
            open: "Apri PatronLauncher",
            quit: "Esci",
            running: "PatronLauncher è in esecuzione in background",
            hint: "Il gioco resta pronto. Per uscire del tutto, fai clic destro sull'icona accanto all'orologio.",
        },
        "pl" => TrayText {
            open: "Otwórz PatronLauncher",
            quit: "Zakończ",
            running: "PatronLauncher działa w tle",
            hint: "Gra pozostaje gotowa. Aby całkowicie zamknąć, kliknij prawym przyciskiem ikonę obok zegara.",
        },
        "hi" => TrayText {
            open: "PatronLauncher खोलें",
            quit: "पूरी तरह बंद करें",
            running: "PatronLauncher बैकग्राउंड में चल रहा है",
            hint: "आपका गेम तैयार रहता है। पूरी तरह बंद करने के लिए घड़ी के पास वाले आइकन पर राइट-क्लिक करें।",
        },
        "ru" => TrayText {
            open: "Открыть PatronLauncher",
            quit: "Выйти",
            running: "PatronLauncher работает в фоне",
            hint: "Игра остаётся готовой. Чтобы полностью выйти, щёлкните правой кнопкой по значку рядом с часами.",
        },
        _ => TrayText {
            open: "Open PatronLauncher",
            quit: "Quit",
            running: "PatronLauncher is running in the background",
            hint: "Your game stays ready. To quit completely, right-click the icon next to the clock.",
        },
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn tray_follows_the_app_language_and_defaults_to_english() {
        assert_eq!(tray_text(None).quit, "Quit");
        assert_eq!(tray_text(Some("tr")).quit, "Tamamen kapat");
        for code in crate::appearance::LANGUAGES.iter().filter(|c| **c != "en") {
            assert_ne!(tray_text(Some(code)).running, tray_text(None).running, "{code} çevirisi eksik");
        }
    }

    #[test]
    fn default_follows_memory_and_choice_wins() {
        assert!(effective(None, Some(16_000)));
        assert!(!effective(None, Some(8_000)));
        assert!(!effective(None, None));
        assert!(!effective(Some(false), Some(32_000)));
        assert!(effective(Some(true), Some(4_000)));
    }

    #[test]
    fn run_value_quotes_path_and_adds_flag() {
        let exe = Path::new(r"C:\Users\x\AppData\Local\PatronLauncher\patronlauncher-tauri.exe");
        assert_eq!(run_value(exe), r#""C:\Users\x\AppData\Local\PatronLauncher\patronlauncher-tauri.exe" --background"#);
    }
}
