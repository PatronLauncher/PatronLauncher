//! Fabric'in "Incompatible mods" ve bozuk mod çökmelerini oyun günlüğünden tanır, oyuncuya anlaşılır bir
//! düzeltme planı çıkarır ve uygular. Temel modlara (PClient, performans paketi) asla dokunulmaz; hiçbir mod silinmez.
use serde::Serialize;
use std::path::Path;

#[derive(Debug, Clone, Default, PartialEq, Serialize)]
pub struct ModRef {
    pub id: String,
    pub name: String,
}

#[derive(Debug, Clone, Default, PartialEq, Serialize)]
pub struct Diagnosis {
    /// Çakışmaya karışan modlar (görünen adlarıyla).
    pub involved: Vec<ModRef>,
    /// Fabric'in "değiştir" dediği modlar.
    pub replace: Vec<String>,
    /// Fabric'in "kaldır" dediği modlar.
    pub remove: Vec<String>,
    /// Eksik bağımlılıklar.
    pub add: Vec<String>,
    /// Okunamayan (bozuk) mod dosyalarının adları.
    pub corrupt: Vec<String>,
    /// Fabric'in insan için yazdığı metin (Ayrıntılar).
    pub details: String,
}

fn re(pattern: &str) -> regex::Regex {
    regex::Regex::new(pattern).expect("sabit desen")
}

/// Günlükte Fabric'in mod çözümleme hatası varsa tanısı; başka çökmelerde None.
/// Oyun açılırken çöken mod: Fabric giriş noktası hatası ya da mixin uygulama hatası.
static RUNTIME: std::sync::LazyLock<regex::Regex> = std::sync::LazyLock::new(|| {
    re(r"Could not execute entrypoint stage '\w+' due to errors, provided by '([^']+)'|Mixin \[[^\]]* from mod ([\w.-]+)\] from phase|Mixin apply for mod ([\w.-]+) failed|Critical injection failure: .* from mod ([\w.-]+) failed injection check")
});
/// İki mod aynı yeri değiştirmek istiyor; biri atlanır ve çoğunlukla açılışta çöker.
static CONFLICT: std::sync::LazyLock<regex::Regex> =
    std::sync::LazyLock::new(|| re(r"conflict\. Skipping .*? from mod ([\w.-]+)->.* already redirected by .*? from mod ([\w.-]+)->"));
static DEP: std::sync::LazyLock<regex::Regex> = std::sync::LazyLock::new(|| re(r"[A-Z_]+ (\S+) \S+ \{\w+ (\S+) @"));
static FIX: std::sync::LazyLock<regex::Regex> =
    std::sync::LazyLock::new(|| re(r"Fix: add \[(.*?)\], remove \[(.*?)\], replace \[(.*)\]\s*$"));
/// Bozuk jar iki biçimde yazılır: "Error analyzing [yol]" ve "Error reading fabric.mod.json file for mod at yol:".
static BROKEN: std::sync::LazyLock<regex::Regex> = std::sync::LazyLock::new(|| {
    re(r"Error analyzing \[([^\]]+)\]|Error reading fabric\.mod\.json file for mod at (.+?\.jar)")
});

pub fn parse(log: &str) -> Option<Diagnosis> {
    let resolution = log.contains("Incompatible mods found!") || log.contains("Mod resolution failed");
    if !resolution && !RUNTIME.is_match(log) {
        return None;
    }
    let mut ids = std::collections::BTreeSet::new();
    let mut d = Diagnosis::default();
    let mut runtime_at = None;
    let lines: Vec<&str> = log.lines().collect();
    for (index, line) in lines.iter().enumerate() {
        if line.contains("]: Reason: [") || line.contains("]: Immediate reason: [") {
            for c in DEP.captures_iter(line) {
                ids.insert(c[1].to_owned());
                ids.insert(c[2].to_owned());
            }
        }
        if let Some(c) = FIX.captures(line) {
            d.add.extend(re(r"add:(\S+)").captures_iter(&c[1]).map(|m| m[1].to_owned()));
            d.remove.extend(re(r"(?:^|, )\[?([^\s\[\],]+) ").captures_iter(&c[2]).map(|m| m[1].to_owned()));
            d.replace.extend(re(r"(?:^|\], )\[(\S+) ").captures_iter(&c[3]).map(|m| m[1].to_owned()));
        }
        for c in RUNTIME.captures_iter(line) {
            let id = (1..=4).find_map(|i| c.get(i)).map(|m| m.as_str().to_owned()).unwrap_or_default();
            if !id.is_empty() && !d.remove.contains(&id) {
                ids.insert(id.clone());
                d.remove.push(id);
                runtime_at.get_or_insert(index);
            }
        }
        for c in BROKEN.captures_iter(line) {
            let path = c.get(1).or_else(|| c.get(2)).map(|m| m.as_str()).unwrap_or_default();
            let file = path.rsplit(['\\', '/']).next().unwrap_or_default().to_owned();
            if !file.is_empty() && !d.corrupt.contains(&file) {
                d.corrupt.push(file);
            }
        }
    }
    // Çöken mod başka bir modla çakıştıysa o da karışanlar arasındadır (çöken PClient ise suçlu odur).
    for c in CONFLICT.captures_iter(log) {
        if d.remove.iter().any(|id| *id == c[1] || *id == c[2]) {
            ids.insert(c[1].to_owned());
            ids.insert(c[2].to_owned());
        }
    }
    ids.extend(d.add.iter().cloned());
    let mut names = std::collections::HashMap::new();
    for c in re(r"[Mm]od '([^']+)' \(([^)\s]+)\)").captures_iter(log) {
        names.insert(c[2].to_owned(), c[1].to_owned());
    }
    d.involved = ids
        .into_iter()
        .map(|id| ModRef { name: names.get(&id).cloned().unwrap_or_else(|| id.clone()), id })
        .collect();
    // Fabric'in insan metni: istisna satırından yığın izine kadar.
    if let Some(at) = log.find("FormattedException: ") {
        let text = &log[at + "FormattedException: ".len()..];
        d.details = text
            .lines()
            .take_while(|l| !l.trim_start().starts_with("at "))
            .collect::<Vec<_>>()
            .join("\n")
            .trim()
            .to_owned();
    } else if let Some(at) = runtime_at {
        // Çöken modun satırı ve sebepleri (yığın izi satırları atlanır).
        d.details = lines[at..]
            .iter()
            .filter(|l| !l.trim_start().starts_with("at ") && !l.trim_start().starts_with("..."))
            .take(8)
            .copied()
            .collect::<Vec<_>>()
            .join("\n");
    }
    Some(d)
}

