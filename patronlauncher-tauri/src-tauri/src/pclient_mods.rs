//! PClient'ın oyun içinden kurulan modları. PClient oyun klasörü bütün Minecraft sürümlerinde ortak
//! olduğundan modlar sürüm başına ayrı bir depoda (`pclient/mods/<sürüm>/`, `mods.rs` düzeni) tutulur
//! ve oyun açılırken yalnızca o sürümünkiler `PatronMod-` önekiyle oyun klasörüne kopyalanır.
use anyhow::Result;
use std::{
    collections::{BTreeSet, HashMap},
    fs,
    path::{Path, PathBuf},
    sync::{Mutex, MutexGuard},
};

/// Oyun klasörüne kopyalanan depo modlarının öneki; bu önek dışındaki dosyalara dokunulmaz.
pub const PREFIX: &str = "PatronMod-";

/// Depoyu değiştiren işler (kurma, kaldırma, açıp kapatma, eşitleme) sırayla çalışır: oyundan aynı
/// anda gelen iki istek birbirinin manifestini ezmesin.
static STORE: Mutex<()> = Mutex::new(());

fn lock() -> MutexGuard<'static, ()> {
    STORE.lock().unwrap_or_else(|poisoned| poisoned.into_inner())
}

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
/// `PatronMod-` dosyaları silinir. Depo bozuksa ya da bir dosyası eksikse oyun yine açılır: sorun
/// günlüğe yazılır, bozuk depoda oyun klasörüne dokunulmaz, eksik dosya atlanır.
pub fn sync(root: &Path, mc: &str) -> Result<()> {
    let _guard = lock();
    let mods = crate::pclient::game_dir(root).join("mods");
    fs::create_dir_all(&mods)?;
    let wanted = match wanted(root, mc) {
        Ok(wanted) => wanted,
        Err(error) => {
            eprintln!("PClient mod deposu okunamadı ({mc}): {error:#}");
            return Ok(());
        }
    };
    for name in synced(root)? {
        if !wanted.iter().any(|(n, _)| *n == name) {
            if let Err(error) = fs::remove_file(mods.join(&name)) {
                eprintln!("PClient modu kaldırılamadı ({name}): {error:#}");
            }
        }
    }
    for (name, from) in wanted {
        let bytes = match fs::read(&from) {
            Ok(bytes) => bytes,
            Err(error) => {
                eprintln!("PClient mod dosyası okunamadı ({}): {error:#}", from.display());
                continue;
            }
        };
        let target = mods.join(&name);
        if fs::read(&target).ok().as_deref() != Some(bytes.as_slice()) {
            if let Err(error) = crate::profiles::atomic_write(&target, &bytes) {
                eprintln!("PClient modu kopyalanamadı ({name}): {error:#}");
            }
        }
    }
    Ok(())
}

/// Bir mod dosyasının bu oyuna neden kurulamayacağı.
#[derive(Debug, Clone, PartialEq, Eq)]
pub enum Refusal {
    /// Fabric modu değil ya da `fabric.mod.json` okunamıyor.
    NotFabric,
    Minecraft,
    Loader,
    Java,
    /// Kurulu bir modla (kimliği) çakışıyor.
    Breaks(String),
    /// Kurulu bir modun (kimliği) başka bir sürümünü istiyor.
    Requires(String),
    /// Aynı Fabric kimliğiyle bir mod zaten kurulu (ör. performans paketindeki Sodium).
    Duplicate(String),
}

impl std::fmt::Display for Refusal {
    fn fmt(&self, f: &mut std::fmt::Formatter<'_>) -> std::fmt::Result {
        match self {
            Refusal::NotFabric => f.write_str("Bu dosya bir Fabric modu değil."),
            Refusal::Minecraft => f.write_str("Bu mod bu Minecraft sürümüyle çalışmıyor."),
            Refusal::Loader => f.write_str("Bu mod daha yeni bir Fabric Loader istiyor."),
            Refusal::Java => f.write_str("Bu mod daha yeni bir Java sürümü istiyor."),
            Refusal::Breaks(id) => write!(f, "Bu mod kurulu \"{id}\" moduyla çakışıyor."),
            Refusal::Requires(id) => write!(f, "Bu mod \"{id}\" modunun başka bir sürümünü istiyor."),
            Refusal::Duplicate(id) => write!(f, "Bu mod (\"{id}\") zaten kurulu."),
        }
    }
}

