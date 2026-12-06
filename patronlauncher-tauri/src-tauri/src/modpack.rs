//! Mod paketleri (Modrinth .mrpack, CurseForge .zip): inceleme, profille uyum ve kurulum.
//!
//! Paket önce indirilip incelenir (`inspect`), oyuncunun seçtiği profille uyumu denetlenir (`check`), sonra dosyalar
//! paralel indirilip boyut ve özetleri doğrulanır, paketin `overrides` klasörü (ayarlar, kaynak paketleri) profile
//! yazılır. Tek mod kurulumunun sınırları (256 mod) paketlere uymadığı için mods.lock.json'a eklenmez.
use crate::model::{Loader, Profile};
use anyhow::{Context, Result, bail, ensure};
use serde::{Deserialize, Serialize};
use sha1::Sha1;
use sha2::{Digest, Sha512};
use std::{
    collections::{HashMap, HashSet},
    fs,
    io::{Read, Write},
    path::{Path, PathBuf},
    sync::{
        Mutex,
        atomic::{AtomicBool, AtomicUsize, Ordering},
    },
    time::{Duration, Instant, SystemTime, UNIX_EPOCH},
};
use uuid::Uuid;

const MAX_ARCHIVE: u64 = 1024 * 1024 * 1024;
const MAX_FILE: u64 = 512 * 1024 * 1024;
const MAX_TOTAL: u64 = 8 * 1024 * 1024 * 1024;
const MAX_FILES: usize = 4000;
const MAX_OVERRIDES: usize = 50_000;
const MAX_OVERRIDE_BYTES: u64 = 4 * 1024 * 1024 * 1024;
const WORKERS: usize = 6;
/// Profile kurulan paketin kaydı.
pub const RECORD: &str = ".patronlauncher-modpack.json";
/// Paket dosyalarının indirilebileceği adresler (Modrinth'in .mrpack kuralı ve CurseForge CDN'i).
const HOSTS: &[&str] = &[
    "cdn.modrinth.com",
    "github.com",
    "raw.githubusercontent.com",
    "objects.githubusercontent.com",
    "release-assets.githubusercontent.com",
    "gitlab.com",
    "edge.forgecdn.net",
    "mediafilez.forgecdn.net",
];

#[derive(Debug, Clone, PartialEq)]
pub struct PackFile {
    pub path: String,
    pub urls: Vec<String>,
    pub sha1: Option<String>,
    pub sha512: Option<String>,
    pub size: u64,
}

#[derive(Debug, Clone, PartialEq, Serialize)]
pub struct Meta {
    pub name: String,
    pub version: String,
    pub mc: String,
    pub loader: Loader,
    pub loader_version: Option<String>,
}

/// Yazarı başka launcher'lardan indirmeye izin vermeyen dosya (CurseForge): oyuncu sayfasından elle indirir.
#[derive(Debug, Clone, PartialEq, Serialize)]
pub struct Blocked {
    pub name: String,
    pub file: String,
    pub url: Option<String>,
}

#[derive(Debug, Clone)]
pub struct Pack {
    pub source: String,
    pub project: String,
    pub meta: Meta,
    pub files: Vec<PackFile>,
    pub blocked: Vec<Blocked>,
    pub archive: PathBuf,
    /// Arşivde profile kopyalanacak klasörler (sırayla; sonraki öncekinin üzerine yazar).
    pub overrides: Vec<String>,
}

#[derive(Debug, Clone, Serialize)]
pub struct Info {
    pub token: Uuid,
    #[serde(flatten)]
    pub meta: Meta,
    pub files: usize,
    pub total_bytes: u64,
    pub blocked: Vec<Blocked>,
}

/// İncelenmiş paketler: kurulum seçilene kadar (en çok bir saat) bekler.
#[derive(Default)]
pub struct Store(Mutex<HashMap<Uuid, (Instant, Pack)>>);
impl Store {
    pub fn put(&self, pack: Pack) -> Result<Info> {
        let info = Info {
            token: Uuid::new_v4(),
            meta: pack.meta.clone(),
            files: pack.files.len(),
            total_bytes: pack.files.iter().map(|f| f.size).sum(),
            blocked: pack.blocked.clone(),
        };
        let mut m = self.0.lock().map_err(|_| anyhow::anyhow!("Paket kilidi açılamadı"))?;
        m.retain(|_, (t, p)| {
            let keep = t.elapsed() < Duration::from_secs(3600);
            if !keep {
                let _ = fs::remove_file(&p.archive);
            }
            keep
        });
        while m.len() >= 4 {
            let Some(oldest) = m.iter().min_by_key(|(_, (t, _))| *t).map(|(k, _)| *k) else { break };
            if let Some((_, p)) = m.remove(&oldest) {
                let _ = fs::remove_file(&p.archive);
            }
        }
        m.insert(info.token, (Instant::now(), pack));
        Ok(info)
    }
    pub fn get(&self, token: Uuid) -> Result<Pack> {
        let m = self.0.lock().map_err(|_| anyhow::anyhow!("Paket kilidi açılamadı"))?;
        Ok(m.get(&token).context("Mod paketi bilgisi bulunamadı; yeniden deneyin.")?.1.clone())
    }
    /// Kurulumdan sonra paketi ve önbellekteki arşivini bırakır.
    pub fn drop_pack(&self, token: Uuid) {
        if let Ok(mut m) = self.0.lock()
            && let Some((_, p)) = m.remove(&token)
        {
            let _ = fs::remove_file(&p.archive);
        }
    }
}