/// Oyun klasöründeki son oyun çıktısı (son 2 MB): önce launcher'ın günlüğü, boşsa Minecraft'ın `latest.log`'u.
/// `since`ten önce yazılmış (eski bir açılışa ait) günlük okunmaz.
pub fn read_log(game_dir: &Path, since: std::time::SystemTime) -> Option<String> {
    const LIMIT: u64 = 2 * 1024 * 1024;
    for name in ["patronlauncher-game.log", "logs/latest.log"] {
        use std::io::{Read, Seek, SeekFrom};
        let Ok(mut file) = std::fs::File::open(game_dir.join(name)) else { continue };
        let Ok(meta) = file.metadata() else { continue };
        let len = meta.len();
        if len == 0 || meta.modified().is_ok_and(|t| t < since) {
            continue;
        }
        let _ = file.seek(SeekFrom::Start(len.saturating_sub(LIMIT)));
        let mut bytes = vec![];
        if file.read_to_end(&mut bytes).is_ok() {
            return Some(String::from_utf8_lossy(&bytes).into_owned());
        }
    }
    None
}

#[derive(Debug, Clone, PartialEq, Serialize)]
pub enum Kind {
    /// PClient ya da performans paketi: asla dokunulmaz.
    Base,
    /// Launcher/PClient mağazasından kurulmuş (manifestte).
    Store { project: String, installed_at: u64 },
    /// Oyuncunun elle attığı dosya.
    Manual,
}

#[derive(Debug, Clone, PartialEq, Serialize)]
pub struct Jar {
    pub file: String,
    pub id: String,
    pub kind: Kind,
}

#[derive(Debug, Clone, PartialEq, Serialize)]
#[serde(tag = "action", rename_all = "snake_case")]
pub enum Step {
    Update { id: String, name: String, project: String },
    Install { id: String },
    Disable { id: String, name: String, project: String },
    SetAside { id: String, name: String, file: String },
    Reinstall { name: String, project: String },
}

/// Tanıdan düzeltme adımları; işlenecek kullanıcı modu yoksa boş.
pub fn plan(diag: &Diagnosis, jars: &[Jar], can_update: bool) -> Vec<Step> {
    let name = |id: &str| {
        diag.involved.iter().find(|m| m.id == id).map(|m| m.name.clone()).unwrap_or_else(|| id.to_owned())
    };
    let by_id = |id: &str| jars.iter().find(|j| !j.id.is_empty() && j.id == id);
    // Kullanıcı modunu devre dışı bırakan adım (temel modda None).
    let off = |j: &Jar| match &j.kind {
        Kind::Base => None,
        Kind::Store { project, .. } => Some(Step::Disable { id: j.id.clone(), name: name(&j.id), project: project.clone() }),
        Kind::Manual => Some(Step::SetAside { id: j.id.clone(), name: name(&j.id), file: j.file.clone() }),
    };
    let mut steps: Vec<Step> = vec![];
    let mut push = |step: Step, steps: &mut Vec<Step>| {
        if !steps.contains(&step) {
            steps.push(step);
        }
    };
    // 1. Bozuk dosyalar.
    for file in &diag.corrupt {
        match jars.iter().find(|j| &j.file == file).map(|j| &j.kind) {
            Some(Kind::Store { project, .. }) => push(Step::Reinstall { name: file.clone(), project: project.clone() }, &mut steps),
            Some(Kind::Manual) => {
                let id = jars.iter().find(|j| &j.file == file).map(|j| j.id.clone()).unwrap_or_default();
                push(Step::SetAside { id, name: file.clone(), file: file.clone() }, &mut steps)
            }
            _ => {}
        }
    }
    let user = |j: &&Jar| !matches!(j.kind, Kind::Base);
    // 2. Eksik bağımlılıklar: mağazadan kurulabiliyorsa kur, değilse isteyen kullanıcı modunu kapat.
    for dep in &diag.add {
        let requirers: Vec<&Jar> = diag.involved.iter().filter(|m| &m.id != dep).filter_map(|m| by_id(&m.id)).filter(user).collect();
        if requirers.is_empty() {
            continue;
        }
        if can_update && requirers.iter().any(|j| matches!(j.kind, Kind::Store { .. })) {
            push(Step::Install { id: dep.clone() }, &mut steps);
        } else {
            for j in requirers {
                if let Some(s) = off(j) {
                    push(s, &mut steps);
                }
            }
        }
    }
    // 3. Fabric'in değiştir/kaldır dediği kullanıcı modları.
    let targets: Vec<&String> = diag.replace.iter().chain(&diag.remove).collect();
    let user_targets: Vec<&Jar> = targets.iter().filter_map(|id| by_id(id)).filter(user).collect();
    for j in &user_targets {
        match &j.kind {
            Kind::Store { project, .. } if can_update && diag.replace.contains(&j.id) => {
                push(Step::Update { id: j.id.clone(), name: name(&j.id), project: project.clone() }, &mut steps)
            }
            _ => {
                if let Some(s) = off(j) {
                    push(s, &mut steps);
                }
            }
        }
    }
    // 4. Hedefler temel modsa: çakışmaya karışan en yeni kullanıcı modu kapatılır.
    if steps.is_empty() && diag.add.is_empty() && diag.corrupt.is_empty() {
        let newest = diag
            .involved
            .iter()
            .filter_map(|m| by_id(&m.id))
            .filter(user)
            .max_by_key(|j| match j.kind {
                Kind::Store { installed_at, .. } => installed_at,
                _ => 0,
            });
        if let Some(s) = newest.and_then(off) {
            push(s, &mut steps);
        }
    }
    steps
}

/// Elle atılmış uyumsuz modların taşındığı klasör (oyun klasöründe).
pub const DISABLED: &str = "patron-disabled-mods";

#[derive(Debug, Clone)]
pub enum Target {
    Pclient { mc: String },
    Profile(crate::model::Profile),
}

