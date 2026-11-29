//! Başka launcher'ın Minecraft klasöründen dünyaları, sunucuları ve ayarları içe aktarır.
//! Kaynağa hiçbir zaman yazılmaz; bağlantılar (symlink/junction) izlenmez.
use anyhow::{Result, bail};
use serde::Serialize;
use std::{
    fs,
    path::{Path, PathBuf},
};

#[derive(Debug, Clone, Serialize, PartialEq)]
pub struct World {
    pub folder: String,
    pub bytes: u64,
}

#[derive(Debug, Clone, Serialize)]
pub struct Scan {
    pub path: String,
    pub worlds: Vec<World>,
    pub servers: usize,
    pub options: bool,
    pub screenshots: usize,
    pub screenshots_bytes: u64,
    pub packs_bytes: u64,
    pub last_version: Option<String>,
}

/// Bağlantı (symlink/junction) değil, gerçek bir klasör mü.
pub(crate) fn real_dir(path: &Path) -> bool {
    fs::symlink_metadata(path).is_ok_and(|m| m.is_dir() && !m.file_type().is_symlink())
}
pub(crate) fn real_file(path: &Path) -> bool {
    fs::symlink_metadata(path).is_ok_and(|m| m.is_file() && !m.file_type().is_symlink())
}

fn looks_like_game_dir(path: &Path) -> bool {
    real_dir(&path.join("saves")) || real_file(&path.join("options.txt")) || real_file(&path.join("servers.dat"))
}

/// Resmi launcher, TLauncher, SKLauncher ve Lunar'ın paylaştığı `%APPDATA%\.minecraft` (varsa).
pub fn default_source() -> Option<PathBuf> {
    let path = PathBuf::from(std::env::var_os("APPDATA")?).join(".minecraft");
    looks_like_game_dir(&path).then_some(path)
}

/// Seçilen klasörü Minecraft oyun klasörüne çözer: kendisi, `.minecraft`, `minecraft` (Prism/MultiMC örnekleri).
pub fn locate(picked: &Path) -> Result<PathBuf> {
    [picked.to_path_buf(), picked.join(".minecraft"), picked.join("minecraft")]
        .into_iter()
        .find(|p| looks_like_game_dir(p))
        .ok_or_else(|| anyhow::anyhow!("Bu klasörde Minecraft dosyaları bulunamadı (saves, options.txt ya da servers.dat)."))
}

/// Gerçek klasörün (bağlantılar hariç) doğrudan alt girdileri.
pub(crate) fn entries(dir: &Path) -> Vec<fs::DirEntry> {
    if !real_dir(dir) {
        return vec![];
    }
    let mut list: Vec<_> = fs::read_dir(dir)
        .map(|r| r.flatten().filter(|e| e.file_type().is_ok_and(|t| !t.is_symlink())).collect())
        .unwrap_or_default();
    list.sort_by_key(|e| e.file_name());
    list
}

/// Kaynaktaki dünyalar: `level.dat` içeren gerçek klasörler.
pub(crate) fn worlds(source: &Path) -> Vec<World> {
    entries(&source.join("saves"))
        .into_iter()
        .filter(|e| real_dir(&e.path()) && real_file(&e.path().join("level.dat")))
        .filter_map(|e| {
            Some(World { folder: e.file_name().into_string().ok()?, bytes: crate::storage::size(&e.path()) })
        })
        .collect()
}

fn last_version_id(source: &Path) -> Option<String> {
    let bytes = fs::read(source.join("launcher_profiles.json")).ok()?;
    let json: serde_json::Value = serde_json::from_slice(&bytes).ok()?;
    json.get("profiles")?
        .as_object()?
        .values()
        .filter_map(|p| Some((p.get("lastUsed")?.as_str()?.to_owned(), p.get("lastVersionId")?.as_str()?.to_owned())))
        .max()
        .map(|(_, id)| id)
}

/// Kaynağı salt okunur tarar.
pub fn scan(source: &Path) -> Result<Scan> {
    if !real_dir(source) {
        bail!("Kaynak klasör bulunamadı.");
    }
    let servers = fs::read(source.join("servers.dat"))
        .ok()
        .and_then(|b| crate::nbt::server_count(&b).ok())
        .unwrap_or(0);
    let shots: Vec<_> = entries(&source.join("screenshots"))
        .into_iter()
        .filter(|e| real_file(&e.path()))
        .collect();
    let packs_bytes = ["resourcepacks", "shaderpacks"]
        .iter()
        .map(|d| {
            let dir = source.join(d);
            if real_dir(&dir) { crate::storage::size(&dir) } else { 0 }
        })
        .sum();
    Ok(Scan {
        path: source.to_string_lossy().into_owned(),
        worlds: worlds(source),
        servers,
        options: real_file(&source.join("options.txt")),
        screenshots: shots.len(),
        screenshots_bytes: shots.iter().map(|e| e.metadata().map(|m| m.len()).unwrap_or(0)).sum(),
        packs_bytes,
        last_version: last_version_id(source),
    })
}

/// Kaynak launcher'ın son oynanan sürümünü bilinen sürümlerden birine çözer (`releases` en yeniden eskiye).
/// Özel adlarda (ör. `fabric-loader-0.16.10-1.21.4`) içinde sınırlarıyla geçen en uzun sürüm kimliği seçilir.
pub fn resolve_version(last: Option<&str>, releases: &[String]) -> Option<String> {
    let newest = releases.first()?.clone();
    let Some(last) = last else { return Some(newest) };
    if releases.iter().any(|r| r == last) {
        return Some(last.to_owned());
    }
    let bounded = |id: &str| {
        last.match_indices(id).any(|(at, _)| {
            let before = last[..at].chars().last();
            let after = last[at + id.len()..].chars().next();
            let edge = |c: Option<char>| c.is_none_or(|c| !(c.is_ascii_digit() || c == '.'));
            edge(before) && edge(after)
        })
    };
    releases
        .iter()
        .filter(|r| bounded(r))
        .max_by_key(|r| r.len())
        .cloned()
        .or(Some(newest))
}