fn hex(value: &str, len: usize) -> Option<String> {
    (value.len() == len && value.bytes().all(|b| b.is_ascii_hexdigit())).then(|| value.to_ascii_lowercase())
}

fn host_ok(url: &str) -> bool {
    url.len() <= 2048
        && reqwest::Url::parse(url).is_ok_and(|u| {
            u.scheme() == "https"
                && u.username().is_empty()
                && u.password().is_none()
                && u.port().is_none()
                && u.host_str().is_some_and(|h| HOSTS.contains(&h))
        })
}

fn loader_of(key: &str) -> Option<Loader> {
    match key {
        "fabric-loader" | "fabric" => Some(Loader::Fabric),
        "quilt-loader" | "quilt" => Some(Loader::Quilt),
        "forge" => Some(Loader::Forge),
        "neoforge" => Some(Loader::NeoForge),
        _ => None,
    }
}

/// Yükleyici sürümü launcher'ın beklediği biçimde ("1.20.1-47.2.0" → "47.2.0").
fn loader_version(mc: &str, version: &str) -> Result<String> {
    let v = version.strip_prefix(&format!("{mc}-")).unwrap_or(version).to_string();
    crate::loaders::validate(Loader::Fabric, Some(&v)).context("Paketin yükleyici sürümü geçersiz.")?;
    Ok(v)
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct MrIndex {
    game: String,
    #[serde(default)]
    version_id: String,
    name: String,
    files: Vec<MrFile>,
    dependencies: HashMap<String, String>,
}
#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct MrFile {
    path: String,
    hashes: HashMap<String, String>,
    #[serde(default)]
    env: Option<HashMap<String, String>>,
    downloads: Vec<String>,
    file_size: u64,
}

/// Modrinth paketinin dizini: istemcide desteklenmeyen dosyalar ve onaysız adresler elenir.
pub(crate) fn parse_mrpack(raw: &[u8]) -> Result<(Meta, Vec<PackFile>)> {
    let index: MrIndex = serde_json::from_slice(raw).context("Mod paketi dizini (modrinth.index.json) okunamadı.")?;
    ensure!(index.game == "minecraft", "Bu bir Minecraft mod paketi değil.");
    let mc = index.dependencies.get("minecraft").context("Paketin Minecraft sürümü yok.")?.clone();
    crate::fabric::identifier(&mc).context("Paketin Minecraft sürümü geçersiz.")?;
    let mut loader = Loader::Vanilla;
    let mut version = None;
    for (key, value) in &index.dependencies {
        if let Some(l) = loader_of(key) {
            ensure!(loader == Loader::Vanilla, "Paket birden çok yükleyici istiyor.");
            loader = l;
            version = Some(loader_version(&mc, value)?);
        }
    }
    ensure!(index.files.len() <= MAX_FILES, "Paket çok fazla dosya içeriyor.");
    let mut files = vec![];
    for f in index.files {
        if f.env.as_ref().and_then(|e| e.get("client")).is_some_and(|c| c == "unsupported") {
            continue;
        }
        safe_path(&f.path)?;
        let urls: Vec<String> = f.downloads.into_iter().filter(|u| host_ok(u)).collect();
        if urls.is_empty() {
            continue;
        }
        let sha1 = f.hashes.get("sha1").and_then(|h| hex(h, 40));
        let sha512 = f.hashes.get("sha512").and_then(|h| hex(h, 128));
        ensure!(sha1.is_some() || sha512.is_some(), "{}: dosya özeti eksik.", f.path);
        ensure!(f.file_size <= MAX_FILE, "{}: dosya çok büyük.", f.path);
        files.push(PackFile { path: f.path.replace('\\', "/"), urls, sha1, sha512, size: f.file_size });
    }
    let meta = Meta { name: index.name, version: index.version_id, mc, loader, loader_version: version };
    Ok((meta, files))
}

#[derive(Deserialize)]
struct CfManifest {
    minecraft: CfMinecraft,
    name: String,
    #[serde(default)]
    version: String,
    files: Vec<CfRef>,
    #[serde(default)]
    overrides: Option<String>,
}
#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct CfMinecraft {
    version: String,
    #[serde(default)]
    mod_loaders: Vec<CfLoader>,
}
#[derive(Deserialize)]
struct CfLoader {
    id: String,
    #[serde(default)]
    primary: bool,
}
#[derive(Deserialize)]
struct CfRef {
    #[serde(rename = "projectID")]
    project: u32,
    #[serde(rename = "fileID")]
    file: u32,
    #[serde(default = "yes")]
    required: bool,
}
fn yes() -> bool {
    true
}

/// CurseForge paketinin manifesti: paket bilgisi, gerekli dosya kimlikleri ve overrides klasörü.
pub(crate) fn parse_cf_manifest(raw: &[u8]) -> Result<(Meta, Vec<(u32, u32)>, String)> {
    let m: CfManifest = serde_json::from_slice(raw).context("Mod paketi manifesti (manifest.json) okunamadı.")?;
    let mc = m.minecraft.version;
    crate::fabric::identifier(&mc).context("Paketin Minecraft sürümü geçersiz.")?;
    let (mut loader, mut version) = (Loader::Vanilla, None);
    if let Some(l) = m.minecraft.mod_loaders.iter().find(|l| l.primary).or(m.minecraft.mod_loaders.first()) {
        let (kind, v) = l.id.split_once('-').context("Paketin yükleyicisi anlaşılamadı.")?;
        loader = loader_of(kind).with_context(|| format!("Bu yükleyici desteklenmiyor: {kind}"))?;
        version = Some(loader_version(&mc, v)?);
    }
    ensure!(m.files.len() <= MAX_FILES, "Paket çok fazla dosya içeriyor.");
    let ids = m.files.iter().filter(|f| f.required).map(|f| (f.project, f.file)).collect();
    let overrides = m.overrides.filter(|o| !o.is_empty()).unwrap_or_else(|| "overrides".into());
    safe_path(&overrides)?;
    Ok((Meta { name: m.name, version: m.version, mc, loader, loader_version: version }, ids, overrides))
}

