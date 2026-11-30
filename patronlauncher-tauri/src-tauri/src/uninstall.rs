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
pub fn feedback_body(reason: &str, note: &str, version: &str, language: &str, os: &str) -> Result<serde_json::Value> {
    if !REASONS.contains(&reason) {
        bail!("Geçersiz sebep.");
    }
    let note: String = note.trim().chars().take(NOTE_LIMIT).collect();
    let version: String = version.chars().filter(|c| c.is_ascii_alphanumeric() || ".-+".contains(*c)).take(32).collect();
    let language = if crate::appearance::LANGUAGES.contains(&language) { language } else { "en" };
    let os: String = os.chars().filter(|c| c.is_ascii_alphanumeric() || " .()".contains(*c)).take(48).collect();
    Ok(serde_json::json!({ "reason": reason, "note": note, "version": version, "language": language, "os": os.trim() }))
}

/// "Windows 11 23H2 (22631)" biçiminde Windows sürümü (kimlik bilgisi içermez).
pub fn windows_version() -> String {
    let read = |name: &str| -> Option<String> {
        use std::os::windows::process::CommandExt;
        // Konsol penceresi açılmasın.
        let out = std::process::Command::new("reg")
            .creation_flags(0x0800_0000)
            .args(["query", r"HKLM\SOFTWARE\Microsoft\Windows NT\CurrentVersion", "/v", name])
            .output()
            .ok()?;
        String::from_utf8_lossy(&out.stdout)
            .lines()
            .find(|l| l.trim_start().starts_with(name))
            .and_then(|l| l.split_whitespace().last().map(str::to_owned))
    };
    let build: u32 = read("CurrentBuild").and_then(|b| b.parse().ok()).unwrap_or(0);
    let edition = if build >= 22000 { "Windows 11" } else { "Windows 10" };
    match read("DisplayVersion") {
        Some(release) => format!("{edition} {release} ({build})"),
        None => format!("{edition} ({build})"),
    }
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

/// Kurulum programı mı (yeni sürüm kurulurken eski sürümü kaldırır; bu bir "ayrılma" değildir).
pub fn is_setup_name(name: &str) -> bool {
    let name = name.to_ascii_lowercase();
    name.ends_with(".exe") && name.contains("setup") && !name.contains("uninstall")
}

/// Bu süreci (doğrudan ya da kaldırıcı üzerinden) bir kurulum programı mı başlattı: yeni sürüm eski sürümü
/// kaldırıyorsa geri bildirim penceresi gösterilmez.
pub fn opened_by_setup() -> bool {
    use windows::Win32::System::Diagnostics::ToolHelp::{
        CreateToolhelp32Snapshot, PROCESSENTRY32W, Process32FirstW, Process32NextW, TH32CS_SNAPPROCESS,
    };
    // SAFETY: anlık görüntü yalnızca okunur ve kapatılır; yapı boyutu Windows'un istediği gibi doldurulur.
    let processes: Vec<(u32, u32, String)> = unsafe {
        let Ok(snapshot) = CreateToolhelp32Snapshot(TH32CS_SNAPPROCESS, 0) else { return false };
        let mut entry = PROCESSENTRY32W { dwSize: std::mem::size_of::<PROCESSENTRY32W>() as u32, ..Default::default() };
        let mut list = vec![];
        let mut ok = Process32FirstW(snapshot, &mut entry).is_ok();
        while ok {
            let len = entry.szExeFile.iter().position(|c| *c == 0).unwrap_or(entry.szExeFile.len());
            list.push((entry.th32ProcessID, entry.th32ParentProcessID, String::from_utf16_lossy(&entry.szExeFile[..len])));
            ok = Process32NextW(snapshot, &mut entry).is_ok();
        }
        let _ = windows::Win32::Foundation::CloseHandle(snapshot);
        list
    };
    let mut pid = std::process::id();
    for _ in 0..6 {
        let Some(&(_, parent, _)) = processes.iter().find(|(id, _, _)| *id == pid) else { return false };
        let Some((_, _, name)) = processes.iter().find(|(id, _, _)| *id == parent) else { return false };
        if is_setup_name(name) {
            return true;
        }
        pid = parent;
    }
    false
}

/// Launcher'ın veri klasöründe oluşturduğu üst düzey girdiler; silme yalnızca bunlara dokunur.
fn launcher_entry(name: &str) -> bool {
    const DIRS: [&str; 7] = [".install-staging", "backups", "instances", "minecraft", "pclient", "runtimes", "skins"];
    const FILES: [&str; 8] = [
        "launcher.lock",
        "patron-account.json",
        "pclient.json",
        "server-votes.json",
        "servers-cache.json",
        "version-manifest.json",
        "version-manifest-http.json",
        crate::location::POINTER,
    ];
    let prefixed = ["settings.", "appearance.", ".patronlauncher-"].iter().any(|p| name.starts_with(p))
        && (name.ends_with(".json") || name.ends_with(".bak"));
    DIRS.contains(&name) || FILES.contains(&name) || prefixed
}

/// Silmeden önce: iki klasör de launcher veri klasörüne benziyor mu (yanlış bir klasör asla silinmez).
pub fn check_folders(data: &Path, default: &Path) -> Result<()> {
    for dir in [data, default] {
        // Olmayan ya da boş klasörde silinecek bir şey yok.
        if std::fs::read_dir(dir).map_or(true, |mut e| e.next().is_none()) {
            continue;
        }
        if !dir.is_absolute() || dir.components().count() < 3 || !looks_like_data(dir) {
            bail!("{} bir PatronLauncher veri klasörü gibi görünmüyor; silinmedi.", dir.display());
        }
    }
    Ok(())
}

/// Veri klasöründen (ve varsayılan klasörden) yalnızca launcher'ın oluşturduğu girdileri siler; klasör boş kalırsa
/// kendisini de kaldırır. Oyuncunun oraya koyduğu başka dosyalar kalır.
pub fn wipe_folders(data: &Path, default: &Path) -> Result<()> {
    check_folders(data, default)?;
    for dir in [data, default] {
        let Ok(entries) = std::fs::read_dir(dir) else { continue };
        for entry in entries.flatten() {
            let name = entry.file_name().to_string_lossy().into_owned();
            if !launcher_entry(&name) {
                continue;
            }
            let path = entry.path();
            let link = std::fs::symlink_metadata(&path).is_ok_and(|m| m.file_type().is_symlink());
            if path.is_dir() && !link { std::fs::remove_dir_all(&path)? } else { std::fs::remove_file(&path)? }
        }
        // Boş kaldıysa klasör de gider (dolu klasöre dokunulmaz).
        let _ = std::fs::remove_dir(dir);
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
        let body = feedback_body("slow", &"x".repeat(900), "1.1.0", "tr", "Windows 11 23H2 (22631)").unwrap();
        let keys: Vec<&String> = body.as_object().unwrap().keys().collect();
        assert_eq!(keys, ["language", "note", "os", "reason", "version"]);
        assert_eq!(body["os"], "Windows 11 23H2 (22631)");
        assert_eq!(feedback_body("slow", "", "1", "tr", "<b>evil</b>
").unwrap()["os"], "bevilb");
        assert_eq!(body["note"].as_str().unwrap().chars().count(), 500);
        assert!(feedback_body("hacker", "", "1.1.0", "tr", "").is_err());
        assert_eq!(feedback_body("other", "  hi  ", "1.1.0", "xx", "").unwrap()["language"], "en");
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
    fn wipe_keeps_files_the_launcher_did_not_create() {
        let (data, default) = (temp("mixed"), temp("default3"));
        std::fs::write(data.join("settings.json"), b"{}").unwrap();
        std::fs::write(data.join("settings.corrupt-1.json"), b"{}").unwrap();
        std::fs::create_dir_all(data.join("instances/x/saves")).unwrap();
        std::fs::create_dir_all(data.join("minecraft/assets")).unwrap();
        std::fs::create_dir_all(data.join("Other Game")).unwrap();
        std::fs::write(data.join("backup-notes.txt"), b"keep").unwrap();
        wipe_folders(&data, &default).unwrap();
        assert!(!data.join("settings.json").exists() && !data.join("instances").exists() && !data.join("minecraft").exists());
        assert!(!data.join("settings.corrupt-1.json").exists());
        assert!(data.join("Other Game").is_dir(), "launcher'ın oluşturmadığı klasör kalır");
        assert!(data.join("backup-notes.txt").is_file());
        std::fs::remove_dir_all(data).unwrap();
    }

    #[test]
    fn setup_programs_are_recognised() {
        assert!(is_setup_name("PatronLauncher_1.2.0_x64-setup.exe"));
        assert!(is_setup_name("patronlauncher-setup (1).exe"));
        assert!(!is_setup_name("uninstall.exe"));
        assert!(!is_setup_name("Au_.exe"));
        assert!(!is_setup_name("explorer.exe"));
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