#[cfg(test)]
pub(crate) mod tests {
    use super::*;

    pub(crate) fn temp(tag: &str) -> PathBuf {
        let dir = std::env::temp_dir().join(format!("patronlauncher-import-{tag}-{}", uuid::Uuid::new_v4()));
        fs::create_dir_all(&dir).unwrap();
        dir
    }
    pub(crate) fn put(path: &Path, bytes: &[u8]) {
        fs::create_dir_all(path.parent().unwrap()).unwrap();
        fs::write(path, bytes).unwrap();
    }
    pub(crate) fn servers_dat(ips: &[&str]) -> Vec<u8> {
        use crate::nbt::Tag;
        let list = ips
            .iter()
            .map(|ip| Tag::Compound(vec![("name".into(), Tag::String((*ip).into())), ("ip".into(), Tag::String((*ip).into()))]))
            .collect();
        crate::nbt::write("", &Tag::Compound(vec![("servers".into(), Tag::List(10, list))]))
    }

    #[test]
    fn locate_descends_into_instance_folder() {
        let dir = temp("locate");
        fs::create_dir_all(dir.join(".minecraft/saves")).unwrap();
        assert_eq!(locate(&dir).unwrap(), dir.join(".minecraft"));
        let prism = temp("prism");
        put(&prism.join("minecraft/options.txt"), b"fov:0.0");
        assert_eq!(locate(&prism).unwrap(), prism.join("minecraft"));
        assert_eq!(locate(&dir.join(".minecraft")).unwrap(), dir.join(".minecraft"));
        fs::remove_dir_all(dir).unwrap();
        fs::remove_dir_all(prism).unwrap();
    }

    #[test]
    fn locate_rejects_unrelated_folder() {
        let dir = temp("unrelated");
        put(&dir.join("notes.txt"), b"x");
        assert!(locate(&dir).is_err());
        assert!(locate(&dir.join("missing")).is_err());
        fs::remove_dir_all(dir).unwrap();
    }

    #[test]
    fn scan_counts_worlds_with_level_dat_only() {
        let dir = temp("worlds");
        put(&dir.join("saves/Alpha/level.dat"), &[0u8; 100]);
        put(&dir.join("saves/Alpha/region/r.0.0.mca"), &[0u8; 900]);
        put(&dir.join("saves/NotAWorld/readme.txt"), b"x");
        let scan = scan(&dir).unwrap();
        assert_eq!(scan.worlds, vec![World { folder: "Alpha".into(), bytes: 1000 }]);
        assert!(!scan.options);
        assert_eq!(scan.servers, 0);
        fs::remove_dir_all(dir).unwrap();
    }

    #[test]
    fn scan_counts_servers_and_screenshots() {
        let dir = temp("servers");
        put(&dir.join("servers.dat"), &servers_dat(&["a.net", "b.net"]));
        put(&dir.join("options.txt"), b"version:3955\nfov:0.5\n");
        put(&dir.join("screenshots/1.png"), &[0u8; 10]);
        put(&dir.join("screenshots/2.png"), &[0u8; 20]);
        put(&dir.join("resourcepacks/pack.zip"), &[0u8; 50]);
        put(&dir.join("shaderpacks/s.zip"), &[0u8; 5]);
        put(
            &dir.join("launcher_profiles.json"),
            br#"{"profiles":{"a":{"lastVersionId":"1.21","lastUsed":"2026-07-07T06:53:23+03:00"},"b":{"lastVersionId":"1.21.11","lastUsed":"2026-10-03T18:49:54+03:00"},"c":{"lastVersionId":"latest-release","lastUsed":"1970-01-02T00:00:00+02:00"}}}"#,
        );
        let scan = scan(&dir).unwrap();
        assert_eq!(scan.servers, 2);
        assert!(scan.options);
        assert_eq!((scan.screenshots, scan.screenshots_bytes), (2, 30));
        assert_eq!(scan.packs_bytes, 55);
        assert_eq!(scan.last_version.as_deref(), Some("1.21.11"));
        put(&dir.join("servers.dat"), b"broken");
        assert_eq!(super::scan(&dir).unwrap().servers, 0);
        fs::remove_dir_all(dir).unwrap();
    }

    #[test]
    fn resolve_version_cases() {
        let releases: Vec<String> = ["1.21.11", "1.21.4", "1.21", "1.20.1"].map(String::from).to_vec();
        assert_eq!(resolve_version(Some("latest-release"), &releases).as_deref(), Some("1.21.11"));
        assert_eq!(resolve_version(Some("latest-snapshot"), &releases).as_deref(), Some("1.21.11"));
        assert_eq!(resolve_version(Some("fabric-loader-0.16.10-1.21.4"), &releases).as_deref(), Some("1.21.4"));
        assert_eq!(resolve_version(Some("1.21-OptiFine_HD_U_J1"), &releases).as_deref(), Some("1.21"));
        assert_eq!(resolve_version(Some("1.20.1"), &releases).as_deref(), Some("1.20.1"));
        assert_eq!(resolve_version(Some("my-custom"), &releases).as_deref(), Some("1.21.11"));
        assert_eq!(resolve_version(None, &releases).as_deref(), Some("1.21.11"));
        assert_eq!(resolve_version(Some("1.21.11"), &[]), None);
    }
}
