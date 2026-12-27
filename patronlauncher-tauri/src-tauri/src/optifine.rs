//! OptiFine: dosyalar BMCLAPI aynasından indirilir (OptiFine'ın resmî API'si yoktur), OptiFine'ın kendi
//! Patcher'ı yerel Java ile çalıştırılarak kütüphane üretilir ve launchwrapper ile başlatılır.
//! İndirilen jar çalıştırıldığı için aynaya güvenilmez: sürümler ve SHA-1 özetleri launcher'a gömülü listeden
//! gelir (resources/optifine.json, scripts/optifine-hashes.mjs üretir), listede olmayan dosya çalıştırılmaz.
//! Sitemiz aynı listenin yenisini sunar; oradan yalnızca yeni sürüm eklenir, gömülü bir özet değiştirilemez.
use crate::{fabric::LoaderVersion, fabric::LoaderVersions, net, profiles, runtime};
use anyhow::{Context, Result, bail, ensure};
use reqwest::blocking::Client;
use sha1::{Digest, Sha1};
use serde_json::{Value, json};
use std::{
    collections::BTreeMap,
    fs,
    io::{Read, Write},
    path::{Path, PathBuf},
    sync::{
        OnceLock,
        atomic::{AtomicBool, Ordering},
    },
    time::Duration,
};

const MIRROR: &str = "bmclapi2.bangbang93.com";
const MAX_JAR: u64 = 64 * 1024 * 1024;

const LIST: &str = include_str!("../resources/optifine.json");

/// Minecraft sürümü → OptiFine sürümü ("tür+yama") → SHA-1.
type Hashes = BTreeMap<String, BTreeMap<String, String>>;

/// Gömülü listeye sitedekinin yenilerini ekler; geçersiz kayıtlar atlanır, var olan özet değişmez.
fn merged(mut list: Hashes, newer: Hashes) -> Hashes {
    for (mc, files) in newer {
        if crate::fabric::identifier(&mc).is_err() {
            continue;
        }
        let known = list.entry(mc).or_default();
        for (version, sha1) in files {
            if split(&version).is_ok() && sha1.len() == 40 && sha1.bytes().all(|b| b.is_ascii_hexdigit()) {
                known.entry(version).or_insert(sha1.to_ascii_lowercase());
            }
        }
    }
    list
}
/// Sitedeki liste; ulaşılamazsa gömülü liste yeter.
fn from_site() -> Result<Hashes> {
    let base = crate::patron_account::base_url()?;
    let response = crate::patron_account::client(&base)?
        .get(format!("{base}/optifine.json"))
        .timeout(Duration::from_secs(5))
        .send()?
        .error_for_status()?;
    let mut bytes = Vec::new();
    response.take(1024 * 1024 + 1).read_to_end(&mut bytes)?;
    ensure!(bytes.len() <= 1024 * 1024, "OptiFine listesi çok büyük.");
    Ok(serde_json::from_slice(&bytes)?)
}
fn hashes() -> Result<&'static Hashes> {
    static HASHES: OnceLock<Hashes> = OnceLock::new();
    if let Some(list) = HASHES.get() {
        return Ok(list);
    }
    let built_in: Hashes = serde_json::from_str(LIST)?;
    Ok(HASHES.get_or_init(|| merged(built_in, from_site().unwrap_or_default())))
}
/// Yönlendirme herhangi bir HTTPS sunucuya gidebilir (gönüllü düğümler); bütünlük sabit özetle sağlanır.
fn client() -> Result<Client> {
    Ok(Client::builder()
        .https_only(true)
        .user_agent(concat!("PatronLauncher/", env!("CARGO_PKG_VERSION")))
        .connect_timeout(Duration::from_secs(20))
        .timeout(Duration::from_secs(300))
        .redirect(reqwest::redirect::Policy::limited(5))
        .build()?)
}
/// Sürüm kimliği "tür+yama" biçimindedir (ör. HD_U+J1).
fn split(version: &str) -> Result<(&str, &str)> {
    crate::fabric::identifier(version)?;
    let (kind, patch) = version.split_once('+').context("OptiFine sürümü geçersiz.")?;
    ensure!(
        [kind, patch].iter().all(|p| !p.is_empty() && p.bytes().all(|b| b.is_ascii_alphanumeric() || b == b'_')),
        "OptiFine sürümü geçersiz."
    );
    Ok((kind, patch))
}
fn list_versions(list: &Hashes, mc: &str) -> LoaderVersions {
    let mut versions: Vec<LoaderVersion> = list
        .get(mc)
        .into_iter()
        .flat_map(|files| files.keys())
        .map(|version| LoaderVersion {
            stable: !version.contains("+pre"),
            version: version.clone(),
        })
        .collect();
    // Kararlılar önce; aynı grupta harf/sayı sırasına göre en yeni üstte.
    versions.sort_by(|a, b| b.stable.cmp(&a.stable).then_with(|| b.version.cmp(&a.version)));
    let default_version = versions.iter().find(|v| v.stable).map(|v| v.version.clone());
    LoaderVersions { versions, default_version }
}
pub fn versions(mc: &str) -> Result<LoaderVersions> {
    crate::fabric::identifier(mc)?;
    Ok(list_versions(hashes()?, mc))
}
pub fn resolve(mc: &str, requested: Option<&str>) -> Result<String> {
    let options = versions(mc)?;
    match requested {
        Some(v) if options.versions.iter().any(|o| o.version == v) => Ok(v.to_string()),
        Some(_) => bail!("OptiFine sürümü bu Minecraft sürümüyle uyumlu değil."),
        None => options
            .default_version
            .context("Bu Minecraft sürümü için kararlı OptiFine bulunamadı."),
    }
}
pub fn child_name(mc: &str, version: &str) -> Result<String> {
    crate::fabric::identifier(mc)?;
    split(version)?;
    Ok(format!("optifine-{mc}-{version}.json"))
}
fn child_path(root: &Path, mc: &str, version: &str) -> Result<PathBuf> {
    net::safe_join(&root.join("minecraft/optifine"), &child_name(mc, version)?)
}
pub fn cached_child(root: &Path, mc: &str, version: &str) -> Result<(PathBuf, Value)> {
    let path = child_path(root, mc, version)?;
    Ok((path.clone(), serde_json::from_slice(&fs::read(path)?)?))
}

