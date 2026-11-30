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
pub fn parse(log: &str) -> Option<Diagnosis> {
    if !log.contains("Incompatible mods found!") && !log.contains("Mod resolution failed") {
        return None;
    }
    let mut ids = std::collections::BTreeSet::new();
    let dep = re(r"[A-Z_]+ (\S+) \S+ \{\w+ (\S+) @");
    let mut d = Diagnosis::default();
    for line in log.lines() {
        if line.contains("]: Reason: [") || line.contains("]: Immediate reason: [") {
            for c in dep.captures_iter(line) {
                ids.insert(c[1].to_owned());
                ids.insert(c[2].to_owned());
            }
        }
        if let Some(c) = re(r"Fix: add \[(.*?)\], remove \[(.*?)\], replace \[(.*)\]\s*$").captures(line) {
            d.add.extend(re(r"add:(\S+)").captures_iter(&c[1]).map(|m| m[1].to_owned()));
            d.remove.extend(re(r"(?:^|, )\[?([^\s\[\],]+) ").captures_iter(&c[2]).map(|m| m[1].to_owned()));
            d.replace.extend(re(r"(?:^|\], )\[(\S+) ").captures_iter(&c[3]).map(|m| m[1].to_owned()));
        }
        for c in re(r"Error analyzing \[([^\]]+)\]").captures_iter(line) {
            let file = c[1].rsplit(['\\', '/']).next().unwrap_or_default().to_owned();
            if !file.is_empty() && !d.corrupt.contains(&file) {
                d.corrupt.push(file);
            }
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
    }
    Some(d)
}

/// Oyun klasöründeki son oyun çıktısı (son 2 MB): önce launcher'ın günlüğü, boşsa Minecraft'ın `latest.log`'u.
pub fn read_log(game_dir: &Path) -> Option<String> {
    const LIMIT: u64 = 2 * 1024 * 1024;
    for name in ["patronlauncher-game.log", "logs/latest.log"] {
        use std::io::{Read, Seek, SeekFrom};
        let Ok(mut file) = std::fs::File::open(game_dir.join(name)) else { continue };
        let len = file.metadata().map(|m| m.len()).unwrap_or(0);
        if len == 0 {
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