/// Paketteki göreli yol: profil klasörünün dışına çıkamaz, launcher'ın kendi dosyalarına yazamaz.
pub(crate) fn safe_path(rel: &str) -> Result<PathBuf> {
    let rel = rel.replace('\\', "/");
    ensure!(!rel.is_empty() && rel.len() <= 400 && !rel.starts_with('/'), "Paket yolu güvenli değil: {rel}");
    let parts: Vec<&str> = rel.split('/').filter(|p| !p.is_empty()).collect();
    ensure!(!parts.is_empty(), "Paket yolu güvenli değil: {rel}");
    let mut out = PathBuf::new();
    for part in &parts {
        let upper = part.split('.').next().unwrap_or("").trim_end().to_ascii_uppercase();
        let reserved = matches!(upper.as_str(), "CON" | "PRN" | "AUX" | "NUL")
            || ["COM", "LPT"].iter().any(|p| {
                upper.strip_prefix(p).is_some_and(|t| t.len() == 1 && matches!(t.as_bytes()[0], b'1'..=b'9'))
            });
        ensure!(
            *part != "."
                && *part != ".."
                && !reserved
                && part.len() <= 200
                && !part.ends_with('.')
                && !part.ends_with(' ')
                && !part.chars().any(|c| c.is_control() || "<>:\"|?*".contains(c)),
            "Paket yolu güvenli değil: {rel}"
        );
        out.push(part);
    }
    let first = parts[0].to_ascii_lowercase();
    ensure!(
        !first.starts_with(".patronlauncher")
            && !first.starts_with("patronlauncher-")
            && !first.starts_with(".mods-")
            && !first.starts_with(".modpack-")
            && first != "mods.lock.json"
            && first != crate::crash::DISABLED,
        "Paket launcher'ın dosyasına yazmak istiyor: {rel}"
    );
    Ok(out)
}

/// Mod dosya adının sürümden önceki kökü: aynı modun başka bir sürümünü tanımak için.
pub(crate) fn stem(file: &str) -> String {
    let lower = file.to_ascii_lowercase();
    let base = lower.trim_end_matches(".disabled").trim_end_matches(".jar");
    let mut kept = vec![];
    for token in base.split(['-', '_', ' ']) {
        let t = token.split('+').next().unwrap_or("");
        let versionish = t.starts_with(|c: char| c.is_ascii_digit())
            || (t.starts_with("mc") && t[2..].starts_with(|c: char| c.is_ascii_digit()))
            || (t.starts_with('v') && t[1..].starts_with(|c: char| c.is_ascii_digit()));
        if versionish || t.is_empty() {
            break;
        }
        kept.push(t);
        if token.contains('+') {
            break;
        }
    }
    if kept.is_empty() { base.to_string() } else { kept.join("-") }
}

#[derive(Debug, Clone, Serialize, PartialEq)]
pub struct LoaderChange {
    pub from: Option<String>,
    pub to: String,
}

/// Paketin seçili profille uyumu.
#[derive(Debug, Clone, Serialize)]
pub struct Check {
    pub compatible: bool,
    pub reason: Option<String>,
    pub loader_change: Option<LoaderChange>,
    /// Profilde paketteki bir modun başka sürümü olan jar'lar: "Düzelt ve kur" ile kenara alınır.
    pub conflicts: Vec<String>,
    /// Paketin üzerine yazacağı, profilde zaten bulunan ayar ve kaynak dosyaları.
    pub overwrite: usize,
}

fn loader_fits(pack: Loader, profile: Loader) -> bool {
    pack == Loader::Vanilla || pack == profile || (pack == Loader::Fabric && profile == Loader::Quilt)
}

/// Uyum denetimi: aynı Minecraft sürümü ve yükleyici gerekir; paketteki modların profilde başka sürümleri çakışmadır.
pub(crate) fn check_with(meta: &Meta, paths: &[String], profile: &Profile, game: &Path) -> Check {
    let mut check = Check { compatible: true, reason: None, loader_change: None, conflicts: vec![], overwrite: 0 };
    if profile.version != meta.mc {
        check.compatible = false;
        check.reason = Some(format!("Bu paket Minecraft {} için; seçili profil {}.", meta.mc, profile.version));
        return check;
    }
    if !loader_fits(meta.loader, profile.loader) {
        check.compatible = false;
        check.reason = Some(format!(
            "Bu paket {} gerektiriyor; seçili profil {}.",
            crate::loaders::name(meta.loader),
            crate::loaders::name(profile.loader)
        ));
        return check;
    }
    if meta.loader == profile.loader
        && let Some(v) = &meta.loader_version
        && profile.loader_version.as_ref() != Some(v)
    {
        check.loader_change = Some(LoaderChange { from: profile.loader_version.clone(), to: v.clone() });
    }
    let pack_mods: Vec<String> = paths
        .iter()
        .filter_map(|path| path.replace('\\', "/").strip_prefix("mods/").map(str::to_string))
        .filter(|n| !n.contains('/'))
        .collect();
    let lower: HashSet<String> = pack_mods.iter().map(|n| n.to_ascii_lowercase()).collect();
    let stems: HashSet<String> = pack_mods.iter().map(|n| stem(n)).collect();
    if let Ok(dir) = fs::read_dir(game.join("mods")) {
        let mut names: Vec<String> = dir
            .flatten()
            .filter(|e| e.file_type().is_ok_and(|t| t.is_file()))
            .map(|e| e.file_name().to_string_lossy().into_owned())
            .collect();
        names.sort();
        for name in names {
            let l = name.to_ascii_lowercase();
            if l.ends_with(".jar") && !lower.contains(&l) && stems.contains(&stem(&name)) {
                check.conflicts.push(name);
            }
        }
    }
    check.overwrite = paths
        .iter()
        .filter(|path| !path.replace('\\', "/").starts_with("mods/"))
        .filter(|path| safe_path(path).is_ok_and(|rel| game.join(rel).is_file()))
        .count();
    check
}

