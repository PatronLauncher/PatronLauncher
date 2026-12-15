//! Onarım: launcher kayıtlarını ve oyun dosyalarını baştan denetler, bozuk ya da eksik olanları düzeltir.
//! Dünyalara, oyun ayarlarına (`options.txt`, `config/`), hesaplara ve modlara dokunulmaz.
use std::path::Path;

/// Bozuk görünüm ayarlarını kenara alır (varsayılanlar kullanılır). Düzeltme yaptıysa true.
pub fn appearance(root: &Path) -> bool {
    let path = root.join("appearance.json");
    let Ok(bytes) = std::fs::read(&path) else { return false };
    let healthy = serde_json::from_slice::<crate::appearance::Preferences>(&bytes).is_ok_and(|p| p.validate().is_ok());
    if healthy {
        return false;
    }
    let stamp = std::time::SystemTime::now().duration_since(std::time::UNIX_EPOCH).map(|d| d.as_secs()).unwrap_or(0);
    std::fs::rename(&path, root.join(format!("appearance.corrupt-{stamp}.json"))).is_ok()
}

/// Doğrulama önbelleğini siler: bir sonraki denetim her dosyanın özetini yeniden hesaplar.
pub fn forget_verified(root: &Path) {
    crate::verified::forget(&root.join("minecraft").join("verified-files.json"));
}

/// Onarımda yeniden indirilen dosyaların oyuncuya gösterilen özeti.
pub fn summary(replaced: usize) -> String {
    match replaced {
        0 => "Bozuk ya da eksik oyun dosyası bulunmadı; dosyalar zaten sağlamdı.".into(),
        n => format!("{n} bozuk ya da eksik oyun dosyası yeniden indirildi."),
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn temp() -> std::path::PathBuf {
        let dir = std::env::temp_dir().join(format!("patronlauncher-repair-{}", uuid::Uuid::new_v4()));
        std::fs::create_dir_all(&dir).unwrap();
        dir
    }

    #[test]
    fn summary_says_whether_anything_was_broken() {
        assert_eq!(summary(0), "Bozuk ya da eksik oyun dosyası bulunmadı; dosyalar zaten sağlamdı.");
        assert_eq!(summary(3), "3 bozuk ya da eksik oyun dosyası yeniden indirildi.");
    }

    #[test]
    fn corrupt_appearance_is_set_aside() {
        let root = temp();
        std::fs::write(root.join("appearance.json"), b"{not json").unwrap();
        assert!(appearance(&root));
        assert!(!root.join("appearance.json").exists());
        let kept = std::fs::read_dir(&root).unwrap().flatten().any(|e| e.file_name().to_string_lossy().starts_with("appearance.corrupt-"));
        assert!(kept, "bozuk dosya silinmez, kenara alınır");
        std::fs::write(root.join("appearance.json"), br#"{"language":"tr"}"#).unwrap();
        assert!(!appearance(&root), "sağlam dosyaya dokunulmaz");
        assert!(root.join("appearance.json").is_file());
        std::fs::remove_dir_all(root).unwrap();
    }

    #[test]
    fn verified_cache_is_forgotten() {
        let root = temp();
        let file = root.join("minecraft").join("verified-files.json");
        let data = root.join("minecraft").join("a.bin");
        std::fs::create_dir_all(data.parent().unwrap()).unwrap();
        std::fs::write(&data, b"x").unwrap();
        {
            let _session = crate::verified::Session::open(file.clone(), &root);
            crate::verified::remember(&data, "abc");
            assert!(crate::verified::is_verified(&data, "abc"));
            forget_verified(&root);
            assert!(!crate::verified::is_verified(&data, "abc"), "açık oturumdaki kayıt da unutulur");
        }
        assert!(!file.exists() || std::fs::read_to_string(&file).unwrap().contains("\"entries\":{}"));
        std::fs::remove_dir_all(root).unwrap();
    }
}
