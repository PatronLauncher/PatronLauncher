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
    /// Yeni profil için önerilen sürüm (komut, launcher'ın sürüm listesiyle doldurur).
    pub suggested_version: Option<String>,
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

/// Kaynak kökü gerçek yoluna çözülür: başka sürücüye bağlanmış (junction) `.minecraft` da okunur.
/// Kökün altındaki bağlantılar yine izlenmez.
fn canonical(path: &Path) -> PathBuf {
    let Ok(real) = fs::canonicalize(path) else { return path.to_path_buf() };
    let text = real.to_string_lossy().into_owned();
    if let Some(rest) = text.strip_prefix(r"\\?\UNC\") {
        return PathBuf::from(format!(r"\\{rest}"));
    }
    text.strip_prefix(r"\\?\").map(PathBuf::from).unwrap_or(real)
}

/// Seçilen klasörü Minecraft oyun klasörüne çözer: kendisi, `.minecraft`, `minecraft` (Prism/MultiMC örnekleri).
pub fn locate(picked: &Path) -> Result<PathBuf> {
    [picked.to_path_buf(), picked.join(".minecraft"), picked.join("minecraft")]
        .into_iter()
        .map(|p| canonical(&p))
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
    let source = &canonical(source);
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
        suggested_version: None,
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

/// PClient'ın bir sonraki açılışta birleştirdiği içe aktarılmış ayarlar (`ImportedOptions.java`).
pub const PCLIENT_IMPORT_OPTIONS: &str = "patron-import-options.txt";

#[derive(Debug, Clone, serde::Deserialize)]
pub struct Plan {
    pub source: String,
    pub pclient: bool,
    /// Core'un önceden oluşturduğu yeni profil.
    pub profile: Option<uuid::Uuid>,
    pub packs: bool,
}

#[derive(Debug, Clone, Default, Serialize, PartialEq)]
pub struct Summary {
    pub worlds: usize,
    pub renamed: usize,
    pub servers: usize,
    pub screenshots: usize,
    pub packs: usize,
    pub options: bool,
    pub servers_unreadable: bool,
    pub cancelled: bool,
}

const CHUNK: usize = 8 * 1024 * 1024;
const STAGING: &str = ".patron-import-";

/// Kullanıcı iptali; hata değil, özetle biter.
#[derive(Debug)]
struct Cancelled;
impl std::fmt::Display for Cancelled {
    fn fmt(&self, f: &mut std::fmt::Formatter<'_>) -> std::fmt::Result {
        f.write_str("İçe aktarma iptal edildi.")
    }
}
impl std::error::Error for Cancelled {}

#[derive(Clone, Copy, PartialEq)]
enum Kind {
    Pclient,
    Profile,
}

struct Copier<'a, F: FnMut(String)> {
    cancel: &'a std::sync::atomic::AtomicBool,
    progress: F,
    total: u64,
    done: u64,
}
impl<F: FnMut(String)> Copier<'_, F> {
    fn check(&self) -> Result<()> {
        if self.cancel.load(std::sync::atomic::Ordering::Relaxed) {
            return Err(Cancelled.into());
        }
        Ok(())
    }
    fn say(&mut self, what: String) {
        const MB: u64 = 1024 * 1024;
        let message = format!("İçe aktarılıyor: {what} · {}/{} MB", self.done / MB, self.total.max(1).div_ceil(MB));
        (self.progress)(message);
    }
    /// Dosyayı parça parça kopyalar; her parçada iptal denetlenir.
    fn file(&mut self, from: &Path, to: &Path) -> Result<()> {
        use std::io::{Read, Write};
        self.check()?;
        let mut input = fs::File::open(from)?;
        let mut output = fs::File::create(to)?;
        let mut buffer = vec![0u8; CHUNK.min(input.metadata()?.len().max(1) as usize)];
        loop {
            self.check()?;
            let n = input.read(&mut buffer)?;
            if n == 0 {
                break;
            }
            output.write_all(&buffer[..n])?;
            self.done += n as u64;
        }
        output.sync_all()?;
        Ok(())
    }
    /// Klasörü bağlantıları izlemeden kopyalar; `skip_top` yalnız kökteki adlara uygulanır.
    fn tree(&mut self, from: &Path, to: &Path, skip_top: &[&str]) -> Result<()> {
        fs::create_dir_all(to)?;
        for entry in entries(from) {
            let name = entry.file_name();
            if skip_top.iter().any(|s| name.to_str() == Some(*s)) {
                continue;
            }
            let path = entry.path();
            if real_dir(&path) {
                self.tree(&path, &to.join(&name), &[])?;
            } else if real_file(&path) {
                self.file(&path, &to.join(&name))?;
            }
        }
        Ok(())
    }
    /// Klasörü hedef kökteki gizli hazırlık klasörüne kopyalar, bitince tek adımda yerine taşır.
    /// Aynı ad varsa "Ad (içe aktarıldı)", "Ad (içe aktarıldı 2)"… (yeniden adlandırıldı mı)
    fn folder(&mut self, from: &Path, base: &Path, parent: &Path, name: &str, skip_top: &[&str]) -> Result<bool> {
        let staging = base.join(format!("{STAGING}{}", uuid::Uuid::new_v4()));
        let result = (|| -> Result<bool> {
            self.tree(from, &staging, skip_top)?;
            self.check()?;
            fs::create_dir_all(parent)?;
            let (target, renamed) = free_name(parent, name, true);
            fs::rename(&staging, target)?;
            Ok(renamed)
        })();
        if result.is_err() {
            let _ = fs::remove_dir_all(&staging);
        }
        result
    }
    /// Tek dosya: aynı ad ve boyut varsa atlanır (false), farklıysa "ad (2).uzantı".
    fn single(&mut self, from: &Path, base: &Path, parent: &Path, name: &str) -> Result<bool> {
        let existing = parent.join(name);
        let size = fs::metadata(from)?.len();
        if fs::symlink_metadata(&existing).is_ok_and(|m| m.is_file() && m.len() == size) {
            self.done += size;
            return Ok(false);
        }
        let staging = base.join(format!("{STAGING}{}.tmp", uuid::Uuid::new_v4()));
        let result = (|| -> Result<()> {
            self.file(from, &staging)?;
            fs::create_dir_all(parent)?;
            fs::rename(&staging, free_name(parent, name, false).0)?;
            Ok(())
        })();
        if result.is_err() {
            let _ = fs::remove_file(&staging);
        }
        result.map(|()| true)
    }
}

