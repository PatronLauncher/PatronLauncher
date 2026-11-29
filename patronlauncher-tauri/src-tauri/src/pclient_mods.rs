//! PClient'ın oyun içinden kurulan modları. PClient oyun klasörü bütün Minecraft sürümlerinde ortak
//! olduğundan modlar sürüm başına ayrı bir depoda (`pclient/mods/<sürüm>/`, `mods.rs` düzeni) tutulur
//! ve oyun açılırken yalnızca o sürümünkiler `PatronMod-` önekiyle oyun klasörüne kopyalanır.
use anyhow::Result;
use std::{
    collections::BTreeSet,
    fs,
    path::{Path, PathBuf},
};

/// Oyun klasörüne kopyalanan depo modlarının öneki; bu önek dışındaki dosyalara dokunulmaz.
pub const PREFIX: &str = "PatronMod-";

/// Bir Minecraft sürümünün mod deposu.
pub fn store(root: &Path, mc: &str) -> PathBuf {
    root.join("pclient").join("mods").join(mc)
}

/// Deponun etkin modları: (oyun klasöründeki adı, depodaki dosya).
fn wanted(root: &Path, mc: &str) -> Result<Vec<(String, PathBuf)>> {
    let dir = store(root, mc);
    if !dir.join("mods.lock.json").is_file() {
        return Ok(vec![]);
    }
    Ok(crate::mods::read(&dir)?
        .entries
        .into_iter()
        .filter(|e| e.enabled)
        .map(|e| (format!("{PREFIX}{}", e.filename), dir.join("mods").join(&e.filename)))
        .collect())
}

/// Oyun klasöründeki `PatronMod-` dosyaları.
fn synced(root: &Path) -> Result<BTreeSet<String>> {
    let mut out = BTreeSet::new();
    if let Ok(entries) = fs::read_dir(crate::pclient::game_dir(root).join("mods")) {
        for entry in entries {
            let name = entry?.file_name().to_string_lossy().to_string();
            if name.starts_with(PREFIX) {
                out.insert(name);
            }
        }
    }
    Ok(out)
}

/// Oyun klasörünü bu sürümün deposuyla eşitler: etkin depo modları kopyalanır, depoda olmayan
/// `PatronMod-` dosyaları silinir.
pub fn sync(root: &Path, mc: &str) -> Result<()> {
    let mods = crate::pclient::game_dir(root).join("mods");
    fs::create_dir_all(&mods)?;
    let wanted = wanted(root, mc)?;
    for name in synced(root)? {
        if !wanted.iter().any(|(n, _)| *n == name) {
            fs::remove_file(mods.join(&name))?;
        }
    }
    for (name, from) in wanted {
        let bytes = fs::read(&from)?;
        let target = mods.join(&name);
        if fs::read(&target).ok().as_deref() != Some(bytes.as_slice()) {
            crate::profiles::atomic_write(&target, &bytes)?;
        }
    }
    Ok(())
}

/// Yeniden başlatınca uygulanacak değişiklik sayısı (depo ile oyun klasörü arasındaki fark).
pub fn pending(root: &Path, mc: &str) -> Result<usize> {
    let wanted: BTreeSet<String> = wanted(root, mc)?.into_iter().map(|(n, _)| n).collect();
    Ok(wanted.symmetric_difference(&synced(root)?).count())
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::mods::{Entry, Manifest};

    fn temp() -> PathBuf {
        let root = std::env::temp_dir().join(format!("patron-pclient-mods-{}", uuid::Uuid::new_v4()));
        fs::create_dir_all(&root).unwrap();
        root
    }

    fn entry(file: &str, enabled: bool) -> Entry {
        Entry {
            project_id: file.trim_end_matches(".jar").into(),
            version_id: "v".into(),
            filename: file.into(),
            sha512: Some(format!("{:x}", <sha2::Sha512 as sha2::Digest>::digest(file.as_bytes()))),
            sha1: None,
            installed_at: 0,
            user_selected: true,
            enabled,
            requires: vec![],
            incompatible: vec![],
        }
    }

    fn put(root: &Path, mc: &str, entries: Vec<Entry>) {
        let dir = store(root, mc);
        fs::create_dir_all(dir.join("mods")).unwrap();
        for e in &entries {
            let name = if e.enabled { e.filename.clone() } else { format!("{}.disabled", e.filename) };
            fs::write(dir.join("mods").join(name), e.filename.as_bytes()).unwrap();
        }
        fs::write(dir.join("mods.lock.json"), serde_json::to_vec(&Manifest { entries }).unwrap()).unwrap();
    }

    fn game_mods(root: &Path) -> PathBuf {
        crate::pclient::game_dir(root).join("mods")
    }

    #[test]
    fn sync_copies_enabled_store_mods() {
        let root = temp();
        put(&root, "26.3", vec![entry("a.jar", true), entry("b.jar", false)]);
        sync(&root, "26.3").unwrap();
        assert!(game_mods(&root).join("PatronMod-a.jar").is_file());
        assert!(!game_mods(&root).join("PatronMod-b.jar").exists());
        fs::remove_dir_all(root).unwrap();
    }

    #[test]
    fn sync_keeps_only_this_versions_mods() {
        let root = temp();
        put(&root, "26.3", vec![entry("x.jar", true)]);
        put(&root, "1.21.11", vec![entry("y.jar", true)]);
        sync(&root, "26.3").unwrap();
        sync(&root, "1.21.11").unwrap();
        assert!(!game_mods(&root).join("PatronMod-x.jar").exists());
        assert!(game_mods(&root).join("PatronMod-y.jar").is_file());
        fs::remove_dir_all(root).unwrap();
    }

    #[test]
    fn sync_never_touches_foreign_jars() {
        let root = temp();
        fs::create_dir_all(game_mods(&root)).unwrap();
        fs::write(game_mods(&root).join("handmade.jar"), b"h").unwrap();
        fs::write(game_mods(&root).join("PClient.jar"), b"p").unwrap();
        sync(&root, "26.3").unwrap();
        assert!(game_mods(&root).join("handmade.jar").is_file());
        assert!(game_mods(&root).join("PClient.jar").is_file());
        fs::remove_dir_all(root).unwrap();
    }

    #[test]
    fn pending_counts_differences() {
        let root = temp();
        put(&root, "26.3", vec![entry("a.jar", true)]);
        sync(&root, "26.3").unwrap();
        assert_eq!(pending(&root, "26.3").unwrap(), 0);
        put(&root, "26.3", vec![entry("a.jar", true), entry("c.jar", true)]);
        assert_eq!(pending(&root, "26.3").unwrap(), 1);
        put(&root, "26.3", vec![entry("a.jar", false)]);
        assert_eq!(pending(&root, "26.3").unwrap(), 1);
        fs::remove_dir_all(root).unwrap();
    }
}
