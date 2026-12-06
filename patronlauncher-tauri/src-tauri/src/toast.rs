//! Windows bildirimi (ekranın sağ altı). Launcher kapatılıp sistem tepsisinde kalınca oyuncuya arka planda çalıştığı
//! söylenir. Kurulum kısayolu olmadan da görünsün diye uygulama kimliği kullanıcının kayıt defterine (HKCU) adıyla ve
//! simgesiyle bir kez yazılır; kaldırıcı bu kaydı siler (windows/hooks.nsh).

/// Bildirimlerin uygulama kimliği (tauri.conf.json'daki identifier ile aynı).
pub const AUMID: &str = "com.patronlauncher.launcher";
#[cfg(windows)]
const ICON: &[u8] = include_bytes!("../icons/icon.png");

/// "Arka planda çalışıyor" bildirimini arka planda gösterir; gösterilemezse sessizce geçilir.
pub fn background_notice(turkish: bool) {
    let (title, body) = if turkish {
        ("PatronLauncher arka planda çalışıyor", "Oyun hazır bekliyor. Tamamen kapatmak için saatin yanındaki simgeye sağ tıkla.")
    } else {
        ("PatronLauncher is running in the background", "Your game stays ready. To quit completely, right-click the icon next to the clock.")
    };
    std::thread::spawn(move || {
        if let Err(error) = show(title, body) {
            eprintln!("Bildirim gösterilemedi: {error:#}");
        }
    });
}

/// Bildirimin içeriği (Windows'un toast XML'i).
fn xml(title: &str, body: &str) -> String {
    format!(
        r#"<toast><visual><binding template="ToastGeneric"><text>{}</text><text>{}</text></binding></visual></toast>"#,
        escape(title),
        escape(body)
    )
}

fn escape(text: &str) -> String {
    text.replace('&', "&amp;").replace('<', "&lt;").replace('>', "&gt;").replace('"', "&quot;")
}

#[cfg(windows)]
fn show(title: &str, body: &str) -> anyhow::Result<()> {
    use windows::{
        Data::Xml::Dom::XmlDocument,
        UI::Notifications::{ToastNotification, ToastNotificationManager},
        core::HSTRING,
    };
    register();
    let doc = XmlDocument::new()?;
    doc.LoadXml(&HSTRING::from(xml(title, body)))?;
    let toast = ToastNotification::CreateToastNotification(&doc)?;
    ToastNotificationManager::CreateToastNotifierWithId(&HSTRING::from(AUMID))?.Show(&toast)?;
    Ok(())
}

#[cfg(not(windows))]
fn show(_title: &str, _body: &str) -> anyhow::Result<()> {
    Ok(())
}

/// Uygulama kimliğinin adı ve simgesi (uygulama başına bir kez).
#[cfg(windows)]
fn register() {
    static DONE: std::sync::OnceLock<()> = std::sync::OnceLock::new();
    DONE.get_or_init(|| {
        let icon = crate::model::data_root().join("notification-icon.png");
        let _ = std::fs::write(&icon, ICON);
        let key = format!(r"HKCU\Software\Classes\AppUserModelId\{AUMID}");
        let reg = std::path::Path::new("reg");
        for (name, value) in [("DisplayName", "PatronLauncher".to_owned()), ("IconUri", icon.to_string_lossy().into_owned())] {
            let _ = crate::runtime::quiet_command(reg)
                .args(["add", &key, "/v", name, "/t", "REG_SZ", "/d", &value, "/f"])
                .status();
        }
    });
}

#[cfg(test)]
mod tests {
    #[test]
    fn toast_text_is_escaped_into_the_generic_template() {
        let xml = super::xml("A & B", "<1> \"x\"");
        assert_eq!(
            xml,
            r#"<toast><visual><binding template="ToastGeneric"><text>A &amp; B</text><text>&lt;1&gt; &quot;x&quot;</text></binding></visual></toast>"#
        );
    }
}