/// Boş bir ad: klasörlerde "(içe aktarıldı N)", dosyalarda "(N)" eki.
fn free_name(parent: &Path, name: &str, folder: bool) -> (PathBuf, bool) {
    let taken = |p: &Path| fs::symlink_metadata(p).is_ok();
    let plain = parent.join(name);
    if !taken(&plain) {
        return (plain, false);
    }
    let (stem, ext) = match (folder, name.rsplit_once('.')) {
        (false, Some((stem, ext))) if !stem.is_empty() => (stem.to_owned(), format!(".{ext}")),
        _ => (name.to_owned(), String::new()),
    };
    for n in 1.. {
        let label = match (folder, n) {
            (true, 1) => format!("{stem} (içe aktarıldı){ext}"),
            (true, n) => format!("{stem} (içe aktarıldı {n}){ext}"),
            (false, n) => format!("{stem} ({}){ext}", n + 1),
        };
        let candidate = parent.join(label);
        if !taken(&candidate) {
            return (candidate, true);
        }
    }
    unreachable!()
}

/// PClient'a geçen ayarlar: tuşlar, fare, ses, FOV, dil, sohbet, arayüz ölçeği ve kaynağın sürüm satırı.
/// Görüntü/performans ayarları PClient'ın önerdiği değerlerde kalır.
fn pclient_options(source: &str) -> String {
    const EXACT: [&str; 17] = [
        "version",
        "mouseSensitivity",
        "mouseWheelSensitivity",
        "invertYMouse",
        "rawMouseInput",
        "discrete_mouse_scroll",
        "fov",
        "fovEffectScale",
        "lang",
        "autoJump",
        "toggleCrouch",
        "toggleSprint",
        "chatScale",
        "chatWidth",
        "chatOpacity",
        "chatLineSpacing",
        "guiScale",
    ];
    const PREFIX: [&str; 2] = ["key_", "soundCategory_"];
    source
        .lines()
        .filter_map(|line| {
            let (key, value) = line.split_once(':')?;
            if !(EXACT.contains(&key) || PREFIX.iter().any(|p| key.starts_with(p))) {
                return None;
            }
            // 1.13 öncesi sayısal tuş kodları var olan options.txt'ye karışırsa Minecraft tüm ayarları atar.
            if key.starts_with("key_") && !value.starts_with("key.") {
                return None;
            }
            Some(if key == "lang" { format!("lang:{}\n", value.to_lowercase()) } else { format!("{line}\n") })
        })
        .collect()
}