/// Arşivdeki overrides dosyaları: (zip sırası, klasör öneki çıkarılmış göreli yol).
fn override_entries(archive: &Path, prefixes: &[String]) -> Result<Vec<(usize, String)>> {
    let mut zip = zip::ZipArchive::new(fs::File::open(archive)?).context("Paket arşivi bozuk.")?;
    ensure!(zip.len() <= MAX_OVERRIDES, "Paket arşivinde çok fazla dosya var.");
    let mut out = vec![];
    for prefix in prefixes {
        for i in 0..zip.len() {
            let entry = zip.by_index(i)?;
            if entry.is_dir() {
                continue;
            }
            let name = entry.name().replace('\\', "/");
            if let Some(rel) = name.strip_prefix(&format!("{prefix}/"))
                && !rel.is_empty()
            {
                out.push((i, rel.to_string()));
            }
        }
    }
    Ok(out)
}

/// Seçili profille uyum (arşivdeki overrides da hesaba katılır).
pub fn check(pack: &Pack, profile: &Profile, game: &Path) -> Result<Check> {
    let mut paths: Vec<String> = pack.files.iter().map(|f| f.path.clone()).collect();
    paths.extend(override_entries(&pack.archive, &pack.overrides)?.into_iter().map(|(_, rel)| rel));
    Ok(check_with(&pack.meta, &paths, profile, game))
}

fn client() -> Result<reqwest::blocking::Client> {
    Ok(reqwest::blocking::Client::builder()
        .https_only(true)
        .user_agent(concat!("PatronLauncher/", env!("CARGO_PKG_VERSION")))
        .connect_timeout(Duration::from_secs(20))
        .timeout(Duration::from_secs(900))
        .redirect(reqwest::redirect::Policy::custom(|a| {
            if a.previous().len() >= 5 || !host_ok(a.url().as_str()) {
                a.error("İndirme yönlendirmesi izin verilen adreslerin dışında.")
            } else {
                a.follow()
            }
        }))
        .build()?)
}

fn hashes_match(f: &PackFile, sha1: Sha1, sha512: Sha512) -> bool {
    match (&f.sha512, &f.sha1) {
        (Some(h), _) => format!("{:x}", sha512.finalize()) == *h,
        (None, Some(h)) => format!("{:x}", sha1.finalize()) == *h,
        _ => false,
    }
}

/// Dosyayı indirir, boyutunu ve özetini doğrular; adreslerden biri olmazsa sıradakini dener.
fn download(client: &reqwest::blocking::Client, f: &PackFile, target: &Path, cancel: &AtomicBool) -> Result<()> {
    let mut last = None;
    for url in f.urls.iter().filter(|u| host_ok(u)) {
        match fetch(client, url, f, target, cancel) {
            Ok(()) => return Ok(()),
            Err(e) if cancel.load(Ordering::Relaxed) => return Err(e),
            Err(e) => last = Some(e),
        }
    }
    let _ = fs::remove_file(target);
    Err(last.unwrap_or_else(|| anyhow::anyhow!("onaylı indirme adresi yok"))).with_context(|| format!("{} indirilemedi", f.path))
}

fn fetch(client: &reqwest::blocking::Client, url: &str, f: &PackFile, target: &Path, cancel: &AtomicBool) -> Result<()> {
    let mut response = client.get(url).send()?.error_for_status()?;
    let mut out = fs::File::create(target)?;
    let (mut a, mut b) = (Sha1::new(), Sha512::new());
    let mut total = 0u64;
    let mut buf = vec![0u8; 65536];
    loop {
        ensure!(!cancel.load(Ordering::Relaxed), "Mod paketi kurulumu iptal edildi.");
        let n = response.read(&mut buf)?;
        if n == 0 {
            break;
        }
        total += n as u64;
        ensure!(total <= f.size, "Dosya beklenen boyutu aşıyor.");
        out.write_all(&buf[..n])?;
        a.update(&buf[..n]);
        b.update(&buf[..n]);
    }
    ensure!(total == f.size, "Dosya eksik indirildi.");
    ensure!(hashes_match(f, a, b), "Dosya özeti doğrulanamadı.");
    Ok(())
}

/// Var olan dosya paketteki ile aynıysa yeniden indirilmez.
fn same(path: &Path, f: &PackFile) -> bool {
    let Ok(meta) = fs::symlink_metadata(path) else { return false };
    if !meta.is_file() || meta.len() != f.size {
        return false;
    }
    let Ok(mut file) = fs::File::open(path) else { return false };
    let (mut a, mut b) = (Sha1::new(), Sha512::new());
    let mut buf = vec![0u8; 65536];
    loop {
        match file.read(&mut buf) {
            Ok(0) => break,
            Ok(n) => {
                a.update(&buf[..n]);
                b.update(&buf[..n]);
            }
            Err(_) => return false,
        }
    }
    hashes_match(f, a, b)
}