/// OptiFine sürüm tanımını vanilla ile birleştirir (launchwrapper + tweaker).
pub fn merge(vanilla: &Value, child: &Value, mc: &str) -> Result<Value> {
    ensure!(
        child["inheritsFrom"].as_str() == Some(mc) && vanilla["id"].as_str() == Some(mc),
        "OptiFine sürüm tanımı vanilla ile eşleşmiyor."
    );
    let mut result = vanilla.clone();
    result["mainClass"] = json!("net.minecraft.launchwrapper.Launch");
    let mut game = vanilla["arguments"]["game"].as_array().cloned().unwrap_or_default();
    game.extend([json!("--tweakClass"), json!("optifine.OptiFineTweaker")]);
    result["arguments"]["game"] = json!(game);
    let mut libs = child["libraries"].as_array().cloned().context("OptiFine kütüphaneleri eksik")?;
    for lib in &libs {
        let path = lib["downloads"]["artifact"]["path"].as_str().context("OptiFine kütüphane yolu eksik")?;
        net::safe_join(Path::new("libraries"), path)?;
    }
    libs.extend(vanilla["libraries"].as_array().cloned().unwrap_or_default());
    result["libraries"] = json!(libs);
    Ok(result)
}

fn library(name: &str, path: &str) -> Value {
    json!({"name": name, "patronlauncher_loader": "optifine", "downloads": {"artifact": {"path": path, "url": "", "sha1": ""}}})
}