impl std::error::Error for Refusal {}

/// Fabric Loader'ın oyunu açarken reddedeceği bir durum var mı: Minecraft, Loader ve Java sürümü,
/// `present` içindeki (kimlik, sürüm) modlarıyla bağımlılık sürümleri ve `breaks` çakışmaları.
/// Bilinmeyen bağımlılık kimlikleri (ör. Fabric API'nin iç modülleri) reddedilmez.
pub fn check(jar: &Path, mc: &str, loader: &str, java: u32, present: &[(String, String)]) -> Result<(), Refusal> {
    use crate::pclient::any_constraint;
    let meta = crate::pclient::fabric_meta(jar).map_err(|_| Refusal::NotFabric)?;
    let java = java.to_string();
    for (id, rule) in &meta.depends {
        let (have, refusal) = match id.as_str() {
            "minecraft" => (mc, Refusal::Minecraft),
            "fabricloader" => (loader, Refusal::Loader),
            "java" => (java.as_str(), Refusal::Java),
            other => match present.iter().find(|(p, _)| p == other) {
                Some((_, version)) => (version.as_str(), Refusal::Requires(other.to_string())),
                None => continue,
            },
        };
        if any_constraint(Some(rule), have) == Some(false) {
            return Err(refusal);
        }
    }
    for (id, rule) in &meta.breaks {
        if let Some((_, version)) = present.iter().find(|(p, _)| p == id) {
            if any_constraint(Some(rule), version) == Some(true) {
                return Err(Refusal::Breaks(id.clone()));
            }
        }
    }
    Ok(())
}

/// Kurulu bir mod: Fabric kimliği, sürümü ve çakıştığını bildirdiği modlar.
struct Installed {
    id: String,
    version: String,
    breaks: HashMap<String, serde_json::Value>,
}

/// Depodaki ve oyun klasöründeki (PClient, performans paketi, elle eklenen) modlar; `skip` hariç.
fn present(root: &Path, mc: &str, skip: &[PathBuf]) -> Vec<Installed> {
    let mut jars: Vec<PathBuf> = wanted(root, mc).unwrap_or_default().into_iter().map(|(_, p)| p).collect();
    if let Ok(entries) = fs::read_dir(crate::pclient::game_dir(root).join("mods")) {
        for entry in entries.flatten() {
            let name = entry.file_name().to_string_lossy().to_string();
            if name.ends_with(".jar") && !name.starts_with(PREFIX) {
                jars.push(entry.path());
            }
        }
    }
    jars.iter()
        .filter(|p| !skip.contains(p))
        .filter_map(|p| crate::pclient::fabric_meta(p).ok())
        .map(|m| Installed { id: m.id, version: m.version, breaks: m.breaks })
        .collect()
}

/// Kurulu bir modun `breaks` listesi yeni modu kapsıyorsa o modun kimliği (Fabric her iki yönü de denetler).
fn broken_by(installed: &[Installed], id: &str, version: &str) -> Option<String> {
    installed
        .iter()
        .find(|p| crate::pclient::any_constraint(p.breaks.get(id), version) == Some(true))
        .map(|p| p.id.clone())
}

/// Bu kurulumun eklediği dosyaları siler ve manifesti kurulum öncesine döndürür.
fn roll_back(dir: &Path, added: &[PathBuf], before: &[u8]) -> Result<()> {
    for path in added {
        let _ = fs::remove_file(path);
    }
    let lock = dir.join("mods.lock.json");
    if before.is_empty() {
        let _ = fs::remove_file(&lock);
        Ok(())
    } else {
        crate::profiles::atomic_write(&lock, before)
    }
}