/// Paket arşivini önbelleğe indirir.
fn fetch_archive(url: &str, size: u64, sha1: Option<String>, sha512: Option<String>) -> Result<PathBuf> {
    ensure!(host_ok(url), "Paket adresi onaylı değil.");
    ensure!(size > 0 && size <= MAX_ARCHIVE, "Paket arşivi çok büyük.");
    let dir = crate::model::data_root().join("cache").join("modpacks");
    fs::create_dir_all(&dir)?;
    let target = dir.join(format!("{}.zip", Uuid::new_v4()));
    let file = PackFile {
        path: "pack".into(),
        urls: vec![url.into()],
        sha1: sha1.and_then(|h| hex(&h, 40)),
        sha512: sha512.and_then(|h| hex(&h, 128)),
        size,
    };
    download(&client()?, &file, &target, &AtomicBool::new(false))?;
    Ok(target)
}

fn read_entry(archive: &Path, name: &str) -> Result<Vec<u8>> {
    let mut zip = zip::ZipArchive::new(fs::File::open(archive)?).context("Paket arşivi bozuk.")?;
    let mut entry = zip.by_name(name).with_context(|| format!("Pakette {name} yok."))?;
    let mut raw = vec![];
    (&mut entry).take(64 * 1024 * 1024 + 1).read_to_end(&mut raw)?;
    ensure!(raw.len() <= 64 * 1024 * 1024, "{name} çok büyük.");
    Ok(raw)
}

/// Modrinth paketinin sürümleri (proje türü modpack olmalı).
fn modrinth_versions(project: &str) -> Result<Vec<crate::modrinth::Version>> {
    crate::modrinth::id(project)?;
    ensure!(
        crate::modrinth::get(&format!("project/{project}"), &[])?["project_type"] == "modpack",
        "Bu proje bir mod paketi değil."
    );
    Ok(serde_json::from_value(crate::modrinth::get(&format!("project/{project}/version"), &[])?)?)
}

/// Paketi indirip inceler: Modrinth için proje kimliği, CurseForge için sayısal proje kimliği.
pub fn inspect(source: &str, project: &str) -> Result<Pack> {
    match source {
        "modrinth" => {
            let mut versions = modrinth_versions(project)?;
            versions.sort_by(|a, b| {
                (a.version_type != "release")
                    .cmp(&(b.version_type != "release"))
                    .then_with(|| b.date_published.cmp(&a.date_published))
            });
            let version = versions.into_iter().next().context("Bu mod paketinin sürümü yok.")?;
            let file = version
                .files
                .iter()
                .find(|f| f.primary && f.filename.ends_with(".mrpack"))
                .or_else(|| version.files.iter().find(|f| f.filename.ends_with(".mrpack")))
                .context("Mod paketi dosyası (.mrpack) bulunamadı.")?;
            let archive = fetch_archive(&file.url, file.size, file.hashes.sha1.clone(), file.hashes.sha512.clone())?;
            let parsed = read_entry(&archive, "modrinth.index.json").and_then(|raw| parse_mrpack(&raw));
            let (mut meta, files) = match parsed {
                Ok(v) => v,
                Err(e) => {
                    let _ = fs::remove_file(&archive);
                    return Err(e);
                }
            };
            if meta.version.is_empty() {
                meta.version = version.version_number.clone();
            }
            Ok(Pack {
                source: source.into(),
                project: project.into(),
                meta,
                files,
                blocked: vec![],
                archive,
                overrides: vec!["overrides".into(), "client-overrides".into()],
            })
        }
        "curseforge" => {
            let id: u32 = project.parse().context("CurseForge proje kimliği geçersiz.")?;
            let file = crate::curseforge::pack_file(id)?;
            let (url, sha1) = crate::curseforge::pack_download(&file)?;
            let archive = fetch_archive(&url, file.file_length, Some(sha1), None)?;
            let result = (|| -> Result<Pack> {
                let (meta, ids, overrides) = parse_cf_manifest(&read_entry(&archive, "manifest.json")?)?;
                let mut files = vec![];
                let mut blocked = vec![];
                for r in crate::curseforge::pack_files(&ids)? {
                    let folder = match r.class_id {
                        12 => "resourcepacks",
                        6552 => "shaderpacks",
                        6 => "mods",
                        // Dünya, eklenti gibi diğer türler profile paket dosyası olarak yazılmaz.
                        _ => continue,
                    };
                    let path = format!("{folder}/{}", r.file.file_name);
                    match (r.url, r.sha1.and_then(|h| hex(&h, 40))) {
                        (Some(url), Some(sha1)) if safe_path(&path).is_ok() && r.file.file_length <= MAX_FILE => {
                            files.push(PackFile { path, urls: vec![url], sha1: Some(sha1), sha512: None, size: r.file.file_length })
                        }
                        _ => blocked.push(Blocked { name: r.name, file: r.file.file_name.clone(), url: r.page }),
                    }
                }
                Ok(Pack {
                    source: source.into(),
                    project: project.into(),
                    meta,
                    files,
                    blocked,
                    archive: archive.clone(),
                    overrides: vec![overrides],
                })
            })();
            if result.is_err() {
                let _ = fs::remove_file(&archive);
            }
            result
        }
        _ => bail!("Bilinmeyen mod paketi kaynağı."),
    }
}