#[allow(clippy::too_many_arguments)]
fn install(root: &Path, mc: &str, version: &str, vanilla: &Value, java: &Path, cancel: &AtomicBool, notify: &dyn Fn(String)) -> Result<Value> {
    let (kind, patch) = split(version)?;
    let shared = root.join("minecraft");
    let libraries = shared.join("libraries");
    let stage = shared.join("optifine").join(format!(".install-{}", uuid::Uuid::new_v4()));
    fs::create_dir_all(&stage)?;
    let result = (|| -> Result<Value> {
        notify(format!("OptiFine {} indiriliyor…", version.replace('+', " ")));
        let expected = hashes()?
            .get(mc)
            .and_then(|files| files.get(version))
            .context("Bu OptiFine sürümünün doğrulama özeti bilinmiyor; başka bir sürüm seçin.")?;
        let mut response = client()?
            .get(format!("https://{MIRROR}/optifine/{mc}/{kind}/{patch}"))
            .send()?
            .error_for_status()?;
        let installer = stage.join("OptiFine.jar");
        let mut out = fs::File::create(&installer)?;
        let mut hash = Sha1::new();
        let mut buf = [0u8; 65536];
        let mut total = 0u64;
        loop {
            ensure!(!cancel.load(Ordering::Relaxed), "İşlem iptal edildi.");
            let n = response.read(&mut buf)?;
            if n == 0 {
                break;
            }
            total += n as u64;
            ensure!(total <= MAX_JAR, "OptiFine dosyası çok büyük.");
            out.write_all(&buf[..n])?;
            hash.update(&buf[..n]);
        }
        drop(out);
        ensure!(
            format!("{:x}", hash.finalize()) == *expected,
            "OptiFine dosyası doğrulanamadı (SHA-1 eşleşmiyor)."
        );
        let mut zip = zip::ZipArchive::new(fs::File::open(&installer)?).context("OptiFine dosyası geçersiz")?;
        ensure!(zip.by_name("optifine/Patcher.class").is_ok(), "OptiFine dosyası beklenen yapıda değil.");
        let mut wrapper = String::new();
        zip.by_name("launchwrapper-of.txt")
            .context("OptiFine launchwrapper bilgisi yok")?
            .take(64)
            .read_to_string(&mut wrapper)?;
        let wrapper = wrapper.trim().to_string();
        crate::fabric::identifier(&wrapper)?;
        let wrapper_path = format!("optifine/launchwrapper-of/{wrapper}/launchwrapper-of-{wrapper}.jar");
        let wrapper_file = net::safe_join(&libraries, &wrapper_path)?;
        if !wrapper_file.is_file() {
            fs::create_dir_all(wrapper_file.parent().context("Geçersiz yol")?)?;
            let mut entry = zip.by_name(&format!("launchwrapper-of-{wrapper}.jar"))?;
            let mut out = fs::File::create(&wrapper_file)?;
            std::io::copy(&mut (&mut entry).take(MAX_JAR), &mut out)?;
        }
        let client_jar = net::safe_join(&shared.join("versions"), mc)?.join(format!("{mc}.jar"));
        let jar = &vanilla["downloads"]["client"];
        net::download_cancellable(
            &net::client()?,
            jar["url"].as_str().context("İstemci adresi eksik")?,
            &client_jar,
            jar["sha1"].as_str().context("İstemci özeti eksik")?,
            false,
            cancel,
        )?;
        let lib_version = format!("{mc}_{kind}_{patch}");
        let lib_path = format!("optifine/OptiFine/{lib_version}/OptiFine-{lib_version}.jar");
        let lib_file = net::safe_join(&libraries, &lib_path)?;
        fs::create_dir_all(lib_file.parent().context("Geçersiz yol")?)?;
        notify("OptiFine istemciye uygulanıyor…".into());
        let output = runtime::quiet_command(java)
            .arg("-cp")
            .arg(&installer)
            .arg("optifine.Patcher")
            .arg(&client_jar)
            .arg(&installer)
            .arg(&lib_file)
            .current_dir(&stage)
            .output()
            .context("OptiFine Patcher başlatılamadı")?;
        ensure!(
            output.status.success() && lib_file.is_file(),
            "OptiFine kurulamadı: {}",
            String::from_utf8_lossy(&output.stderr).lines().last().unwrap_or_default()
        );
        let installer_sha1 = net::digest_file(&installer, false)?;
        Ok(json!({
            "id": format!("{mc}-OptiFine_{kind}_{patch}"),
            "inheritsFrom": mc,
            "patronlauncher_installer_sha1": installer_sha1,
            "libraries": [
                library(&format!("optifine:OptiFine:{lib_version}"), &lib_path),
                library(&format!("optifine:launchwrapper-of:{wrapper}"), &wrapper_path),
            ]
        }))
    })();
    let _ = fs::remove_dir_all(&stage);
    result
}