/// Modu (ve gerekli bağımlılıklarını) depoya kurar. Oyunda zaten bulunan bir bağımlılık (ör. bir
/// Sodium eklentisi için performans paketindeki Sodium) ikinci kez kurulmaz; seçilen modun kendisi
/// zaten kuruluysa ya da eklenen bir dosya `check`'ten geçmezse bu kurulumun hiçbir dosyası kalmaz.
/// Depoda kalan yeni dosyaların adlarını döndürür.
pub(crate) fn install_from(
    root: &Path,
    profile: &crate::model::Profile,
    source: &mut impl crate::modrinth::Source,
    project: &str,
    version: Option<&str>,
    java: u32,
    fetch: impl FnMut(&crate::performance::File, &Path) -> Result<()>,
) -> Result<Vec<String>> {
    let _guard = lock();
    let mc = profile.version.as_str();
    let dir = store(root, mc);
    fs::create_dir_all(dir.join("mods"))?;
    let before = crate::mods::raw(&dir)?;
    let plan = crate::mods::resolve_selected(source, profile, &dir, &[project.to_string()], version)?;
    crate::mods::install_with(&dir, profile, &plan, &std::sync::atomic::AtomicBool::new(false), fetch)?;
    let added: Vec<PathBuf> = plan.entries.iter().map(|e| dir.join("mods").join(&e.filename)).collect();
    let installed = present(root, mc, &added);
    let refuse = |file: &Path, refusal: Refusal| -> anyhow::Error {
        if let Err(error) = roll_back(&dir, &added, &before) {
            return error.context("Mod kurulumu geri alınamadı");
        }
        let name = file.file_name().unwrap_or_default().to_string_lossy().to_string();
        anyhow::anyhow!("{name}: {refusal}")
    };

    // Oyunda zaten olan bağımlılıklar depodan çıkarılır; seçilen mod zaten varsa kurulum reddedilir.
    let mut kept = Vec::new();
    let mut dropped = Vec::new();
    for (entry, file) in plan.entries.iter().zip(&added) {
        let meta = match crate::pclient::fabric_meta(file) {
            Ok(meta) => meta,
            Err(_) => return Err(refuse(file, Refusal::NotFabric)),
        };
        if installed.iter().any(|p| p.id == meta.id) {
            if entry.project_id == project {
                return Err(refuse(file, Refusal::Duplicate(meta.id)));
            }
            dropped.push(entry.filename.clone());
        } else {
            kept.push((file.clone(), meta));
        }
    }
    if !dropped.is_empty() {
        let mut manifest = crate::mods::read(&dir)?;
        manifest.entries.retain(|e| !dropped.contains(&e.filename));
        for name in &dropped {
            let _ = fs::remove_file(dir.join("mods").join(name));
        }
        crate::profiles::atomic_write(&dir.join("mods.lock.json"), &serde_json::to_vec_pretty(&manifest)?)?;
    }

    // Yeni dosyalar birbirini de görür: bağımlılığın sürümü ana modun koşuluna uymalı.
    let mut versions: Vec<(String, String)> = installed.iter().map(|p| (p.id.clone(), p.version.clone())).collect();
    versions.extend(kept.iter().map(|(_, m)| (m.id.clone(), m.version.clone())));
    let loader = profile.loader_version.as_deref().unwrap_or("");
    for (file, meta) in &kept {
        let visible: Vec<_> = versions.iter().filter(|(id, _)| *id != meta.id).cloned().collect();
        if let Err(refusal) = check(file, mc, loader, java, &visible) {
            return Err(refuse(file, refusal));
        }
        if let Some(by) = broken_by(&installed, &meta.id, &meta.version) {
            return Err(refuse(file, Refusal::Breaks(by)));
        }
    }
    Ok(kept.iter().map(|(file, _)| file.file_name().unwrap_or_default().to_string_lossy().to_string()).collect())
}