/// Hedefe giden yolda bağlantı (symlink/junction) olmamalı.
fn plain_path(game: &Path, rel: &Path) -> Result<()> {
    let mut at = game.to_path_buf();
    for part in rel.components() {
        at.push(part);
        if let Ok(m) = fs::symlink_metadata(&at) {
            ensure!(!m.file_type().is_symlink(), "Bağlantı klasörü reddedildi: {}", rel.display());
            #[cfg(windows)]
            {
                use std::os::windows::fs::MetadataExt;
                ensure!(m.file_attributes() & 0x400 == 0, "Bağlantı klasörü reddedildi: {}", rel.display());
            }
        }
    }
    Ok(())
}

/// Kenara alınan modlar launcher'ın mod listesinden de çıkarılır.
fn forget(game: &Path, files: &[String]) -> Result<()> {
    if crate::mods::raw(game)?.is_empty() {
        return Ok(());
    }
    let mut manifest = crate::mods::read(game)?;
    let before = manifest.entries.len();
    manifest.entries.retain(|e| !files.iter().any(|f| f.eq_ignore_ascii_case(&e.filename)));
    if manifest.entries.len() != before {
        crate::profiles::atomic_write(&game.join("mods.lock.json"), &serde_json::to_vec_pretty(&manifest)?)?;
    }
    Ok(())
}

/// Paketi profile kurar. `fix` ile paketteki modların profildeki başka sürümleri önce kenara alınır.
pub fn install(game: &Path, profile: &Profile, pack: &Pack, fix: bool, cancel: &AtomicBool, notify: &dyn Fn(String)) -> Result<()> {
    fs::create_dir_all(game)?;
    let c = check(pack, profile, game)?;
    ensure!(c.compatible, "{}", c.reason.unwrap_or_default());
    ensure!(c.conflicts.is_empty() || fix, "Profilde paketle çakışan modlar var.");
    let total: u64 = pack.files.iter().map(|f| f.size).sum();
    ensure!(total <= MAX_TOTAL, "Mod paketi çok büyük.");
    let stage = game.join(format!(".modpack-{}", Uuid::new_v4()));
    fs::create_dir(&stage)?;
    let result = (|| -> Result<()> {
        // 1. İndirme (profilde zaten aynısı olan dosyalar atlanır).
        let mut targets = vec![];
        for f in &pack.files {
            let rel = safe_path(&f.path)?;
            plain_path(game, &rel)?;
            targets.push(rel);
        }
        let todo: Vec<usize> = (0..pack.files.len()).filter(|i| !same(&game.join(&targets[*i]), &pack.files[*i])).collect();
        let client = client()?;
        let next = AtomicUsize::new(0);
        let failed: Mutex<Option<anyhow::Error>> = Mutex::new(None);
        let (tx, rx) = std::sync::mpsc::channel::<usize>();
        std::thread::scope(|scope| {
            for _ in 0..WORKERS.min(todo.len()) {
                let tx = tx.clone();
                let (next, failed, todo, client, stage) = (&next, &failed, &todo, &client, &stage);
                scope.spawn(move || {
                    loop {
                        let k = next.fetch_add(1, Ordering::Relaxed);
                        if k >= todo.len() || cancel.load(Ordering::Relaxed) || failed.lock().map(|f| f.is_some()).unwrap_or(true) {
                            break;
                        }
                        let i = todo[k];
                        match download(client, &pack.files[i], &stage.join(format!("{i}.file")), cancel) {
                            Ok(()) => {
                                let _ = tx.send(i);
                            }
                            Err(e) => {
                                if let Ok(mut f) = failed.lock() {
                                    f.get_or_insert(e);
                                }
                                break;
                            }
                        }
                    }
                });
            }
            drop(tx);
            let mut done = 0;
            for _ in rx {
                done += 1;
                notify(format!("Mod paketi indiriliyor: {done}/{}", todo.len()));
            }
        });
        if let Some(e) = failed.into_inner().ok().flatten() {
            return Err(e);
        }
        ensure!(!cancel.load(Ordering::Relaxed), "Mod paketi kurulumu iptal edildi.");
        // 2. Overrides (ayarlar, kaynak paketleri) arşivden hazırlık klasörüne çıkarılır.
        notify("Mod paketi ayarları hazırlanıyor…".into());
        let mut overrides: Vec<(PathBuf, PathBuf)> = vec![];
        let mut zip = zip::ZipArchive::new(fs::File::open(&pack.archive)?).context("Paket arşivi bozuk.")?;
        let mut written = 0u64;
        for (n, (index, rel)) in override_entries(&pack.archive, &pack.overrides)?.into_iter().enumerate() {
            ensure!(!cancel.load(Ordering::Relaxed), "Mod paketi kurulumu iptal edildi.");
            let rel = safe_path(&rel)?;
            plain_path(game, &rel)?;
            let staged = stage.join(format!("o{n}"));
            let mut entry = zip.by_index(index)?;
            let mut out = fs::File::create(&staged)?;
            let copied = std::io::copy(&mut (&mut entry).take(MAX_FILE + 1), &mut out)?;
            ensure!(copied <= MAX_FILE, "Paketteki bir dosya çok büyük.");
            written += copied;
            ensure!(written <= MAX_OVERRIDE_BYTES, "Paketin ayar dosyaları çok büyük.");
            overrides.retain(|(_, r)| *r != rel);
            overrides.push((staged, rel));
        }
        // 3. Çakışan eski sürümler kenara alınır (oyuncu "Düzelt ve kur" dedi).
        if fix && !c.conflicts.is_empty() {
            forget(game, &c.conflicts)?;
            for name in &c.conflicts {
                crate::crash::set_aside(game, name)?;
            }
        }
        // 4. Dosyalar yerine taşınır.
        notify("Mod paketi kuruluyor…".into());
        let moves = todo.iter().map(|i| (stage.join(format!("{i}.file")), targets[*i].clone())).chain(overrides);
        for (from, rel) in moves {
            let to = game.join(&rel);
            if let Some(parent) = to.parent() {
                fs::create_dir_all(parent)?;
            }
            ensure!(!to.is_dir(), "Paket bir klasörün üzerine yazmak istiyor: {}", rel.display());
            fs::rename(&from, &to).with_context(|| format!("{} yazılamadı", rel.display()))?;
        }
        let record = serde_json::json!({
            "source": pack.source,
            "project": pack.project,
            "name": pack.meta.name,
            "version": pack.meta.version,
            "installed_at": SystemTime::now().duration_since(UNIX_EPOCH).map(|d| d.as_secs()).unwrap_or_default(),
        });
        crate::profiles::atomic_write(&game.join(RECORD), &serde_json::to_vec_pretty(&record)?)?;
        Ok(())
    })();
    let _ = fs::remove_dir_all(&stage);
    result
}

