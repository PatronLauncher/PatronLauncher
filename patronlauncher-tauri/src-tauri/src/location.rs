//! Launcher veri klasörünün yeri. Varsayılan `%APPDATA%\#PatronLauncher`; ilk kurulumda başka bir klasör
//! seçilirse varsayılan klasördeki küçük bir işaretçi dosyası (`data-location.json`) yeni yeri gösterir.
use anyhow::{Result, bail};
use std::path::{Path, PathBuf};

pub const POINTER: &str = "data-location.json";

#[derive(serde::Serialize, serde::Deserialize)]
struct Pointer {
    path: String,
}

/// İşaretçinin gösterdiği klasör (yoksa ya da geçersizse None).
pub fn pointed(default: &Path) -> Option<PathBuf> {
    let bytes = std::fs::read(default.join(POINTER)).ok()?;
    let pointer: Pointer = serde_json::from_slice(&bytes).ok()?;
    let path = PathBuf::from(pointer.path);
    path.is_absolute().then_some(path)
}

fn lower(path: &Path) -> String {
    path.to_string_lossy().replace('/', "\\").trim_end_matches('\\').to_lowercase()
}
fn inside(path: &Path, base: &Path) -> bool {
    let (path, base) = (lower(path), lower(base));
    !base.is_empty() && (path == base || path.starts_with(&format!("{base}\\")))
}
fn has_entries(dir: &Path) -> bool {
    std::fs::read_dir(dir).is_ok_and(|mut entries| entries.next().is_some())
}

/// Seçilen klasörden kullanılacak veri klasörü: boşsa ya da zaten bir launcher veri klasörüyse kendisi,
/// doluysa içinde `PatronLauncher` alt klasörü.
pub fn target_for(picked: &Path, default: &Path) -> Result<PathBuf> {
    if !picked.is_absolute() {
        bail!("Klasör yolu geçersiz.");
    }
    if lower(picked) == lower(default) {
        return Ok(default.to_path_buf());
    }
    let forbidden = ["SystemRoot", "ProgramFiles", "ProgramFiles(x86)", "ProgramW6432"]
        .iter()
        .filter_map(std::env::var_os)
        .map(PathBuf::from)
        .chain(std::env::var_os("APPDATA").map(|a| PathBuf::from(a).join(".minecraft")));
    for base in forbidden {
        if inside(picked, &base) {
            bail!("Bu klasör kullanılamaz (sistem ya da Minecraft klasörü). Başka bir klasör seç.");
        }
    }
    let usable = |dir: &Path| !has_entries(dir) || dir.join("settings.json").is_file();
    if usable(picked) {
        return Ok(picked.to_path_buf());
    }
    let nested = picked.join("PatronLauncher");
    if usable(&nested) {
        return Ok(nested);
    }
    bail!("Seçilen klasör dolu. Boş bir klasör seç.")
}

/// Yeni klasöre geçer: dil ve ayarları taşır, kurulumun içe aktarma adımından sürmesini işaretler,
/// işaretçiyi yazar (hedef varsayılansa siler). Varsayılan klasördeki diğer dosyalara dokunmaz.
pub fn switch(current: &Path, default: &Path, target: &Path) -> Result<()> {
    std::fs::create_dir_all(target)?;
    let probe = target.join(format!(".patronlauncher-write-test-{}", uuid::Uuid::new_v4()));
    std::fs::write(&probe, b"ok").map_err(|_| anyhow::anyhow!("Bu klasöre yazılamıyor. Başka bir klasör seç."))?;
    let _ = std::fs::remove_file(&probe);
    if lower(current) != lower(target) {
        // Var olan bir veri klasörüne dönülüyorsa onun ayarları korunur.
        if !target.join("appearance.json").exists() {
            let mut appearance: serde_json::Value = std::fs::read(current.join("appearance.json"))
                .ok()
                .and_then(|b| serde_json::from_slice(&b).ok())
                .filter(serde_json::Value::is_object)
                .unwrap_or_else(|| serde_json::json!({}));
            appearance["setup_pending"] = serde_json::Value::Bool(true);
            crate::profiles::atomic_write(&target.join("appearance.json"), &serde_json::to_vec_pretty(&appearance)?)?;
        }
        if !target.join("settings.json").exists() {
            for name in ["settings.json", "settings.json.bak"] {
                if let Ok(bytes) = std::fs::read(current.join(name)) {
                    crate::profiles::atomic_write(&target.join(name), &bytes)?;
                }
            }
        }
    }
    let pointer = default.join(POINTER);
    if lower(target) == lower(default) {
        if pointer.exists() {
            std::fs::remove_file(pointer)?;
        }
    } else {
        let body = Pointer { path: target.to_string_lossy().into_owned() };
        crate::profiles::atomic_write(&pointer, &serde_json::to_vec_pretty(&body)?)?;
    }
    Ok(())
}