/// Modrinth'ten kurar (dosyalar CDN'den iner, boyut ve SHA-512 doğrulanır).
pub fn install(root: &Path, mc: &str, project: &str, version: Option<&str>, java: u32) -> Result<Vec<String>> {
    let profile = crate::pclient::profile_for(root, mc)?;
    let client = crate::performance::client(true)?;
    install_from(root, &profile, &mut crate::modrinth::Api, project, version, java, |f, target| {
        let response = client.get(&f.url).send()?.error_for_status()?;
        crate::performance::receive(response, f, target, &std::sync::atomic::AtomicBool::new(false), |_| {})
    })
}

/// Depodan kaldırır (yalnızca başka modun gerekmediği bağımlılıklarla birlikte).
pub fn remove(root: &Path, mc: &str, id: &str) -> Result<()> {
    let _guard = lock();
    crate::mods::remove(&store(root, mc), id, true)
}

/// Depodaki modu açar ya da kapatır.
pub fn toggle(root: &Path, mc: &str, id: &str, enabled: bool) -> Result<()> {
    let _guard = lock();
    crate::mods::toggle(&store(root, mc), id, enabled)
}

/// Oyun içi liste: depodaki modlar ve bekleyen değişiklik sayısı.
pub fn listing(root: &Path, mc: &str) -> Result<serde_json::Value> {
    let dir = store(root, mc);
    let entries = if dir.join("mods.lock.json").is_file() { crate::mods::read(&dir)?.entries } else { vec![] };
    let mods: Vec<_> = entries
        .iter()
        .map(|e| serde_json::json!({ "id": e.project_id, "filename": e.filename, "enabled": e.enabled, "user_selected": e.user_selected }))
        .collect();
    Ok(serde_json::json!({ "mods": mods, "pending": pending(root, mc)? }))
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

    fn jar(dir: &Path, meta: serde_json::Value) -> PathBuf {
        let path = dir.join(format!("{}.jar", meta["id"].as_str().unwrap()));
        fs::write(&path, jar_bytes(meta)).unwrap();
        path
    }

    fn jar_bytes(meta: serde_json::Value) -> Vec<u8> {
        use std::io::Write;
        let mut out = std::io::Cursor::new(Vec::new());
        let mut zip = zip::ZipWriter::new(&mut out);
        zip.start_file("fabric.mod.json", zip::write::SimpleFileOptions::default()).unwrap();
        zip.write_all(meta.to_string().as_bytes()).unwrap();
        zip.finish().unwrap();
        out.into_inner()
    }

    fn meta(id: &str, depends: serde_json::Value, breaks: serde_json::Value) -> serde_json::Value {
        serde_json::json!({ "schemaVersion": 1, "id": id, "version": "1.0.0", "depends": depends, "breaks": breaks })
    }

    #[test]
    fn check_rejects_wrong_minecraft() {
        let root = temp();
        let file = jar(&root, meta("zoomy", serde_json::json!({ "minecraft": "~1.21.11" }), serde_json::json!({})));
        assert_eq!(check(&file, "26.3", "0.18.4", 25, &[]), Err(Refusal::Minecraft));
        fs::remove_dir_all(root).unwrap();
    }

    #[test]
    fn check_rejects_new_java() {
        let root = temp();
        let file = jar(&root, meta("newjava", serde_json::json!({ "java": ">=25" }), serde_json::json!({})));
        assert_eq!(check(&file, "1.21.11", "0.18.4", 21, &[]), Err(Refusal::Java));
        fs::remove_dir_all(root).unwrap();
    }

    #[test]
    fn check_rejects_breaks() {
        let root = temp();
        let file = jar(&root, meta("rival", serde_json::json!({}), serde_json::json!({ "sodium": "*" })));
        let present = [("sodium".to_string(), "0.8.14".to_string())];
        assert_eq!(check(&file, "1.21.11", "0.18.4", 21, &present), Err(Refusal::Breaks("sodium".into())));
        fs::remove_dir_all(root).unwrap();
    }

    #[test]
    fn check_accepts_matching_jar() {
        let root = temp();
        let depends = serde_json::json!({
            "minecraft": ">=1.21.9 <1.22", "fabricloader": ">=0.16", "java": ">=21", "fabric-api": "*", "fabric-key-binding-api-v1": "*"
        });
        let file = jar(&root, meta("good", depends, serde_json::json!({})));
        let present = [("fabric-api".to_string(), "0.140.0".to_string())];
        assert_eq!(check(&file, "1.21.11", "0.18.4", 21, &present), Ok(()));
        fs::remove_dir_all(root).unwrap();
    }

    struct Fake(Vec<crate::modrinth::Version>);
    impl crate::modrinth::Source for Fake {
        fn versions(&mut self, id: &str) -> Result<Vec<crate::modrinth::Version>> {
            Ok(self.0.iter().filter(|v| v.project_id == id).cloned().collect())
        }
        fn version(&mut self, id: &str) -> Result<crate::modrinth::Version> {
            self.0.iter().find(|v| v.id == id).cloned().ok_or_else(|| anyhow::anyhow!("yok"))
        }
    }

    fn version(id: &str, bytes: &[u8], dep: Option<&str>) -> crate::modrinth::Version {
        let sha = format!("{:x}", <sha2::Sha512 as sha2::Digest>::digest(bytes));
        let deps = dep
            .map(|d| vec![serde_json::json!({ "project_id": d, "version_id": null, "file_name": null, "dependency_type": "required" })])
            .unwrap_or_default();
        serde_json::from_value(serde_json::json!({
            "id": format!("{id}v"), "project_id": id, "version_number": "1", "version_type": "release",
            "date_published": "2026-11-03", "game_versions": ["1.21.11"], "loaders": ["fabric"],
            "files": [{ "filename": format!("{id}.jar"), "url": format!("https://cdn.modrinth.com/{id}.jar"),
                "size": bytes.len(), "primary": true, "hashes": { "sha512": sha } }],
            "dependencies": deps
        }))
        .unwrap()
    }

    fn profile() -> crate::model::Profile {
        crate::model::Profile {
            appearance: Default::default(),
            kind: crate::model::ProfileKind::Custom,
            id: crate::pclient::PROFILE_ID,
            name: "PClient".into(),
            version: "1.21.11".into(),
            loader: crate::model::Loader::Fabric,
            loader_version: Some("0.18.4".into()),
        }
    }

    #[test]
    fn failed_check_rolls_back_the_whole_install() {
        let root = temp();
        let p = profile();
        put(&root, "1.21.11", vec![entry("kept.jar", true)]);
        let before_manifest = fs::read(store(&root, "1.21.11").join("mods.lock.json")).unwrap();
        let main = jar_bytes(meta("mainmod", serde_json::json!({ "minecraft": "1.21.11" }), serde_json::json!({})));
        let lib = jar_bytes(meta("badlib", serde_json::json!({ "minecraft": "26.3" }), serde_json::json!({})));
        let mut source = Fake(vec![version("mainmod", &main, Some("badlib")), version("badlib", &lib, None)]);
        let files = [("mainmod.jar", main.clone()), ("badlib.jar", lib.clone())];
        let error = install_from(&root, &p, &mut source, "mainmod", None, 21, |f, target| {
            let bytes = &files.iter().find(|(n, _)| *n == f.filename).unwrap().1;
            fs::write(target, bytes)?;
            Ok(())
        })
        .unwrap_err();
        assert!(error.to_string().contains("Minecraft"), "{error:#}");
        let dir = store(&root, "1.21.11");
        assert_eq!(fs::read(dir.join("mods.lock.json")).unwrap(), before_manifest);
        let mut left: Vec<_> = fs::read_dir(dir.join("mods")).unwrap().map(|e| e.unwrap().file_name()).collect();
        left.sort();
        assert_eq!(left, vec![std::ffi::OsString::from("kept.jar")]);
        fs::remove_dir_all(root).unwrap();
    }

    fn put_game_jar(root: &Path, name: &str, meta: serde_json::Value) {
        fs::create_dir_all(game_mods(root)).unwrap();
        fs::write(game_mods(root).join(name), jar_bytes(meta)).unwrap();
    }

    fn serve(files: Vec<(&'static str, Vec<u8>)>) -> impl FnMut(&crate::performance::File, &Path) -> Result<()> {
        move |f, target| {
            fs::write(target, &files.iter().find(|(n, _)| *n == f.filename).unwrap().1)?;
            Ok(())
        }
    }

    #[test]
    fn dependency_already_provided_is_skipped() {
        let root = temp();
        let p = profile();
        put_game_jar(&root, "PatronPerf-sodium.jar", meta("sodium", serde_json::json!({}), serde_json::json!({})));
        let main = jar_bytes(meta("addon", serde_json::json!({ "sodium": "*" }), serde_json::json!({})));
        let dep = jar_bytes(meta("sodium", serde_json::json!({}), serde_json::json!({})));
        let mut source = Fake(vec![version("addon", &main, Some("sodiumproj")), version("sodiumproj", &dep, None)]);
        let added = install_from(&root, &p, &mut source, "addon", None, 21, serve(vec![("addon.jar", main), ("sodiumproj.jar", dep)])).unwrap();
        assert_eq!(added, vec!["addon.jar".to_string()]);
        let dir = store(&root, "1.21.11");
        assert!(!dir.join("mods").join("sodiumproj.jar").exists());
        let names: Vec<_> = crate::mods::read(&dir).unwrap().entries.into_iter().map(|e| e.filename).collect();
        assert_eq!(names, vec!["addon.jar".to_string()]);
        fs::remove_dir_all(root).unwrap();
    }

    #[test]
    fn duplicate_of_an_installed_mod_is_refused() {
        let root = temp();
        let p = profile();
        put_game_jar(&root, "PatronPerf-sodium.jar", meta("sodium", serde_json::json!({}), serde_json::json!({})));
        let dup = jar_bytes(meta("sodium", serde_json::json!({}), serde_json::json!({})));
        let mut source = Fake(vec![version("sodiumproj", &dup, None)]);
        let error = install_from(&root, &p, &mut source, "sodiumproj", None, 21, serve(vec![("sodiumproj.jar", dup)])).unwrap_err();
        assert!(error.to_string().contains("zaten kurulu"), "{error:#}");
        assert!(!store(&root, "1.21.11").join("mods").join("sodiumproj.jar").exists());
        fs::remove_dir_all(root).unwrap();
    }

    #[test]
    fn present_mod_that_breaks_the_new_one_is_refused() {
        let root = temp();
        let p = profile();
        put_game_jar(&root, "PatronPerf-sodium.jar", meta("sodium", serde_json::json!({}), serde_json::json!({ "optifabric": "*" })));
        let bad = jar_bytes(meta("optifabric", serde_json::json!({}), serde_json::json!({})));
        let mut source = Fake(vec![version("optiproj", &bad, None)]);
        let error = install_from(&root, &p, &mut source, "optiproj", None, 21, serve(vec![("optiproj.jar", bad)])).unwrap_err();
        assert!(error.to_string().contains("sodium"), "{error:#}");
        fs::remove_dir_all(root).unwrap();
    }

    #[test]
    fn concurrent_installs_keep_both_mods() {
        let root = temp();
        let a = jar_bytes(meta("moda", serde_json::json!({}), serde_json::json!({})));
        let b = jar_bytes(meta("modb", serde_json::json!({}), serde_json::json!({})));
        let run = |project: &'static str, bytes: Vec<u8>, root: PathBuf| {
            std::thread::spawn(move || {
                let mut source = Fake(vec![version(project, &bytes, None)]);
                let file = format!("{project}.jar");
                install_from(&root, &profile(), &mut source, project, None, 21, move |f, target| {
                    assert_eq!(f.filename, file);
                    std::thread::sleep(std::time::Duration::from_millis(150));
                    fs::write(target, &bytes)?;
                    Ok(())
                })
            })
        };
        let first = run("moda", a, root.clone());
        let second = run("modb", b, root.clone());
        first.join().unwrap().unwrap();
        second.join().unwrap().unwrap();
        let mut names: Vec<_> = crate::mods::read(&store(&root, "1.21.11")).unwrap().entries.into_iter().map(|e| e.filename).collect();
        names.sort();
        assert_eq!(names, vec!["moda.jar".to_string(), "modb.jar".to_string()]);
        fs::remove_dir_all(root).unwrap();
    }

    #[test]
    fn sync_survives_a_broken_store() {
        let root = temp();
        put(&root, "26.3", vec![entry("a.jar", true), entry("gone.jar", true)]);
        fs::remove_file(store(&root, "26.3").join("mods").join("gone.jar")).unwrap();
        sync(&root, "26.3").unwrap();
        assert!(game_mods(&root).join("PatronMod-a.jar").is_file());
        fs::write(store(&root, "1.21.11").join("mods.lock.json"), b"not json").unwrap_or_else(|_| {
            fs::create_dir_all(store(&root, "1.21.11")).unwrap();
            fs::write(store(&root, "1.21.11").join("mods.lock.json"), b"not json").unwrap();
        });
        sync(&root, "1.21.11").unwrap();
        fs::remove_dir_all(root).unwrap();
    }

    #[test]
    fn install_adds_the_mod_and_its_dependency() {
        let root = temp();
        let p = profile();
        let main = jar_bytes(meta("mainmod", serde_json::json!({ "minecraft": "1.21.11", "libmod": "*" }), serde_json::json!({})));
        let lib = jar_bytes(meta("libmod", serde_json::json!({}), serde_json::json!({})));
        let mut source = Fake(vec![version("mainmod", &main, Some("libmod")), version("libmod", &lib, None)]);
        let files = [("mainmod.jar", main.clone()), ("libmod.jar", lib.clone())];
        let mut added = install_from(&root, &p, &mut source, "mainmod", None, 21, |f, target| {
            fs::write(target, &files.iter().find(|(n, _)| *n == f.filename).unwrap().1)?;
            Ok(())
        })
        .unwrap();
        added.sort();
        assert_eq!(added, vec!["libmod.jar".to_string(), "mainmod.jar".to_string()]);
        assert_eq!(pending(&root, "1.21.11").unwrap(), 2);
        fs::remove_dir_all(root).unwrap();
    }

    /// Gerçek Modrinth: Mod Menu bağımlılıklarıyla iner ve uyumluluk denetiminden geçer; 26.3 için
    /// yazılmış bir sürümün 1.21.11'e kurulması reddedilir. `cargo test -- --ignored live_` ile çalışır.
    #[test]
    #[ignore]
    fn live_install_mod_menu_and_refuse_wrong_version() {
        let root = temp();
        let added = install(&root, "1.21.11", "mOgUt4GM", None, 21).unwrap();
        assert!(added.iter().any(|f| f.to_lowercase().contains("modmenu")), "{added:?}");
        sync(&root, "1.21.11").unwrap();
        assert!(fs::read_dir(game_mods(&root)).unwrap().any(|e| e.unwrap().file_name().to_string_lossy().starts_with(PREFIX)));
        let listing = listing(&root, "1.21.11").unwrap();
        assert_eq!(listing["pending"], 0);
        // Mod Menu'nün 26.3 sürümü 1.21.11 oyununa uymaz: hiçbir dosya kalmamalı.
        let versions = crate::modrinth::get("project/mOgUt4GM/version", &[("game_versions", "[\"26.3\"]".into()), ("loaders", "[\"fabric\"]".into())]).unwrap();
        if let Some(id) = versions.as_array().and_then(|v| v.first()).and_then(|v| v["id"].as_str()) {
            remove(&root, "1.21.11", "mOgUt4GM").unwrap();
            let before = fs::read(store(&root, "1.21.11").join("mods.lock.json")).ok();
            assert!(install(&root, "1.21.11", "mOgUt4GM", Some(id), 21).is_err());
            assert_eq!(fs::read(store(&root, "1.21.11").join("mods.lock.json")).ok(), before);
        }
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