#[cfg(test)]
mod tests {
    use super::*;
    const INDEX: &str = r#"{"formatVersion":1,"game":"minecraft","versionId":"1.2","name":"Pack",
      "files":[
        {"path":"mods/sodium-fabric-0.5.11+mc1.20.1.jar","hashes":{"sha1":"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa","sha512":"bb"},"downloads":["https://cdn.modrinth.com/data/x/sodium.jar"],"fileSize":10},
        {"path":"mods/server-only.jar","hashes":{"sha1":"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"},"env":{"client":"unsupported","server":"required"},"downloads":["https://cdn.modrinth.com/s.jar"],"fileSize":1},
        {"path":"mods/evil.jar","hashes":{"sha1":"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"},"downloads":["https://evil.example/e.jar"],"fileSize":1}
      ],
      "dependencies":{"minecraft":"1.20.1","fabric-loader":"0.15.7"}}"#;

    fn profile(version: &str, loader: Loader, lv: Option<&str>) -> Profile {
        Profile {
            appearance: Default::default(),
            kind: crate::model::ProfileKind::Custom,
            id: uuid::Uuid::new_v4(),
            name: "P".into(),
            version: version.into(),
            loader,
            loader_version: lv.map(Into::into),
        }
    }

    #[test]
    fn mrpack_index_keeps_client_files_on_approved_hosts() {
        let (meta, files) = parse_mrpack(INDEX.as_bytes()).unwrap();
        assert_eq!(meta.mc, "1.20.1");
        assert_eq!(meta.loader, Loader::Fabric);
        assert_eq!(meta.loader_version.as_deref(), Some("0.15.7"));
        assert_eq!(files.len(), 1, "server-only and unapproved-host files are dropped");
        assert_eq!(files[0].path, "mods/sodium-fabric-0.5.11+mc1.20.1.jar");
    }

    #[test]
    fn unsafe_paths_are_rejected() {
        for bad in ["../x.jar", "/abs.jar", "C:/x.jar", "mods/../../x", "CON.txt", "mods/a:b", "mods.lock.json", ".patronlauncher-profile.json", "patron-disabled-mods/x.jar", ""] {
            assert!(safe_path(bad).is_err(), "{bad}");
        }
        assert_eq!(safe_path("config\\sodium.json").unwrap(), PathBuf::from("config").join("sodium.json"));
    }

    #[test]
    fn mod_stem_ignores_versions() {
        assert_eq!(stem("sodium-fabric-0.5.11+mc1.20.1.jar"), "sodium-fabric");
        assert_eq!(stem("sodium-fabric-mc1.20.1-0.5.8.jar"), "sodium-fabric");
        assert_eq!(stem("lithium-fabric-mc1.20.1-0.11.2.jar"), "lithium-fabric");
        assert_eq!(stem("Iris_1.7.6.jar"), "iris");
        assert_eq!(stem("fabric-api-0.92.2+1.20.1.jar"), "fabric-api");
    }

    #[test]
    fn check_requires_same_version_and_loader_and_lists_other_versions_of_pack_mods() {
        let game = std::env::temp_dir().join(format!("patron-pack-{}", uuid::Uuid::new_v4()));
        std::fs::create_dir_all(game.join("mods")).unwrap();
        std::fs::write(game.join("mods/sodium-fabric-mc1.20.1-0.5.8.jar"), b"old").unwrap();
        std::fs::write(game.join("mods/mymod-1.0.jar"), b"mine").unwrap();
        let (meta, files) = parse_mrpack(INDEX.as_bytes()).unwrap();
        let mods: Vec<String> = files.iter().map(|f| f.path.clone()).collect();
        let ok = check_with(&meta, &mods, &profile("1.20.1", Loader::Fabric, Some("0.15.7")), &game);
        assert!(ok.compatible);
        assert_eq!(ok.conflicts, vec!["sodium-fabric-mc1.20.1-0.5.8.jar".to_string()]);
        assert!(check_with(&meta, &mods, &profile("1.20.1", Loader::Quilt, Some("0.25.0")), &game).compatible);
        assert!(!check_with(&meta, &mods, &profile("1.21.1", Loader::Fabric, Some("0.15.7")), &game).compatible);
        assert!(!check_with(&meta, &mods, &profile("1.20.1", Loader::Forge, Some("47.2.0")), &game).compatible);
        std::fs::remove_dir_all(game).unwrap();
    }

    #[test]
    fn curseforge_manifest_maps_loader_and_required_files() {
        let raw = br#"{"minecraft":{"version":"1.20.1","modLoaders":[{"id":"forge-47.2.0","primary":true}]},
          "manifestType":"minecraftModpack","name":"CF Pack","version":"2.0","overrides":"overrides",
          "files":[{"projectID":1,"fileID":10,"required":true},{"projectID":2,"fileID":20,"required":false}]}"#;
        let (meta, ids, overrides) = parse_cf_manifest(raw).unwrap();
        assert_eq!((meta.loader, meta.loader_version.as_deref(), meta.mc.as_str()), (Loader::Forge, Some("47.2.0"), "1.20.1"));
        assert_eq!(ids, vec![(1, 10)]);
        assert_eq!(overrides, "overrides");
        let bad = br#"{"minecraft":{"version":"1.20.1","modLoaders":[]},"name":"x","files":[],"overrides":"../up"}"#;
        assert!(parse_cf_manifest(bad).is_err());
    }

    #[test]
    fn install_writes_overrides_sets_conflicts_aside_and_records_the_pack() {
        let game = std::env::temp_dir().join(format!("patron-pack-{}", uuid::Uuid::new_v4()));
        std::fs::create_dir_all(game.join("mods")).unwrap();
        std::fs::write(game.join("mods/sodium-fabric-mc1.20.1-0.5.8.jar"), b"old").unwrap();
        let archive = game.with_extension("zip");
        {
            let mut zip = zip::ZipWriter::new(std::fs::File::create(&archive).unwrap());
            let options = zip::write::SimpleFileOptions::default();
            zip.start_file("overrides/config/sodium.json", options).unwrap();
            zip.write_all(b"{}").unwrap();
            zip.start_file("overrides/mods/sodium-fabric-0.5.11+mc1.20.1.jar", options).unwrap();
            zip.write_all(b"new").unwrap();
            zip.start_file("client-overrides/options.txt", options).unwrap();
            zip.write_all(b"fov:1").unwrap();
            zip.finish().unwrap();
        }
        let pack = Pack {
            source: "modrinth".into(),
            project: "AABBCCDD".into(),
            meta: Meta { name: "Pack".into(), version: "1".into(), mc: "1.20.1".into(), loader: Loader::Fabric, loader_version: Some("0.15.7".into()) },
            files: vec![],
            blocked: vec![],
            archive: archive.clone(),
            overrides: vec!["overrides".into(), "client-overrides".into()],
        };
        let p = profile("1.20.1", Loader::Fabric, Some("0.15.7"));
        let cancel = AtomicBool::new(false);
        assert!(install(&game, &p, &pack, false, &cancel, &|_| {}).is_err(), "conflicts need the player's consent");
        install(&game, &p, &pack, true, &cancel, &|_| {}).unwrap();
        assert_eq!(std::fs::read(game.join("config/sodium.json")).unwrap(), b"{}");
        assert_eq!(std::fs::read(game.join("options.txt")).unwrap(), b"fov:1");
        assert!(game.join("mods/sodium-fabric-0.5.11+mc1.20.1.jar").is_file());
        assert!(!game.join("mods/sodium-fabric-mc1.20.1-0.5.8.jar").exists());
        assert!(game.join(crate::crash::DISABLED).join("sodium-fabric-mc1.20.1-0.5.8.jar").is_file());
        assert!(game.join(RECORD).is_file());
        assert!(!std::fs::read_dir(&game).unwrap().flatten().any(|e| e.file_name().to_string_lossy().starts_with(".modpack-")));
        std::fs::remove_dir_all(game).unwrap();
        std::fs::remove_file(archive).unwrap();
    }

    /// Ağ gerektirir: cargo test modpack_live -- --ignored
    #[test]
    #[ignore]
    fn modpack_live_modrinth_inspect() {
        let pack = inspect("modrinth", "fabulously-optimized").unwrap();
        assert_eq!(pack.meta.loader, Loader::Fabric);
        assert!(!pack.files.is_empty());
        assert!(override_entries(&pack.archive, &pack.overrides).unwrap().len() > 0);
        eprintln!("{} {} mc {} files {}", pack.meta.name, pack.meta.version, pack.meta.mc, pack.files.len());
        let game = std::env::temp_dir().join(format!("patron-pack-live-{}", uuid::Uuid::new_v4()));
        let p = profile(&pack.meta.mc, Loader::Fabric, pack.meta.loader_version.as_deref());
        let started = std::time::Instant::now();
        install(&game, &p, &pack, false, &AtomicBool::new(false), &|s| eprintln!("{s}")).unwrap();
        let jars = std::fs::read_dir(game.join("mods")).unwrap().count();
        eprintln!("installed {jars} mods in {:?}", started.elapsed());
        assert!(jars > 0 && game.join(RECORD).is_file());
        // İkinci kurulum aynı dosyaları yeniden indirmez.
        install(&game, &p, &pack, false, &AtomicBool::new(false), &|s| assert!(!s.contains("indiriliyor"), "unexpected download: {s}")).unwrap_or_else(|e| panic!("{e:#}"));
        std::fs::remove_dir_all(game).unwrap();
        std::fs::remove_file(&pack.archive).unwrap();
    }

    /// Ağ ve CurseForge anahtarı gerektirir: cargo test modpack_live -- --ignored
    #[test]
    #[ignore]
    fn modpack_live_curseforge_inspect() {
        let pack = inspect("curseforge", "396246").unwrap();
        eprintln!("{} {} mc {} {:?} files {} blocked {}", pack.meta.name, pack.meta.version, pack.meta.mc, pack.meta.loader, pack.files.len(), pack.blocked.len());
        assert!(!pack.files.is_empty() || !pack.blocked.is_empty());
        std::fs::remove_file(&pack.archive).unwrap();
    }
}