/// Launcher içe aktarma sırasında kapandıysa (ya da çöktüyse) kalan gizli hazırlık klasörlerini siler.
pub fn sweep_staging(root: &Path) {
    let mut bases = vec![crate::pclient::game_dir(root)];
    bases.extend(entries(&root.join("instances")).into_iter().map(|e| e.path()));
    for base in bases {
        for entry in entries(&base) {
            if entry.file_name().to_string_lossy().starts_with(STAGING) {
                let path = entry.path();
                let _ = if real_dir(&path) { fs::remove_dir_all(&path) } else { fs::remove_file(&path) };
            }
        }
    }
}

/// İçe aktarma için gereken disk alanı (tek hedef).
pub fn required_bytes(scan: &Scan, packs: bool) -> u64 {
    scan.worlds.iter().map(|w| w.bytes).sum::<u64>()
        + scan.screenshots_bytes
        + if packs { scan.packs_bytes } else { 0 }
        + 1024 * 1024
}

/// Klasörün bulunduğu sürücüdeki boş alan (klasör yoksa en yakın var olan üst klasör).
pub fn free_bytes(path: &Path) -> Option<u64> {
    let existing = path.ancestors().find(|p| p.is_dir())?;
    let mut free = 0u64;
    let name = windows::core::HSTRING::from(existing.as_os_str());
    // SAFETY: geçerli, NUL ile biten yol ve yazılabilir çıktı işaretçisi verilir.
    unsafe { windows::Win32::Storage::FileSystem::GetDiskFreeSpaceExW(&name, Some(&mut free), None, None) }.ok()?;
    Some(free)
}

/// İçe aktarmayı çalıştırır. İptalde tamamlanan öğeler kalır, yarım öğe kalmaz; özet `cancelled` ile döner.
pub fn run(
    root: &Path,
    plan: &Plan,
    profile: Option<&crate::model::Profile>,
    cancel: &std::sync::atomic::AtomicBool,
    progress: impl FnMut(String),
) -> Result<Summary> {
    let source = locate(Path::new(&plan.source))?;
    sweep_staging(root);
    let mut targets = vec![];
    if plan.pclient {
        targets.push((Kind::Pclient, crate::pclient::game_dir(root)));
    }
    if let Some(profile) = profile.filter(|p| Some(p.id) == plan.profile) {
        targets.push((Kind::Profile, crate::profiles::dir(root, profile)));
    }
    if targets.is_empty() {
        bail!("İçe aktarılacak bir hedef seçilmedi.");
    }
    let scan = scan(&source)?;
    let mut copier = Copier {
        cancel,
        progress,
        total: required_bytes(&scan, plan.packs) * targets.len() as u64,
        done: 0,
    };
    let mut summary = Summary::default();
    match copy_all(&source, &targets, plan.packs, &mut copier, &mut summary) {
        Ok(()) => Ok(summary),
        Err(e) if e.is::<Cancelled>() => {
            summary.cancelled = true;
            Ok(summary)
        }
        Err(e) => Err(e),
    }
}