pub fn prepare(
    root: &Path,
    profile: &crate::model::Profile,
    vanilla: &Value,
    java: &dyn Fn() -> Result<PathBuf>,
    cancel: &AtomicBool,
    notify: &dyn Fn(String),
) -> Result<Value> {
    let version = match profile.loader_version.as_deref() {
        Some(v) => {
            split(v)?;
            v.to_string()
        }
        None => resolve(&profile.version, None)?,
    };
    let cache = child_path(root, &profile.version, &version)?;
    let libraries = root.join("minecraft/libraries");
    let cached = fs::read(&cache).ok().and_then(|b| serde_json::from_slice::<Value>(&b).ok()).filter(|c| {
        c["libraries"].as_array().is_some_and(|libs| {
            libs.iter().all(|l| {
                l["downloads"]["artifact"]["path"]
                    .as_str()
                    .is_some_and(|p| net::safe_join(&libraries, p).is_ok_and(|p| p.is_file()))
            })
        })
    });
    let child = match cached {
        Some(c) => c,
        None => {
            let c = install(root, &profile.version, &version, vanilla, &java()?, cancel, notify)?;
            profiles::atomic_write(&cache, &serde_json::to_vec(&c)?)?;
            c
        }
    };
    merge(vanilla, &child, &profile.version)
}

#[cfg(test)]
mod tests {
    use super::*;
    #[test]
    fn versions_are_validated() {
        assert_eq!(split("HD_U+J1").unwrap(), ("HD_U", "J1"));
        assert_eq!(split("HD_U_J1+pre10").unwrap(), ("HD_U_J1", "pre10"));
        assert!(split("HD_U").is_err());
        assert!(split("HD/U+J1").is_err());
    }
    #[test]
    fn built_in_list_is_complete_and_valid() {
        let list: Hashes = serde_json::from_str(LIST).unwrap();
        // Geçersiz kayıt olsaydı birleştirme onu atlardı.
        assert_eq!(merged(Hashes::new(), list.clone()), list);
        for mc in ["1.8.9", "1.12.2", "1.16.5", "1.20.1", "1.21.1"] {
            let versions = list_versions(&list, mc);
            assert!(versions.default_version.is_some(), "{mc}");
            assert!(versions.versions[0].stable, "{mc}");
        }
        assert_eq!(list_versions(&list, "1.21.1").default_version.as_deref(), Some("HD_U+J1"));
        assert!(list_versions(&list, "9.9.9").versions.is_empty());
    }
    #[test]
    fn site_list_adds_but_never_replaces() {
        let files = |items: &[(&str, &str)]| -> BTreeMap<String, String> {
            items.iter().map(|(v, h)| (v.to_string(), h.to_string())).collect()
        };
        let (old, new) = ("a".repeat(40), "B".repeat(40));
        let list = merged(
            Hashes::from([("1.21.1".into(), files(&[("HD_U+J1", &old)]))]),
            Hashes::from([
                ("1.21.1".into(), files(&[("HD_U+J1", &new), ("HD_U+J2", &new), ("HD_U+J3", "x"), ("../x", &new)])),
                ("../1".into(), files(&[("HD_U+J1", &new)])),
            ]),
        );
        assert_eq!(list.len(), 1);
        assert_eq!(list["1.21.1"], files(&[("HD_U+J1", &old), ("HD_U+J2", &new.to_lowercase())]));
    }
    #[test]
    fn merge_uses_launchwrapper_and_tweaker() {
        let vanilla = json!({"id":"1.21.1","mainClass":"net.minecraft.client.main.Main","arguments":{"jvm":[],"game":["--version","${version_name}"]},"libraries":[{"name":"a:b:1"}]});
        let child = json!({"inheritsFrom":"1.21.1","libraries":[library("optifine:OptiFine:1.21.1_HD_U_J1","optifine/OptiFine/1.21.1_HD_U_J1/OptiFine-1.21.1_HD_U_J1.jar")]});
        let merged = merge(&vanilla, &child, "1.21.1").unwrap();
        assert_eq!(merged["mainClass"], "net.minecraft.launchwrapper.Launch");
        assert_eq!(merged["arguments"]["game"].as_array().unwrap().len(), 4);
        assert_eq!(merged["libraries"].as_array().unwrap().len(), 2);
    }
}