#[derive(Debug, Clone, PartialEq, Serialize)]
pub struct CrashReport {
    pub pclient: bool,
    pub profile: Option<uuid::Uuid>,
    pub diagnosis: Diagnosis,
    pub steps: Vec<Step>,
    pub fixable: bool,
}

impl Target {
    fn game_dir(&self, root: &Path) -> std::path::PathBuf {
        match self {
            Target::Pclient { .. } => crate::pclient::game_dir(root),
            Target::Profile(p) => crate::profiles::dir(root, p),
        }
    }
    /// Mağaza manifestinin bulunduğu klasör.
    fn store_dir(&self, root: &Path) -> std::path::PathBuf {
        match self {
            Target::Pclient { mc } => crate::pclient_mods::store(root, mc),
            Target::Profile(p) => crate::profiles::dir(root, p),
        }
    }
    fn prefix(&self) -> &'static str {
        match self {
            Target::Pclient { .. } => crate::pclient_mods::PREFIX,
            Target::Profile(_) => "",
        }
    }
    fn manifest(&self, root: &Path) -> Option<crate::mods::Manifest> {
        let dir = self.store_dir(root);
        dir.join("mods.lock.json").is_file().then(|| crate::mods::read(&dir).ok()).flatten()
    }
}

/// Oyun klasöründeki modlar: kimlikleri ve türleri.
pub fn inventory(mods: &Path, manifest: Option<&crate::mods::Manifest>, prefix: &str) -> Vec<Jar> {
    let Ok(entries) = std::fs::read_dir(mods) else { return vec![] };
    let mut jars: Vec<Jar> = entries
        .flatten()
        .filter(|e| e.file_type().is_ok_and(|t| t.is_file()))
        .filter_map(|e| {
            let file = e.file_name().into_string().ok()?;
            if !file.to_ascii_lowercase().ends_with(".jar") {
                return None;
            }
            let id = crate::pclient::fabric_meta(&e.path()).map(|m| m.id).unwrap_or_default();
            let kind = if file == "PClient.jar" || file.starts_with("PatronPerf-") {
                Kind::Base
            } else if let Some(entry) = file
                .strip_prefix(prefix)
                .and_then(|name| manifest?.entries.iter().find(|en| en.filename == name))
            {
                Kind::Store { project: entry.project_id.clone(), installed_at: entry.installed_at }
            } else {
                Kind::Manual
            };
            Some(Jar { file, id, kind })
        })
        .collect();
    jars.sort_by(|a, b| a.file.cmp(&b.file));
    jars
}

/// Oyun klasöründeki günlükten tanı ve düzeltme planı; tanınan bir mod hatası yoksa None.
pub fn report(root: &Path, target: &Target, since: std::time::SystemTime) -> Option<CrashReport> {
    let game = target.game_dir(root);
    let diagnosis = parse(&read_log(&game, since)?)?;
    let jars = inventory(&game.join("mods"), target.manifest(root).as_ref(), target.prefix());
    let steps = plan(&diagnosis, &jars, matches!(target, Target::Pclient { .. }));
    Some(CrashReport {
        pclient: matches!(target, Target::Pclient { .. }),
        profile: match target {
            Target::Profile(p) => Some(p.id),
            Target::Pclient { .. } => None,
        },
        fixable: !steps.is_empty(),
        diagnosis,
        steps,
    })
}

/// Mağaza modunu ve ona (dolaylı) bağlı etkin modları kapatır. Her adımda, kümede artık hiçbir etkin modun
/// istemediği bir mod kapatılır (elmas bağımlılıklarda da sıra doğru kalır). Zaten kapalıysa bir şey yapmaz.
fn disable(dir: &Path, project: &str) -> anyhow::Result<Vec<String>> {
    let manifest = crate::mods::read(dir)?;
    let mut set = vec![project.to_owned()];
    let mut i = 0;
    while i < set.len() {
        let current = set[i].clone();
        for e in manifest.entries.iter().filter(|e| e.enabled && e.requires.contains(&current)) {
            if !set.contains(&e.project_id) {
                set.push(e.project_id.clone());
            }
        }
        i += 1;
    }
    let mut done = vec![];
    loop {
        let m = crate::mods::read(dir)?;
        let enabled = |id: &str| m.entries.iter().any(|e| e.project_id == id && e.enabled);
        let remaining: Vec<&String> = set.iter().filter(|id| enabled(id)).collect();
        if remaining.is_empty() {
            break;
        }
        let next = remaining
            .iter()
            .find(|id| !m.entries.iter().any(|e| e.enabled && &&e.project_id != *id && e.requires.contains(id)))
            .ok_or_else(|| anyhow::anyhow!("Modlar birbirine döngüsel olarak bağlı; kapatılamadı."))?;
        crate::mods::toggle(dir, next, false)?;
        done.push((*next).clone());
    }
    Ok(done)
}

/// Bozuk mağaza dosyasını sağlama denetimi yapmadan kenara alır ve kaydını manifestten çıkarır. Kaydın sürüm
/// kimliğini döner (kayıt yoksa None).
fn drop_corrupt(store: &Path, game: &Path, project: &str) -> anyhow::Result<Option<String>> {
    let mut manifest = crate::mods::read(store)?;
    let Some(at) = manifest.entries.iter().position(|e| e.project_id == project) else { return Ok(None) };
    let entry = manifest.entries.remove(at);
    let name = format!("{}{}", entry.filename, if entry.enabled { "" } else { ".disabled" });
    anyhow::ensure!(!name.contains(['\\', '/', ':']), "Geçersiz mod dosyası adı.");
    let file = store.join("mods").join(&name);
    if std::fs::symlink_metadata(&file).is_ok_and(|m| m.is_file()) {
        let folder = game.join(DISABLED);
        std::fs::create_dir_all(&folder)?;
        let mut to = folder.join(&entry.filename);
        let mut n = 2;
        while to.exists() {
            to = folder.join(format!("{n}-{}", entry.filename));
            n += 1;
        }
        std::fs::rename(&file, to)?;
    }
    crate::profiles::atomic_write(&store.join("mods.lock.json"), &serde_json::to_vec_pretty(&manifest)?)?;
    Ok(Some(entry.version_id))
}