fn copy_all<F: FnMut(String)>(
    source: &Path,
    targets: &[(Kind, PathBuf)],
    packs: bool,
    copier: &mut Copier<'_, F>,
    summary: &mut Summary,
) -> Result<()> {
    for (_, base) in targets {
        fs::create_dir_all(base)?;
    }
    // Ayarlar ve sunucular: küçük, önce.
    copier.check()?;
    let options = real_file(&source.join("options.txt"))
        .then(|| fs::read_to_string(source.join("options.txt")).ok())
        .flatten();
    if let Some(options) = options {
        for (kind, base) in targets {
            match kind {
                Kind::Pclient => {
                    crate::profiles::atomic_write(&base.join(PCLIENT_IMPORT_OPTIONS), pclient_options(&options).as_bytes())?
                }
                Kind::Profile if !base.join("options.txt").exists() => {
                    crate::profiles::atomic_write(&base.join("options.txt"), options.as_bytes())?
                }
                Kind::Profile => {}
            }
        }
        summary.options = true;
    }
    if real_file(&source.join("servers.dat")) {
        let bytes = fs::read(source.join("servers.dat"))?;
        match crate::nbt::server_count(&bytes) {
            Err(_) => summary.servers_unreadable = true,
            Ok(count) => {
                for (kind, base) in targets {
                    let path = base.join("servers.dat");
                    let existing = fs::read(&path).ok();
                    let added = match (kind, existing) {
                        (Kind::Profile, None) => {
                            crate::profiles::atomic_write(&path, &bytes)?;
                            count
                        }
                        (_, existing) => match crate::nbt::merge_servers(existing.as_deref(), &bytes) {
                            Ok((merged, added)) => {
                                crate::profiles::atomic_write(&path, &merged)?;
                                added
                            }
                            // Hedefteki liste bozuksa ona dokunulmaz.
                            Err(_) => {
                                summary.servers_unreadable = true;
                                0
                            }
                        },
                    };
                    summary.servers = summary.servers.max(added);
                }
            }
        }
    }
    let worlds = worlds(source);
    for (i, world) in worlds.iter().enumerate() {
        copier.say(format!("{} ({}/{})", world.folder, i + 1, worlds.len()));
        let mut renamed = false;
        for (_, base) in targets {
            renamed |= copier.folder(
                &source.join("saves").join(&world.folder),
                base,
                &base.join("saves"),
                &world.folder,
                &["session.lock"],
            )?;
        }
        summary.worlds += 1;
        summary.renamed += usize::from(renamed);
    }
    let shots: Vec<_> = entries(&source.join("screenshots")).into_iter().filter(|e| real_file(&e.path())).collect();
    for (i, shot) in shots.iter().enumerate() {
        if i % 20 == 0 {
            copier.say(format!("ekran görüntüleri ({}/{})", i + 1, shots.len()));
        }
        let name = shot.file_name().to_string_lossy().into_owned();
        let mut copied = false;
        for (_, base) in targets {
            copied |= copier.single(&shot.path(), base, &base.join("screenshots"), &name)?;
        }
        summary.screenshots += usize::from(copied);
    }
    if packs {
        for folder in ["resourcepacks", "shaderpacks"] {
            for entry in entries(&source.join(folder)) {
                let name = entry.file_name().to_string_lossy().into_owned();
                copier.say(name.clone());
                let path = entry.path();
                let mut copied = false;
                for (_, base) in targets {
                    let parent = base.join(folder);
                    if real_dir(&path) {
                        // Aynı adlı paket klasörü zaten varsa ikinci kopya gereksiz.
                        if !parent.join(&name).exists() {
                            copier.folder(&path, base, &parent, &name, &[])?;
                            copied = true;
                        }
                    } else if real_file(&path) {
                        copied |= copier.single(&path, base, &parent, &name)?;
                    }
                }
                summary.packs += usize::from(copied);
            }
        }
    }
    Ok(())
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

    fn profile() -> crate::model::Profile {
        crate::model::Profile {
            appearance: Default::default(),
            kind: crate::model::ProfileKind::Custom,
            id: uuid::Uuid::new_v4(),
            name: "Minecraft (içe aktarıldı)".into(),
            version: "1.21.11".into(),
            loader: Default::default(),
            loader_version: None,
        }
    }
    fn plan(source: &Path, pclient: bool, profile: Option<&crate::model::Profile>, packs: bool) -> Plan {
        Plan { source: source.to_string_lossy().into(), pclient, profile: profile.map(|p| p.id), packs }
    }
    fn source() -> PathBuf {
        let src = temp("src");
        put(&src.join("saves/World/level.dat"), b"new level");
        put(&src.join("saves/World/session.lock"), b"lock");
        put(&src.join("saves/World/region/r.0.0.mca"), &[7u8; 64]);
        put(&src.join("mods/some-mod.jar"), b"mod");
        put(&src.join("config/x.json"), b"{}");
        put(&src.join("options.txt"), b"version:3955\nfov:0.5\nkey_key.jump:key.keyboard.space\nsoundCategory_master:0.3\nrenderDistance:32\ngraphicsMode:2\nlang:tr_tr\n");
        put(&src.join("servers.dat"), &servers_dat(&["a.net", "b.net"]));
        put(&src.join("screenshots/shot.png"), &[1u8; 10]);
        put(&src.join("resourcepacks/pack.zip"), &[2u8; 10]);
        src
    }
    fn tree(dir: &Path) -> Vec<(String, u64)> {
        let mut out = vec![];
        fn walk(base: &Path, dir: &Path, out: &mut Vec<(String, u64)>) {
            for e in fs::read_dir(dir).unwrap().flatten() {
                let p = e.path();
                if p.is_dir() {
                    walk(base, &p, out);
                } else {
                    out.push((p.strip_prefix(base).unwrap().to_string_lossy().into(), p.metadata().unwrap().len()));
                }
            }
        }
        walk(dir, dir, &mut out);
        out.sort();
        out
    }
    fn staging_left(dir: &Path) -> bool {
        tree(dir).iter().any(|(p, _)| p.contains(".patron-import-"))
            || fs::read_dir(dir).unwrap().flatten().any(|e| e.file_name().to_string_lossy().starts_with(".patron-import-"))
    }

    #[test]
    fn world_copy_never_overwrites_existing() {
        let (src, root) = (source(), temp("root"));
        let game = crate::pclient::game_dir(&root);
        put(&game.join("saves/World/level.dat"), b"old level");
        let never = std::sync::atomic::AtomicBool::new(false);
        let first = run(&root, &plan(&src, true, None, false), None, &never, |_| {}).unwrap();
        assert_eq!((first.worlds, first.renamed), (1, 1));
        run(&root, &plan(&src, true, None, false), None, &never, |_| {}).unwrap();
        assert_eq!(fs::read(game.join("saves/World/level.dat")).unwrap(), b"old level");
        assert_eq!(fs::read(game.join("saves/World (içe aktarıldı)/level.dat")).unwrap(), b"new level");
        assert_eq!(fs::read(game.join("saves/World (içe aktarıldı 2)/level.dat")).unwrap(), b"new level");
        assert!(!staging_left(&game));
        fs::remove_dir_all(src).unwrap();
        fs::remove_dir_all(root).unwrap();
    }

    #[test]
    fn session_lock_mods_and_config_are_not_copied() {
        let (src, root) = (source(), temp("root"));
        let p = profile();
        let never = std::sync::atomic::AtomicBool::new(false);
        run(&root, &plan(&src, true, Some(&p), true), Some(&p), &never, |_| {}).unwrap();
        for base in [crate::pclient::game_dir(&root), crate::profiles::dir(&root, &p)] {
            assert!(base.join("saves/World/region/r.0.0.mca").is_file());
            assert!(!base.join("saves/World/session.lock").exists());
            assert!(!base.join("mods/some-mod.jar").exists());
            assert!(!base.join("config/x.json").exists());
            assert!(base.join("resourcepacks/pack.zip").is_file());
        }
        fs::remove_dir_all(src).unwrap();
        fs::remove_dir_all(root).unwrap();
    }

    #[test]
    fn cancel_leaves_no_staging_folder() {
        let (src, root) = (source(), temp("root"));
        let cancel = std::sync::atomic::AtomicBool::new(false);
        let summary = run(&root, &plan(&src, true, None, false), None, &cancel, |message| {
            if message.contains("World") {
                cancel.store(true, std::sync::atomic::Ordering::Relaxed);
            }
        })
        .unwrap();
        let game = crate::pclient::game_dir(&root);
        assert!(summary.cancelled);
        assert_eq!(summary.worlds, 0);
        assert!(!game.join("saves/World").exists());
        assert!(!staging_left(&game));
        fs::remove_dir_all(src).unwrap();
        fs::remove_dir_all(root).unwrap();
    }

    #[test]
    fn screenshot_same_size_is_skipped_different_is_renamed() {
        let (src, root) = (source(), temp("root"));
        let game = crate::pclient::game_dir(&root);
        put(&game.join("screenshots/shot.png"), &[1u8; 10]);
        let never = std::sync::atomic::AtomicBool::new(false);
        let first = run(&root, &plan(&src, true, None, false), None, &never, |_| {}).unwrap();
        assert_eq!(first.screenshots, 0);
        put(&game.join("screenshots/shot.png"), &[9u8; 3]);
        let second = run(&root, &plan(&src, true, None, false), None, &never, |_| {}).unwrap();
        assert_eq!(second.screenshots, 1);
        assert_eq!(fs::read(game.join("screenshots/shot.png")).unwrap(), [9u8; 3]);
        assert_eq!(fs::read(game.join("screenshots/shot (2).png")).unwrap(), [1u8; 10]);
        fs::remove_dir_all(src).unwrap();
        fs::remove_dir_all(root).unwrap();
    }

    #[test]
    fn pclient_options_filtered() {
        let out = pclient_options("version:3955\nfov:0.5\nkey_key.jump:key.keyboard.space\nsoundCategory_master:0.3\nrenderDistance:32\ngraphicsMode:2\nlang:tr_tr\nfovEffectScale:1.0\n");
        assert_eq!(
            out,
            "version:3955\nfov:0.5\nkey_key.jump:key.keyboard.space\nsoundCategory_master:0.3\nlang:tr_tr\nfovEffectScale:1.0\n"
        );
    }

    #[test]
    fn legacy_numeric_keys_are_not_staged_for_pclient() {
        let out = pclient_options("version:1343\nkey_key.attack:-100\nkey_key.jump:57\nkey_key.drop:key.keyboard.q\nlang:TR_tr\n");
        assert_eq!(out, "version:1343\nkey_key.drop:key.keyboard.q\nlang:tr_tr\n");
    }

    #[test]
    fn sweep_removes_staging_left_by_a_closed_launcher() {
        let root = temp("sweep");
        let p = profile();
        let game = crate::pclient::game_dir(&root);
        let instance = crate::profiles::dir(&root, &p);
        put(&game.join(".patron-import-dead/level.dat"), b"half");
        put(&game.join(".patron-import-dead2.tmp"), b"half");
        put(&instance.join(".patron-import-dead/level.dat"), b"half");
        put(&game.join("saves/World/level.dat"), b"keep");
        sweep_staging(&root);
        assert!(!staging_left(&game) && !staging_left(&instance));
        assert!(game.join("saves/World/level.dat").is_file());
        fs::remove_dir_all(root).unwrap();
    }

    #[test]
    fn junctioned_minecraft_folder_is_imported() {
        let (real, parent) = (source(), temp("junction"));
        let link = parent.join(".minecraft");
        let made = std::process::Command::new("cmd")
            .args(["/c", "mklink", "/J"])
            .arg(&link)
            .arg(&real)
            .output()
            .unwrap();
        assert!(made.status.success());
        assert_eq!(scan(&locate(&parent).unwrap()).unwrap().worlds.len(), 1);
        let root = temp("root");
        let never = std::sync::atomic::AtomicBool::new(false);
        let summary = run(&root, &plan(&link, true, None, false), None, &never, |_| {}).unwrap();
        assert_eq!(summary.worlds, 1);
        fs::remove_dir(&link).unwrap();
        fs::remove_dir_all(parent).unwrap();
        fs::remove_dir_all(real).unwrap();
        fs::remove_dir_all(root).unwrap();
    }

    #[test]
    fn profile_target_gets_full_options_and_servers() {
        let (src, root) = (source(), temp("root"));
        let p = profile();
        let never = std::sync::atomic::AtomicBool::new(false);
        let summary = run(&root, &plan(&src, false, Some(&p), false), Some(&p), &never, |_| {}).unwrap();
        let base = crate::profiles::dir(&root, &p);
        assert_eq!(fs::read(base.join("options.txt")).unwrap(), fs::read(src.join("options.txt")).unwrap());
        assert_eq!(fs::read(base.join("servers.dat")).unwrap(), fs::read(src.join("servers.dat")).unwrap());
        assert!(!crate::pclient::game_dir(&root).exists());
        assert_eq!((summary.servers, summary.options, summary.worlds), (2, true, 1));
        fs::remove_dir_all(src).unwrap();
        fs::remove_dir_all(root).unwrap();
    }

    #[test]
    fn pclient_servers_are_merged_and_options_staged() {
        let (src, root) = (source(), temp("root"));
        let game = crate::pclient::game_dir(&root);
        put(&game.join("servers.dat"), &servers_dat(&["A.net:25565", "mine.net"]));
        put(&game.join("options.txt"), b"renderDistance:12\n");
        let never = std::sync::atomic::AtomicBool::new(false);
        let summary = run(&root, &plan(&src, true, None, false), None, &never, |_| {}).unwrap();
        assert_eq!(summary.servers, 1);
        assert_eq!(crate::nbt::server_count(&fs::read(game.join("servers.dat")).unwrap()).unwrap(), 3);
        assert_eq!(fs::read(game.join("options.txt")).unwrap(), b"renderDistance:12\n");
        let staged = fs::read_to_string(game.join(PCLIENT_IMPORT_OPTIONS)).unwrap();
        assert!(staged.contains("key_key.jump:key.keyboard.space") && !staged.contains("renderDistance"));
        fs::remove_dir_all(src).unwrap();
        fs::remove_dir_all(root).unwrap();
    }

    #[test]
    fn bad_servers_file_does_not_stop_import() {
        let (src, root) = (source(), temp("root"));
        put(&src.join("servers.dat"), b"broken");
        let p = profile();
        let never = std::sync::atomic::AtomicBool::new(false);
        let summary = run(&root, &plan(&src, true, Some(&p), false), Some(&p), &never, |_| {}).unwrap();
        assert!(summary.servers_unreadable);
        assert_eq!(summary.worlds, 1);
        assert!(!crate::profiles::dir(&root, &p).join("servers.dat").exists());
        fs::remove_dir_all(src).unwrap();
        fs::remove_dir_all(root).unwrap();
    }

    #[test]
    fn source_is_unchanged() {
        let (src, root) = (source(), temp("root"));
        let before = tree(&src);
        let p = profile();
        let never = std::sync::atomic::AtomicBool::new(false);
        run(&root, &plan(&src, true, Some(&p), true), Some(&p), &never, |_| {}).unwrap();
        assert_eq!(tree(&src), before);
        fs::remove_dir_all(src).unwrap();
        fs::remove_dir_all(root).unwrap();
    }

    #[test]
    fn required_bytes_counts_packs_only_when_chosen() {
        let src = source();
        let scan = scan(&src).unwrap();
        let without = required_bytes(&scan, false);
        assert_eq!(required_bytes(&scan, true), without + 10);
        assert!(free_bytes(&src.join("does/not/exist")).is_some_and(|b| b > 0));
        fs::remove_dir_all(src).unwrap();
    }

    /// Elle: gerçek `.minecraft`'ı geçici bir köke aktarır; kaynakta hiçbir dosyanın değişmediğini doğrular.
    #[test]
    #[ignore]
    fn real_minecraft_dry_run() {
        let Some(src) = default_source() else { return };
        fn stamp(dir: &Path, out: &mut Vec<(PathBuf, u64, std::time::SystemTime)>) {
            for e in entries(dir) {
                let p = e.path();
                if real_dir(&p) {
                    stamp(&p, out);
                } else if let Ok(m) = fs::symlink_metadata(&p) {
                    out.push((p, m.len(), m.modified().unwrap()));
                }
            }
        }
        let mut before = vec![];
        stamp(&src, &mut before);
        let scan = scan(&src).unwrap();
        println!("tarama: {} dünya, {} sunucu, ayarlar {}, {} ekran görüntüsü, son sürüm {:?}", scan.worlds.len(), scan.servers, scan.options, scan.screenshots, scan.last_version);
        let root = temp("real");
        let p = profile();
        let never = std::sync::atomic::AtomicBool::new(false);
        let started = std::time::Instant::now();
        let summary = run(&root, &plan(&src, true, Some(&p), false), Some(&p), &never, |_| {}).unwrap();
        println!("özet: {summary:?} · {:.1} sn", started.elapsed().as_secs_f32());
        let staged = fs::read_to_string(crate::pclient::game_dir(&root).join(PCLIENT_IMPORT_OPTIONS)).unwrap();
        println!("PClient'a geçen ayar satırı: {}", staged.lines().count());
        assert_eq!(summary.worlds, scan.worlds.len());
        let mut after = vec![];
        stamp(&src, &mut after);
        assert_eq!(before, after, "kaynak değişmemeli");
        fs::remove_dir_all(root).unwrap();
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
