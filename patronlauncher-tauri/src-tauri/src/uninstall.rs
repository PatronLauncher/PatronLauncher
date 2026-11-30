//! Kaldırma: Windows kaldırıcısının açtığı geri bildirim penceresi (`--uninstall-feedback`) ve isteğe bağlı
//! "bütün verilerimi sil". Geri bildirimde kişisel bilgi yoktur: yalnızca sebep, not, launcher sürümü ve dil.
use anyhow::{Result, bail};
use std::path::Path;

/// Windows kaldırıcısının launcher'ı geri bildirim kipinde açtığı argüman.
pub const FEEDBACK_ARG: &str = "--uninstall-feedback";
/// Yalnızca kaldırıcının açtığı pencerede yönetilen durum: kaldırma komutları başka pencereden çağrılamaz.
pub struct Mode;
/// Veriler silindiyse çıkış kodu: kaldırıcı Tauri'nin uygulama verisini de siler.
pub const WIPED_EXIT: i32 = 10;
pub const REASONS: [&str; 5] = ["slow", "broken", "other_launcher", "not_needed", "other"];
const NOTE_LIMIT: usize = 500;

/// Siteye gidecek geri bildirim: sebep sabit listeden, not en çok 500 karakter.
pub fn feedback_body(reason: &str, note: &str, version: &str, language: &str) -> Result<serde_json::Value> {
    if !REASONS.contains(&reason) {
        bail!("Geçersiz sebep.");
    }
    let note: String = note.trim().chars().take(NOTE_LIMIT).collect();
    let version: String = version.chars().filter(|c| c.is_ascii_alphanumeric() || ".-+".contains(*c)).take(32).collect();
    let language = if crate::appearance::LANGUAGES.contains(&language) { language } else { "en" };
    Ok(serde_json::json!({ "reason": reason, "note": note, "version": version, "language": language }))
}

/// Geri bildirimi siteye gönderir (5 sn zaman aşımı); gönderilemezse kaldırma yine sürer.
pub fn send(body: &serde_json::Value) -> Result<()> {
    let url = format!("{}/api/feedback/uninstall", crate::patron_account::base_url()?);
    reqwest::blocking::Client::builder()
        .timeout(std::time::Duration::from_secs(5))
        .build()?
        .post(url)
        .json(body)
        .send()?
        .error_for_status()?;
    Ok(())
}

/// Launcher veri klasörü gibi görünüyor mu (yanlış bir klasör asla silinmez).
fn looks_like_data(dir: &Path) -> bool {
    ["settings.json", "launcher.lock", "appearance.json", crate::location::POINTER]
        .iter()
        .any(|name| dir.join(name).is_file())
}

/// Veri klasörünü (ve varsayılan klasördeki işaretçiyi) siler. Yalnızca launcher veri klasörüne benzeyen yerler silinir.
pub fn wipe_folders(data: &Path, default: &Path) -> Result<()> {
    for dir in [data, default] {
        if !dir.exists() {
            continue;
        }
        if !dir.is_absolute() || dir.components().count() < 3 || !looks_like_data(dir) {
            bail!("{} bir PatronLauncher veri klasörü gibi görünmüyor; silinmedi.", dir.display());
        }
    }
    for dir in [data, default] {
        if dir.exists() {
            std::fs::remove_dir_all(dir)?;
        }
    }
    Ok(())
}

/// Windows kimlik kasasındaki PatronLauncher kayıtları: Microsoft oturumları, CurseForge anahtarı, site oturumu.
pub fn wipe_credentials(data: &Path) {
    let accounts: Vec<String> = std::fs::read(data.join("settings.json"))
        .ok()
        .and_then(|b| serde_json::from_slice::<serde_json::Value>(&b).ok())
        .and_then(|v| v["accounts"].as_array().cloned())
        .unwrap_or_default()
        .iter()
        .filter_map(|a| a["id"].as_str().map(str::to_owned))
        .collect();
    let mut entries: Vec<(&str, String)> = vec![("PatronLauncher.CurseForge", "api-key".into()), ("PatronLauncher.Account", "session".into())];
    for id in accounts {
        entries.push((crate::migration::CREDENTIAL_SERVICE, id.clone()));
        entries.push((crate::migration::LEGACY_CREDENTIAL_SERVICE, id));
    }
    for (service, user) in entries {
        if let Ok(entry) = keyring::Entry::new(service, &user) {
            let _ = entry.delete_credential();
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn temp(tag: &str) -> std::path::PathBuf {
        let dir = std::env::temp_dir().join(format!("patronlauncher-uninstall-{tag}-{}", uuid::Uuid::new_v4()));
        std::fs::create_dir_all(&dir).unwrap();
        dir
    }

    #[test]
    fn feedback_carries_no_personal_data_and_is_bounded() {
        let body = feedback_body("slow", &"x".repeat(900), "1.1.0", "tr").unwrap();
        let keys: Vec<&String> = body.as_object().unwrap().keys().collect();
        assert_eq!(keys, ["language", "note", "reason", "version"]);
        assert_eq!(body["note"].as_str().unwrap().chars().count(), 500);
        assert!(feedback_body("hacker", "", "1.1.0", "tr").is_err());
        assert_eq!(feedback_body("other", "  hi  ", "1.1.0", "xx").unwrap()["language"], "en");
    }

    #[test]
    fn wipe_removes_data_and_pointer_folders() {
        let (data, default) = (temp("data"), temp("default"));
        std::fs::write(data.join("settings.json"), b"{}").unwrap();
        std::fs::create_dir_all(data.join("instances/x/saves")).unwrap();
        std::fs::write(default.join("data-location.json"), b"{}").unwrap();
        wipe_folders(&data, &default).unwrap();
        assert!(!data.exists() && !default.exists());
    }

    #[test]
    fn wipe_refuses_folders_that_are_not_launcher_data() {
        let (data, default) = (temp("other"), temp("default2"));
        std::fs::write(data.join("my-document.txt"), b"keep").unwrap();
        assert!(wipe_folders(&data, &default).is_err());
        assert!(data.join("my-document.txt").is_file());
        assert!(wipe_folders(Path::new("C:\\"), &default).is_err());
        std::fs::remove_dir_all(data).unwrap();
        let _ = std::fs::remove_dir_all(default);
    }
}