/// Elle atılmış jar'ı oyun klasöründeki `patron-disabled-mods/` klasörüne taşır (yalnızca `mods/` içindekiler).
pub(crate) fn set_aside(game: &Path, file: &str) -> anyhow::Result<bool> {
    anyhow::ensure!(
        !file.is_empty() && !file.contains(['\\', '/', ':']) && file != "." && file != "..",
        "Geçersiz mod dosyası adı."
    );
    let from = game.join("mods").join(file);
    if !std::fs::symlink_metadata(&from).is_ok_and(|m| m.is_file()) {
        // Önceki bir denemede zaten kenara alınmış.
        return Ok(false);
    }
    let folder = game.join(DISABLED);
    std::fs::create_dir_all(&folder)?;
    let mut to = folder.join(file);
    let mut n = 2;
    while to.exists() {
        to = folder.join(format!("{n}-{file}"));
        n += 1;
    }
    std::fs::rename(from, to)?;
    Ok(true)
}

/// Bir kimliğe bağımlı olan oyun klasöründeki modlar (eksik bağımlılık kurulamazsa kapatılacaklar).
fn requirers(game: &Path, dep: &str, manifest: Option<&crate::mods::Manifest>, prefix: &str) -> Vec<Jar> {
    inventory(&game.join("mods"), manifest, prefix)
        .into_iter()
        .filter(|j| !matches!(j.kind, Kind::Base))
        .filter(|j| {
            crate::pclient::fabric_meta(&game.join("mods").join(&j.file)).is_ok_and(|m| m.depends.contains_key(dep))
        })
        .collect()
}

/// PClient mağazasındaki modu yeni bir sürüme geçirir; olmazsa eski sürüm geri kurulur ve hata döner.
fn update(root: &Path, mc: &str, project: &str, java: u32) -> anyhow::Result<bool> {
    use crate::modrinth::Source;
    let dir = crate::pclient_mods::store(root, mc);
    let current = crate::mods::read(&dir)?
        .entries
        .into_iter()
        .find(|e| e.project_id == project)
        .map(|e| e.version_id)
        .ok_or_else(|| anyhow::anyhow!("Mod depoda yok"))?;
    let versions = crate::modrinth::ranked(
        crate::modrinth::Api.versions(project)?,
        mc,
        crate::modrinth::loader_keys(crate::model::Loader::Fabric, mc),
    );
    let Some(newest) = versions.first().filter(|v| v.id != current) else { return Ok(false) };
    crate::pclient_mods::remove(root, mc, project)?;
    crate::pclient_mods::sync(root, mc)?;
    if let Err(error) = crate::pclient_mods::install(root, mc, project, Some(&newest.id), java) {
        let _ = crate::pclient_mods::install(root, mc, project, Some(&current), java);
        return Err(error);
    }
    Ok(true)
}

fn aside_line(name: &str, moved: bool) -> String {
    if moved { format!("{name} kenara alındı ({DISABLED} klasörü).") } else { format!("{name} zaten kenarda.") }
}

fn off_line(name: &str, closed: &[String]) -> String {
    if closed.len() > 1 {
        format!("{name} ve ona bağlı {} mod kapatıldı.", closed.len() - 1)
    } else {
        format!("{name} kapatıldı.")
    }
}

fn step_label(step: &Step) -> &str {
    match step {
        Step::Update { name, .. } | Step::Disable { name, .. } | Step::SetAside { name, .. } | Step::Reinstall { name, .. } => name,
        Step::Install { id } => id,
    }
}

/// Tek bir adımı uygular; oyuncuya gösterilecek satırları döner.
fn apply_step(root: &Path, target: &Target, step: &Step, java: u32) -> anyhow::Result<Vec<String>> {
    let game = target.game_dir(root);
    let store = target.store_dir(root);
    let off = |project: &str, name: &str| -> anyhow::Result<String> { Ok(off_line(name, &disable(&store, project)?)) };
    Ok(match (step, target) {
        (Step::SetAside { name, file, .. }, _) => vec![aside_line(name, set_aside(&game, file)?)],
        (Step::Disable { project, name, .. }, _) => vec![off(project, name)?],
        (Step::Update { project, name, .. }, Target::Pclient { mc }) => match update(root, mc, project, java) {
            Ok(true) => vec![format!("{name} uyumlu sürüme güncellendi.")],
            _ => vec![off(project, name)?],
        },
        (Step::Update { project, name, .. }, Target::Profile(_)) => vec![off(project, name)?],
        (Step::Reinstall { project, name }, Target::Pclient { mc }) => {
            let version = drop_corrupt(&store, &game, project)?;
            crate::pclient_mods::sync(root, mc)?;
            match crate::pclient_mods::install(root, mc, project, version.as_deref(), java) {
                Ok(_) => vec![format!("{name} yeniden indirildi.")],
                Err(error) => vec![format!("{name} yeniden indirilemedi: {error:#}")],
            }
        }
        (Step::Reinstall { project, name }, Target::Profile(_)) => {
            drop_corrupt(&store, &game, project)?;
            vec![aside_line(name, true)]
        }
        (Step::Install { id }, _) => {
            let installed = match target {
                Target::Pclient { mc } => crate::pclient_mods::install(root, mc, id, None, java).is_ok(),
                Target::Profile(_) => false,
            };
            if installed {
                return Ok(vec![format!("Eksik {id} kuruldu.")]);
            }
            let manifest = target.manifest(root);
            let mut lines = vec![];
            for j in requirers(&game, id, manifest.as_ref(), target.prefix()) {
                lines.push(match &j.kind {
                    Kind::Store { project, .. } => off(project, &j.id)?,
                    _ => aside_line(&j.id, set_aside(&game, &j.file)?),
                });
            }
            lines
        }
    })
}

/// Planı uygular; her adım için oyuncuya gösterilecek satırlar döner. Başarısız adım bir satıra dönüşür ve
/// sonraki adımlar yine uygulanır; plan yeniden çalıştırılabilir (yapılmış adımlar atlanır).
pub fn apply(root: &Path, target: &Target, steps: &[Step], java: u32) -> anyhow::Result<Vec<String>> {
    let mut lines = vec![];
    for step in steps {
        match apply_step(root, target, step, java) {
            Ok(done) => lines.extend(done),
            Err(error) => lines.push(format!("{} düzeltilemedi: {error:#}", step_label(step))),
        }
    }
    Ok(lines)
}

#[cfg(test)]
mod tests {
    use super::*;

