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

#[cfg(test)]
mod tests {
    use super::*;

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