/// Taze kurulum: kayıtlı hesap ve profil yok.
pub fn fresh(root: &Path) -> bool {
    let Ok(bytes) = std::fs::read(root.join("settings.json")) else { return true };
    let Ok(json) = serde_json::from_slice::<serde_json::Value>(&bytes) else { return false };
    let empty = |key: &str| json.get(key).and_then(|v| v.as_array()).is_none_or(|a| a.is_empty());
    empty("accounts") && empty("profiles")
}

/// Windows klasör seçme penceresi (iptalde None). Kendi COM iş parçacığında çağrılmalı.
pub fn pick_folder(owner: Option<isize>) -> Option<PathBuf> {
    use windows::Win32::{
        Foundation::HWND,
        System::Com::{CLSCTX_INPROC_SERVER, COINIT_APARTMENTTHREADED, CoCreateInstance, CoInitializeEx, CoTaskMemFree, CoUninitialize},
        UI::Shell::{FOS_FORCEFILESYSTEM, FOS_PATHMUSTEXIST, FOS_PICKFOLDERS, FileOpenDialog, IFileOpenDialog, SIGDN_FILESYSPATH},
    };
    // SAFETY: COM bu iş parçacığında açılıp kapanır; dönen metin CoTaskMemFree ile bırakılır.
    unsafe {
        let initialized = CoInitializeEx(None, COINIT_APARTMENTTHREADED).is_ok();
        let result = (|| {
            let dialog: IFileOpenDialog = CoCreateInstance(&FileOpenDialog, None, CLSCTX_INPROC_SERVER).ok()?;
            let options = dialog.GetOptions().ok()?;
            dialog.SetOptions(options | FOS_PICKFOLDERS | FOS_FORCEFILESYSTEM | FOS_PATHMUSTEXIST).ok()?;
            dialog.Show(owner.map(|h| HWND(h as *mut core::ffi::c_void))).ok()?;
            let name = dialog.GetResult().ok()?.GetDisplayName(SIGDN_FILESYSPATH).ok()?;
            let path = name.to_string().ok();
            CoTaskMemFree(Some(name.0 as *const core::ffi::c_void));
            path.map(PathBuf::from)
        })();
        if initialized {
            CoUninitialize();
        }
        result
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::fs;

    fn temp(tag: &str) -> PathBuf {
        let dir = std::env::temp_dir().join(format!("patronlauncher-location-{tag}-{}", uuid::Uuid::new_v4()));
        fs::create_dir_all(&dir).unwrap();
        dir
    }

    #[test]
    fn pointer_is_followed() {
        let (default, other) = (temp("default"), temp("other"));
        let body = serde_json::json!({ "path": other.to_string_lossy() }).to_string();
        fs::write(default.join(POINTER), body).unwrap();
        assert_eq!(pointed(&default), Some(other.clone()));
        fs::write(default.join(POINTER), r#"{"path":"relative\\folder"}"#).unwrap();
        assert_eq!(pointed(&default), None, "göreli yol yok sayılır");
        fs::remove_dir_all(default).unwrap();
        fs::remove_dir_all(other).unwrap();
    }

    #[test]
    fn missing_pointer_uses_default() {
        let default = temp("default");
        assert_eq!(pointed(&default), None);
        fs::write(default.join(POINTER), b"not json").unwrap();
        assert_eq!(pointed(&default), None);
        fs::remove_dir_all(default).unwrap();
    }

    #[test]
    fn target_for_uses_empty_folder_as_is() {
        let (default, picked) = (temp("default"), temp("empty"));
        assert_eq!(target_for(&picked, &default).unwrap(), picked);
        assert_eq!(target_for(&picked.join("new"), &default).unwrap(), picked.join("new"));
        assert_eq!(target_for(&default, &default).unwrap(), default);
        fs::remove_dir_all(default).unwrap();
        fs::remove_dir_all(picked).unwrap();
    }

    #[test]
    fn target_for_nests_into_non_empty_folder() {
        let (default, picked) = (temp("default"), temp("full"));
        fs::write(picked.join("photo.png"), b"x").unwrap();
        assert_eq!(target_for(&picked, &default).unwrap(), picked.join("PatronLauncher"));
        fs::create_dir_all(picked.join("PatronLauncher")).unwrap();
        fs::write(picked.join("PatronLauncher/other.txt"), b"x").unwrap();
        assert!(target_for(&picked, &default).is_err(), "dolu alt klasör kullanılmaz");
        fs::remove_dir_all(default).unwrap();
        fs::remove_dir_all(picked).unwrap();
    }

    #[test]
    fn target_for_reuses_existing_data_folder() {
        let (default, picked) = (temp("default"), temp("data"));
        fs::write(picked.join("settings.json"), b"{}").unwrap();
        fs::write(picked.join("other.txt"), b"x").unwrap();
        assert_eq!(target_for(&picked, &default).unwrap(), picked);
        fs::remove_dir_all(default).unwrap();
        fs::remove_dir_all(picked).unwrap();
    }

    #[test]
    fn target_for_rejects_system_and_minecraft_folders() {
        let default = temp("default");
        for var in ["SystemRoot", "ProgramFiles"] {
            let dir = PathBuf::from(std::env::var_os(var).unwrap()).join("PatronData");
            assert!(target_for(&dir, &default).is_err(), "{var}");
        }
        let minecraft = PathBuf::from(std::env::var_os("APPDATA").unwrap()).join(".minecraft").join("x");
        assert!(target_for(&minecraft, &default).is_err());
        assert!(target_for(Path::new("relative\\dir"), &default).is_err());
        fs::remove_dir_all(default).unwrap();
    }

    #[test]
    fn switch_copies_language_and_marks_setup_pending() {
        let (default, target) = (temp("default"), temp("target").join("PatronLauncher"));
        fs::write(default.join("appearance.json"), br#"{"language":"tr","skin":"mor"}"#).unwrap();
        fs::write(default.join("settings.json"), br#"{"accounts":[],"profiles":[]}"#).unwrap();
        fs::write(default.join("launcher.lock"), b"").unwrap();
        switch(&default, &default, &target).unwrap();
        let appearance: serde_json::Value =
            serde_json::from_slice(&fs::read(target.join("appearance.json")).unwrap()).unwrap();
        assert_eq!(appearance["language"], "tr");
        assert_eq!(appearance["skin"], "mor");
        assert_eq!(appearance["setup_pending"], true);
        assert!(target.join("settings.json").is_file());
        assert!(!target.join("launcher.lock").exists());
        assert_eq!(pointed(&default), Some(target.clone()));
        assert!(default.join("appearance.json").is_file(), "varsayılan klasör olduğu gibi kalır");
        fs::remove_dir_all(default).unwrap();
        fs::remove_dir_all(target.parent().unwrap()).unwrap();
    }

    #[test]
    fn switch_keeps_existing_data_folder_settings() {
        let (default, target) = (temp("default"), temp("existing"));
        fs::write(default.join("appearance.json"), br#"{"language":"en"}"#).unwrap();
        fs::write(default.join("settings.json"), br#"{"accounts":[],"profiles":[]}"#).unwrap();
        fs::write(target.join("appearance.json"), br#"{"language":"tr"}"#).unwrap();
        fs::write(target.join("settings.json"), br#"{"accounts":["mine"]}"#).unwrap();
        switch(&default, &default, &target).unwrap();
        assert_eq!(fs::read(target.join("appearance.json")).unwrap(), br#"{"language":"tr"}"#);
        assert_eq!(fs::read(target.join("settings.json")).unwrap(), br#"{"accounts":["mine"]}"#);
        fs::remove_dir_all(default).unwrap();
        fs::remove_dir_all(target).unwrap();
    }

    #[test]
    fn switch_to_default_removes_pointer() {
        let (default, other) = (temp("default"), temp("other"));
        let body = serde_json::json!({ "path": other.to_string_lossy() }).to_string();
        fs::write(default.join(POINTER), body).unwrap();
        switch(&other, &default, &default).unwrap();
        assert!(!default.join(POINTER).exists());
        fs::remove_dir_all(default).unwrap();
        fs::remove_dir_all(other).unwrap();
    }

    #[test]
    fn fresh_means_no_accounts_and_no_profiles() {
        let root = temp("fresh");
        assert!(fresh(&root));
        fs::write(root.join("settings.json"), br#"{"accounts":[],"profiles":[]}"#).unwrap();
        assert!(fresh(&root));
        fs::write(root.join("settings.json"), br#"{"accounts":[{"id":"x"}],"profiles":[]}"#).unwrap();
        assert!(!fresh(&root));
        fs::write(root.join("settings.json"), br#"{"accounts":[],"profiles":[{"id":"x"}]}"#).unwrap();
        assert!(!fresh(&root));
        fs::remove_dir_all(root).unwrap();
    }
}