    const SODIUM_IRIS: &str = "[21:17:29] [main/WARN]: Mod resolution failed
[21:17:29] [main/INFO]: Immediate reason: [HARD_DEP iris 1.11.7+mc26.3 {depends sodium @ [0.9.x]}, NEG_HARD_DEP sodium 0.9.3-beta.4+mc26.3 {breaks iris @ [<=1.11.7]}, ROOT_FORCELOAD_SINGLE iris 1.11.7+mc26.3]
[21:17:29] [main/INFO]: Reason: [NEG_HARD_DEP sodium 0.9.3-beta.4+mc26.3 {breaks iris @ [<=1.11.7]}]
[21:17:29] [main/INFO]: Fix: add [], remove [], replace [[sodium 0.9.3-beta.4+mc26.3] -> add:sodium 0.9- ([[0.9-,0.10-)])]
[21:17:29] [main/ERROR]: Incompatible mods found!
net.fabricmc.loader.impl.FormattedException: Some of your mods are incompatible with the game or each other!
A potential solution has been determined, this may resolve your problem:
\t - Replace mod 'Sodium' (sodium) 0.9.3-beta.4+mc26.3 with any 0.9.x version that is compatible with:
\t\t - iris 1.11.7+mc26.3
More details:
\t - Mod 'Sodium' (sodium) 0.9.3-beta.4+mc26.3 is incompatible with version 1.11.7 or earlier of mod 'Iris' (iris), yet a conflicting version is present: 1.11.7+mc26.3!
\tat net.fabricmc.loader.impl.FormattedException.ofLocalized(FormattedException.java:51)
\tat net.fabricmc.loader.impl.FabricLoaderImpl.load(FabricLoaderImpl.java:207)
";
    const COSMETICA: &str = "[02:37:51] [main/WARN]: Mod resolution failed
[02:37:51] [main/INFO]: Immediate reason: [NEG_HARD_DEP cosmetica 2.0.2-26.3 {breaks capes @ [*]}, ROOT_FORCELOAD_SINGLE capes 1.5.10+26.3, ROOT_FORCELOAD_SINGLE cosmetica 2.0.2-26.3]
[02:37:51] [main/INFO]: Reason: [NEG_HARD_DEP cosmetica 2.0.2-26.3 {breaks capes @ [*]}]
[02:37:51] [main/INFO]: Fix: add [], remove [], replace [[cosmetica 2.0.2-26.3] -> add:cosmetica 1 ([(-∞,∞)])]
[02:37:51] [main/ERROR]: Incompatible mods found!
net.fabricmc.loader.impl.FormattedException: Some of your mods are incompatible with the game or each other!
More details:
\t - Mod 'Cosmetica' (cosmetica) 2.0.2-26.3 is incompatible with any version of mod 'Capes' (capes), yet a conflicting version is present: 1.5.10+26.3!
\tat net.fabricmc.loader.impl.FormattedException.ofLocalized(FormattedException.java:51)
";
    const CORRUPT: &str = "[16:25:02] [main/ERROR]: Incompatible mods found!
net.fabricmc.loader.impl.FormattedException: net.fabricmc.loader.impl.discovery.ModResolutionException: Mod discovery failed!
\tat net.fabricmc.loader.impl.FormattedException.ofLocalized(FormattedException.java:63)
\tSuppressed: java.lang.RuntimeException: java.lang.RuntimeException: Error analyzing [C:\\Users\\x\\AppData\\Roaming\\#PatronLauncher\\instances\\8b66\\mods\\malilib-fabric-1.21.11-0.27.1.jar]: java.util.zip.ZipException: zip END header not found
";
    const MISSING: &str = "[10:00:00] [main/WARN]: Mod resolution failed
[10:00:00] [main/INFO]: Immediate reason: [HARD_DEP jade 21.1.6 {depends fabric-api @ [*]}]
[10:00:00] [main/INFO]: Reason: [HARD_DEP jade 21.1.6 {depends fabric-api @ [*]}]
[10:00:00] [main/INFO]: Fix: add [add:fabric-api 1 ([(-∞,∞)])], remove [], replace []
[10:00:00] [main/ERROR]: Incompatible mods found!
net.fabricmc.loader.impl.FormattedException: Some of your mods are incompatible with the game or each other!
More details:
\t - Mod 'Jade' (jade) 21.1.6 requires any version of fabric-api, which is missing!
\tat net.fabricmc.loader.impl.FormattedException.ofLocalized(FormattedException.java:51)
";

    fn ids(v: &[ModRef]) -> Vec<(&str, &str)> {
        v.iter().map(|m| (m.id.as_str(), m.name.as_str())).collect()
    }

    #[test]
    fn parses_sodium_iris_replace() {
        let d = parse(SODIUM_IRIS).unwrap();
        assert_eq!(ids(&d.involved), [("iris", "Iris"), ("sodium", "Sodium")]);
        assert_eq!(d.replace, ["sodium"]);
        assert!(d.remove.is_empty() && d.add.is_empty() && d.corrupt.is_empty());
        assert!(d.details.starts_with("Some of your mods are incompatible"));
        assert!(!d.details.contains("FormattedException.java"));
    }

    #[test]
    fn parses_breaks_any_version() {
        let d = parse(COSMETICA).unwrap();
        assert_eq!(ids(&d.involved), [("capes", "Capes"), ("cosmetica", "Cosmetica")]);
        assert_eq!(d.replace, ["cosmetica"]);
    }

    #[test]
    fn parses_corrupt_jar() {
        let d = parse(CORRUPT).unwrap();
        assert_eq!(d.corrupt, ["malilib-fabric-1.21.11-0.27.1.jar"]);
    }

    #[test]
    fn parses_unreadable_mod_metadata() {
        let log = "[17:33:09] [main/ERROR]: Incompatible mods found!
net.fabricmc.loader.impl.FormattedException: net.fabricmc.loader.impl.discovery.ModResolutionException: Mod discovery failed!
	at net.fabricmc.loader.impl.FormattedException.ofLocalized(FormattedException.java:63)
Caused by: net.fabricmc.loader.impl.metadata.ParseMetadataException: Error reading fabric.mod.json file for mod at C:\\Users\\x\\AppData\\Roaming\\#PatronLauncher\\pclient\\game\\mods\\fabric-language-kotlin-1.13.3+kotlin.2.1.21.jar: java.util.zip.ZipException: ZipFile invalid LOC header (bad signature)
";
        assert_eq!(parse(log).unwrap().corrupt, ["fabric-language-kotlin-1.13.3+kotlin.2.1.21.jar"]);
    }

    #[test]
    fn parses_mod_that_crashes_at_startup() {
        let log = "[18:26:43] [Render thread/ERROR]: Unreported exception thrown!
---- Minecraft Crash Report ----
java.lang.RuntimeException: Could not execute entrypoint stage 'client' due to errors, provided by 'cateyes' at 'com.tee_six.cateyes.CatEyes'!
\tat net.fabricmc.loader.impl.util.ExceptionUtil.gatherExceptions(ExceptionUtil.java:33)
Caused by: java.lang.NoSuchMethodError: 'void net.minecraft.class_304.<init>(java.lang.String, net.minecraft.class_3675$class_307, int, java.lang.String)'
";
        let d = parse(log).unwrap();
        assert_eq!(d.remove, ["cateyes"]);
        assert_eq!(ids(&d.involved), [("cateyes", "cateyes")]);
        assert!(d.details.contains("NoSuchMethodError"));
    }

    #[test]
    fn parses_mixin_failure() {
        let log = "Caused by: org.spongepowered.asm.mixin.throwables.MixinApplyError: Mixin [shulkerboxtooltip.mixins.json:client.ScreenMixin from mod shulkerboxtooltip] from phase [DEFAULT] in config [shulkerboxtooltip.mixins.json] FAILED during APPLY
";
        assert_eq!(parse(log).unwrap().remove, ["shulkerboxtooltip"]);
        let other = "[main/ERROR]: Mixin apply for mod litematica failed litematica.mixins.json:MixinX -> net.minecraft.class_1: x";
        assert_eq!(parse(other).unwrap().remove, ["litematica"]);
    }

    /// Oyuncunun günlüğü: AxolotlClient ile PClient aynı yeri değiştirince 1.8.9 hiç açılmadı, düzeltme önerilmedi.
    const CONFLICT_LOG: &str = "[22:04:01] [Client thread/WARN]: @Redirect conflict. Skipping axolotlclient.mixins.json:GameRendererMixin from mod axolotlclient->@Redirect::axolotlclient$setGamma(Lnet/minecraft/class_347;)F with priority 1000, already redirected by pclient.mixins.json:GameRendererMixin from mod pclient->@Redirect::pclient$gamma(Lnet/minecraft/class_347;)F with priority 1000
Caused by: org.spongepowered.asm.mixin.injection.throwables.InjectionError: Critical injection failure: Redirector axolotlclient$setGamma(Lnet/minecraft/class_347;)F in axolotlclient.mixins.json:GameRendererMixin from mod axolotlclient failed injection check, (0/1) succeeded. Scanned 0 target(s). Using refmap AxolotlClient-refmap.json
";

    #[test]
    fn a_mod_that_clashes_with_another_is_turned_off() {
        let store = |file: &str, id: &str| Jar { file: file.into(), id: id.into(), kind: Kind::Store { project: format!("p-{id}"), installed_at: 1 } };
        let jars = [Jar { file: "PClient.jar".into(), id: "pclient".into(), kind: Kind::Base }, store("PatronMod-a.jar", "axolotlclient"), store("PatronMod-k.jar", "ksyxis")];
        let off = [Step::Disable { id: "axolotlclient".into(), name: "axolotlclient".into(), project: "p-axolotlclient".into() }];
        let d = parse(CONFLICT_LOG).unwrap();
        assert_eq!(d.remove, ["axolotlclient"]);
        assert_eq!(plan(&d, &jars, true), off);
        // PClient'ın mixin'i çökse de PClient'a dokunulmaz; çakıştığı mod kapatılır.
        let swapped = CONFLICT_LOG.replace("from mod axolotlclient failed injection", "from mod pclient failed injection");
        let d = parse(&swapped).unwrap();
        assert_eq!(d.remove, ["pclient"]);
        assert_eq!(plan(&d, &jars, true), off);
    }

    #[test]
    fn parses_missing_dependency() {
        let d = parse(MISSING).unwrap();
        assert_eq!(d.add, ["fabric-api"]);
        assert_eq!(ids(&d.involved), [("fabric-api", "fabric-api"), ("jade", "Jade")]);
    }

    #[test]
    fn unrelated_crash_is_none() {
        assert!(parse("[12:00:00] [Render thread/ERROR]: Unreported exception thrown!\njava.lang.NullPointerException").is_none());
        assert!(parse("").is_none());
    }

    fn temp() -> std::path::PathBuf {
        let dir = std::env::temp_dir().join(format!("patronlauncher-crash-{}", uuid::Uuid::new_v4()));
        std::fs::create_dir_all(&dir).unwrap();
        dir
    }
    fn profile() -> crate::model::Profile {
        crate::model::Profile {
            appearance: Default::default(),
            kind: crate::model::ProfileKind::Custom,
            id: uuid::Uuid::new_v4(),
            name: "Mods".into(),
            version: "1.21.11".into(),
            loader: crate::model::Loader::Fabric,
            loader_version: None,
        }
    }
    fn mod_jar(path: &std::path::Path, id: &str) {
        use std::io::Write;
        std::fs::create_dir_all(path.parent().unwrap()).unwrap();
        let mut zip = zip::ZipWriter::new(std::fs::File::create(path).unwrap());
        zip.start_file("fabric.mod.json", zip::write::SimpleFileOptions::default()).unwrap();
        zip.write_all(format!(r#"{{"id":"{id}","version":"1.0"}}"#).as_bytes()).unwrap();
        zip.finish().unwrap();
    }
    fn entry(project: &str, file: &str, requires: &[&str]) -> crate::mods::Entry {
        crate::mods::Entry {
            project_id: project.into(),
            version_id: format!("{project}-v1"),
            filename: file.into(),
            sha512: Some(format!("{:x}", <sha2::Sha512 as sha2::Digest>::digest(file.as_bytes()))),
            sha1: None,
            installed_at: 1,
            user_selected: true,
            enabled: true,
            requires: requires.iter().map(|s| s.to_string()).collect(),
            incompatible: vec![],
        }
    }

    #[test]
    fn set_aside_moves_manual_jar_into_disabled_folder() {
        let root = temp();
        let p = profile();
        let dir = crate::profiles::dir(&root, &p);
        mod_jar(&dir.join("mods/cosmetica.jar"), "cosmetica");
        let step = Step::SetAside { id: "cosmetica".into(), name: "Cosmetica".into(), file: "cosmetica.jar".into() };
        let done = apply(&root, &Target::Profile(p.clone()), &[step], 21).unwrap();
        assert!(!dir.join("mods/cosmetica.jar").exists());
        assert!(dir.join(DISABLED).join("cosmetica.jar").is_file());
        assert_eq!(done.len(), 1);
        std::fs::remove_dir_all(root).unwrap();
    }

    #[test]
    fn corrupt_path_outside_mods_is_ignored() {
        let root = temp();
        let p = profile();
        let dir = crate::profiles::dir(&root, &p);
        std::fs::create_dir_all(dir.join("mods")).unwrap();
        std::fs::write(dir.join("outside.jar"), b"keep").unwrap();
        let step = Step::SetAside { id: "".into(), name: "x".into(), file: "..\\outside.jar".into() };
        let _ = apply(&root, &Target::Profile(p.clone()), &[step], 21);
        assert!(dir.join("outside.jar").is_file());
        assert!(!dir.join(DISABLED).join("outside.jar").exists());
        std::fs::remove_dir_all(root).unwrap();
    }

    #[test]
    fn disable_store_mod_also_disables_dependents() {
        let root = temp();
        let p = profile();
        let dir = crate::profiles::dir(&root, &p);
        std::fs::create_dir_all(dir.join("mods")).unwrap();
        std::fs::write(dir.join("mods/a.jar"), b"a.jar").unwrap();
        std::fs::write(dir.join("mods/b.jar"), b"b.jar").unwrap();
        let manifest = crate::mods::Manifest { entries: vec![entry("A", "a.jar", &["B"]), entry("B", "b.jar", &[])] };
        crate::profiles::atomic_write(&dir.join("mods.lock.json"), &serde_json::to_vec(&manifest).unwrap()).unwrap();
        let step = Step::Disable { id: "b".into(), name: "B".into(), project: "B".into() };
        apply(&root, &Target::Profile(p.clone()), &[step], 21).unwrap();
        let after = crate::mods::read(&dir).unwrap();
        assert!(after.entries.iter().all(|e| !e.enabled), "{:?}", after.entries);
        std::fs::remove_dir_all(root).unwrap();
    }

    #[test]
    fn report_from_log_in_game_dir() {
        let root = temp();
        let p = profile();
        let dir = crate::profiles::dir(&root, &p);
        mod_jar(&dir.join("mods/capes.jar"), "capes");
        mod_jar(&dir.join("mods/cosmetica.jar"), "cosmetica");
        std::fs::write(dir.join("patronlauncher-game.log"), COSMETICA).unwrap();
        let report = report(&root, &Target::Profile(p.clone()), std::time::UNIX_EPOCH).unwrap();
        assert!(report.fixable && !report.pclient);
        assert_eq!(report.steps, [Step::SetAside { id: "cosmetica".into(), name: "Cosmetica".into(), file: "cosmetica.jar".into() }]);
        std::fs::write(dir.join("patronlauncher-game.log"), "java.lang.NullPointerException").unwrap();
        assert!(super::report(&root, &Target::Profile(p), std::time::UNIX_EPOCH).is_none());
        std::fs::remove_dir_all(root).unwrap();
    }

    /// Elle: gerçek veri klasöründe yalnızca tanı ve plan (hiçbir şey değiştirmez).
    #[test]
    #[ignore]
    fn real_plan_only() {
        let root = std::path::PathBuf::from(std::env::var("REAL_ROOT").unwrap());
        let report = report(&root, &Target::Pclient { mc: "1.21.11".into() }, std::time::UNIX_EPOCH).expect("tanı");
        println!("tanı: {:?}\nadımlar: {:?}\nayrıntı: {}", report.diagnosis.involved, report.steps, report.diagnosis.details);
    }

    /// Elle: gerçek oyunun çöktüğü kopya klasörde (`E2E_ROOT/pclient/game`) tanı ve düzeltme.
    #[test]
    #[ignore]
    fn real_crash_end_to_end() {
        let root = std::path::PathBuf::from(std::env::var("E2E_ROOT").unwrap());
        let target = Target::Pclient { mc: "1.21.11".into() };
        let report = report(&root, &target, std::time::UNIX_EPOCH).expect("tanı");
        println!("tanı: {:?}", report.diagnosis.involved);
        println!("adımlar: {:?}", report.steps);
        assert!(report.fixable);
        println!("sonuç: {:?}", apply(&root, &target, &report.steps, 21).unwrap());
    }

    #[test]
    fn old_log_is_not_reported() {
        let root = temp();
        let p = profile();
        let dir = crate::profiles::dir(&root, &p);
        mod_jar(&dir.join("mods/cosmetica.jar"), "cosmetica");
        std::fs::write(dir.join("patronlauncher-game.log"), COSMETICA).unwrap();
        let later = std::time::SystemTime::now() + std::time::Duration::from_secs(60);
        assert!(report(&root, &Target::Profile(p), later).is_none(), "oyun başlamadan düşen açılış eski günlüğü okumaz");
        std::fs::remove_dir_all(root).unwrap();
    }

    fn store_profile(entries: Vec<crate::mods::Entry>, files: &[(&str, &str)]) -> (std::path::PathBuf, crate::model::Profile, std::path::PathBuf) {
        let root = temp();
        let p = profile();
        let dir = crate::profiles::dir(&root, &p);
        std::fs::create_dir_all(dir.join("mods")).unwrap();
        for (file, body) in files {
            std::fs::write(dir.join("mods").join(file), body.as_bytes()).unwrap();
        }
        let manifest = crate::mods::Manifest { entries };
        crate::profiles::atomic_write(&dir.join("mods.lock.json"), &serde_json::to_vec(&manifest).unwrap()).unwrap();
        (root, p, dir)
    }

    #[test]
    fn disable_handles_diamond_dependencies() {
        let (root, p, dir) = store_profile(
            vec![entry("Y", "y.jar", &["S", "I"]), entry("I", "i.jar", &["S"]), entry("S", "s.jar", &[])],
            &[("y.jar", "y.jar"), ("i.jar", "i.jar"), ("s.jar", "s.jar")],
        );
        let step = Step::Disable { id: "s".into(), name: "S".into(), project: "S".into() };
        apply(&root, &Target::Profile(p), &[step], 21).unwrap();
        assert!(crate::mods::read(&dir).unwrap().entries.iter().all(|e| !e.enabled));
        std::fs::remove_dir_all(root).unwrap();
    }

    #[test]
    fn corrupt_store_jar_is_set_aside_without_hash_check() {
        let (root, p, dir) = store_profile(vec![entry("C", "c.jar", &[])], &[("c.jar", "truncated")]);
        let step = Step::Reinstall { name: "c.jar".into(), project: "C".into() };
        let lines = apply(&root, &Target::Profile(p), &[step], 21).unwrap();
        assert_eq!(lines.len(), 1);
        assert!(crate::mods::read(&dir).unwrap().entries.is_empty(), "bozuk kayıt manifestten çıkar");
        assert!(!dir.join("mods/c.jar").exists());
        assert!(dir.join(DISABLED).join("c.jar").is_file());
        std::fs::remove_dir_all(root).unwrap();
    }

    #[test]
    fn failed_step_does_not_stop_the_rest_and_retry_is_safe() {
        let (root, p, dir) = store_profile(vec![entry("B", "b.jar", &[])], &[("b.jar", "b.jar")]);
        mod_jar(&dir.join("mods/a.jar"), "a");
        let steps = [
            Step::SetAside { id: "gone".into(), name: "Gone".into(), file: "gone.jar".into() },
            Step::SetAside { id: "a".into(), name: "A".into(), file: "a.jar".into() },
            Step::Disable { id: "b".into(), name: "B".into(), project: "B".into() },
        ];
        let first = apply(&root, &Target::Profile(p.clone()), &steps, 21).unwrap();
        assert_eq!(first.len(), 3);
        assert!(dir.join(DISABLED).join("a.jar").is_file());
        assert!(crate::mods::read(&dir).unwrap().entries.iter().all(|e| !e.enabled));
        let again = apply(&root, &Target::Profile(p), &steps, 21).unwrap();
        assert_eq!(again.len(), 3, "ikinci deneme hata vermeden biter");
        std::fs::remove_dir_all(root).unwrap();
    }

    fn jar(id: &str, kind: Kind) -> Jar {
        Jar { file: format!("{id}.jar"), id: id.into(), kind }
    }
    fn store(project: &str, at: u64) -> Kind {
        Kind::Store { project: project.into(), installed_at: at }
    }
    fn diag(replace: &[&str], involved: &[&str]) -> Diagnosis {
        Diagnosis {
            involved: involved.iter().map(|i| ModRef { id: (*i).into(), name: i.to_uppercase() }).collect(),
            replace: replace.iter().map(|s| s.to_string()).collect(),
            ..Default::default()
        }
    }

    #[test]
    fn store_target_is_updated_when_possible() {
        let d = diag(&["cosmetica"], &["capes", "cosmetica"]);
        let jars = [jar("cosmetica", store("P1", 5)), jar("capes", store("P2", 1))];
        assert_eq!(plan(&d, &jars, true), [Step::Update { id: "cosmetica".into(), name: "COSMETICA".into(), project: "P1".into() }]);
    }

    #[test]
    fn store_target_is_disabled_without_updates() {
        let d = diag(&["cosmetica"], &["capes", "cosmetica"]);
        let jars = [jar("cosmetica", store("P1", 5)), jar("capes", Kind::Manual)];
        assert_eq!(plan(&d, &jars, false), [Step::Disable { id: "cosmetica".into(), name: "COSMETICA".into(), project: "P1".into() }]);
    }

    #[test]
    fn manual_target_is_set_aside() {
        let d = diag(&["cosmetica"], &["capes", "cosmetica"]);
        let jars = [jar("cosmetica", Kind::Manual)];
        assert_eq!(plan(&d, &jars, true), [Step::SetAside { id: "cosmetica".into(), name: "COSMETICA".into(), file: "cosmetica.jar".into() }]);
    }

    #[test]
    fn base_only_conflict_has_no_plan() {
        let d = diag(&["sodium"], &["iris", "sodium"]);
        let jars = [jar("sodium", Kind::Base), jar("iris", Kind::Base)];
        assert!(plan(&d, &jars, true).is_empty());
    }

    #[test]
    fn base_target_disables_newest_involved_user_mod() {
        let d = diag(&["sodium"], &["sodium", "old", "new"]);
        let jars = [jar("sodium", Kind::Base), jar("old", store("P-old", 1)), jar("new", store("P-new", 9))];
        assert_eq!(plan(&d, &jars, true), [Step::Disable { id: "new".into(), name: "NEW".into(), project: "P-new".into() }]);
    }

    #[test]
    fn corrupt_store_jar_reinstalled_manual_set_aside() {
        let d = Diagnosis { corrupt: vec!["a.jar".into(), "b.jar".into(), "c.jar".into()], ..Default::default() };
        let jars = [
            Jar { file: "a.jar".into(), id: "".into(), kind: store("PA", 1) },
            Jar { file: "b.jar".into(), id: "".into(), kind: Kind::Manual },
            Jar { file: "c.jar".into(), id: "".into(), kind: Kind::Base },
        ];
        assert_eq!(
            plan(&d, &jars, true),
            [
                Step::Reinstall { name: "a.jar".into(), project: "PA".into() },
                Step::SetAside { id: "".into(), name: "b.jar".into(), file: "b.jar".into() },
            ]
        );
    }

    #[test]
    fn missing_dependency_installs_when_store_else_disables_requirer() {
        let d = Diagnosis {
            add: vec!["fabric-api".into()],
            involved: vec![ModRef { id: "fabric-api".into(), name: "fabric-api".into() }, ModRef { id: "jade".into(), name: "Jade".into() }],
            ..Default::default()
        };
        let jars = [jar("jade", store("PJ", 3))];
        assert_eq!(plan(&d, &jars, true), [Step::Install { id: "fabric-api".into() }]);
        assert_eq!(plan(&d, &jars, false), [Step::Disable { id: "jade".into(), name: "Jade".into(), project: "PJ".into() }]);
    }
}
