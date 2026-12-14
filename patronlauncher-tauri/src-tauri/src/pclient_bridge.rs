//! PClient köprüsü: oyun içi arayüzün launcher'daki hesap ve müzik işlevlerine ulaştığı yerel kanal.
//!
//! Yenileme anahtarları Windows Kimlik Bilgisi Yöneticisi'nde kalır; oyuna yalnızca kısa ömürlü
//! Minecraft oturumu verilir. Sunucu yalnızca 127.0.0.1 üzerinde dinler, her açılışta rastgele bir
//! parola üretir ve parolayı PClient oyun klasöründeki `pclient/bridge.json` dosyasına yazar. Host
//! başlığı da denetlendiği için tarayıcıdaki bir sayfa bu kanala istek gönderemez.
use crate::{
    auth,
    core::{
        CoreService,
        types::{Action, Snapshot},
    },
    media,
    model::Account,
};
use anyhow::{Context, Result, anyhow, ensure};
use base64::{Engine, engine::general_purpose::STANDARD};
use serde_json::{Value, json};
use std::{
    fs,
    io::{Cursor, Read, Write},
    net::{TcpListener, TcpStream},
    path::{Path, PathBuf},
    sync::{
        Arc, Mutex,
        atomic::{AtomicBool, AtomicUsize, Ordering},
    },
    thread,
    time::{Duration, Instant},
};
use tauri::{AppHandle, Manager};
use uuid::Uuid;

const MAX_HEAD: usize = 16 * 1024;
const MAX_BODY: usize = 8 * 1024;
const MAX_CONNECTIONS: usize = 16;
/// Oyundaki HUD ve müzik ekranı aynı anda sorsa da medya oturumu bir kez okunur.
const NOW_PLAYING_TTL: Duration = Duration::from_millis(1000);
/// Düğmeye basıldıktan sonraki saniyelerde oynatıcı yeni durumunu bildirene kadar önbellek kısa tutulur; yoksa ilk
/// sorguda gelen eski durum oyuna bir süre daha gösterilirdi.
const AFTER_CONTROL: Duration = Duration::from_secs(8);
const AFTER_CONTROL_TTL: Duration = Duration::from_millis(150);

fn now_playing_ttl(since_control: Option<Duration>) -> Duration {
    if since_control.is_some_and(|d| d < AFTER_CONTROL) { AFTER_CONTROL_TTL } else { NOW_PLAYING_TTL }
}

#[derive(Default)]
struct Login {
    active: bool,
    code: Option<String>,
    error: Option<String>,
    done: Option<String>,
    cancel: Option<Arc<AtomicBool>>,
}

struct Bridge {
    app: AppHandle,
    root: PathBuf,
    login: Mutex<Login>,
    now_playing: Mutex<Option<(Instant, Value)>>,
    media_control: Mutex<Option<Instant>>,
}

#[derive(Debug, PartialEq)]
struct Head {
    method: String,
    path: String,
    host: String,
    authorization: String,
    length: usize,
}

fn parse_head(text: &str) -> Option<Head> {
    let mut lines = text.split("\r\n");
    let mut first = lines.next()?.split_whitespace();
    let method = first.next()?.to_string();
    let path = first.next()?.to_string();
    let (mut host, mut authorization, mut length) = (String::new(), String::new(), 0usize);
    for line in lines {
        let Some((name, value)) = line.split_once(':') else {
            continue;
        };
        let value = value.trim();
        match name.trim().to_ascii_lowercase().as_str() {
            "host" => host = value.to_string(),
            "authorization" => authorization = value.to_string(),
            "content-length" => length = value.parse().ok()?,
            _ => {}
        }
    }
    Some(Head { method, path, host, authorization, length })
}

/// Süre sızdırmayan karşılaştırma.
fn same(a: &str, b: &str) -> bool {
    a.len() == b.len() && a.bytes().zip(b.bytes()).fold(0u8, |acc, (x, y)| acc | (x ^ y)) == 0
}

fn authorized(head: &Head, token: &str, port: u16) -> bool {
    same(&head.authorization, &format!("Bearer {token}")) && head.host == format!("127.0.0.1:{port}")
}

/// `auth::login` bildiriminden cihaz kodunu çıkarır.
fn device_code(status: &str) -> Option<String> {
    let code = status.strip_prefix("Microsoft girişi: ")?.rsplit_once("Kod: ")?.1.trim();
    (!code.is_empty()).then(|| code.to_string())
}

fn read_request(stream: &mut TcpStream) -> Result<(Head, Vec<u8>)> {
    stream.set_read_timeout(Some(Duration::from_secs(5)))?;
    let mut buffer = Vec::with_capacity(1024);
    let mut chunk = [0u8; 1024];
    let end = loop {
        if let Some(i) = buffer.windows(4).position(|w| w == b"\r\n\r\n") {
            break i;
        }
        let n = stream.read(&mut chunk)?;
        ensure!(n > 0, "bağlantı kapandı");
        buffer.extend_from_slice(&chunk[..n]);
        ensure!(buffer.len() <= MAX_HEAD, "istek çok büyük");
    };
    let head = parse_head(std::str::from_utf8(&buffer[..end])?).context("istek okunamadı")?;
    ensure!(head.length <= MAX_BODY, "istek gövdesi çok büyük");
    let mut body = buffer[end + 4..].to_vec();
    while body.len() < head.length {
        let n = stream.read(&mut chunk)?;
        ensure!(n > 0, "bağlantı kapandı");
        body.extend_from_slice(&chunk[..n]);
    }
    body.truncate(head.length);
    Ok((head, body))
}

fn respond(stream: &mut TcpStream, status: &str, body: &Value) {
    let text = body.to_string();
    let _ = write!(
        stream,
        "HTTP/1.1 {status}\r\nContent-Type: application/json; charset=utf-8\r\nContent-Length: {}\r\nConnection: close\r\nCache-Control: no-store\r\n\r\n{text}",
        text.len()
    );
    let _ = stream.flush();
}

fn call(bridge: &Bridge, action: Action) -> Result<Snapshot> {
    let service = bridge.app.state::<CoreService>();
    tauri::async_runtime::block_on(service.call(action))
        .map(|reply| reply.state)
        .map_err(|e| anyhow!(e))
}

fn accounts_json(state: &Snapshot) -> Value {
    json!({ "accounts": state.accounts, "selected": state.selected_account })
}

fn text_field(body: &Value, key: &str) -> Result<String> {
    Ok(body[key].as_str().with_context(|| format!("{key} alanı eksik."))?.to_string())
}

fn account_id(body: &Value) -> Result<Uuid> {
    Uuid::parse_str(&text_field(body, "id")?).context("Hesap kimliği geçersiz.")
}

/// Taşıma isteği: hesap kimliği ve tam listedeki yeni sırası.
fn parse_move(body: &Value) -> Result<(Uuid, usize)> {
    let to = body["to"].as_u64().context("to alanı eksik.")?;
    Ok((account_id(body)?, usize::try_from(to)?))
}

/// "data:image/png;base64,…" adresinden PNG'nin base64 kısmı.
fn png_of(data_url: &str) -> Option<String> {
    data_url.strip_prefix("data:image/png;base64,").map(str::to_string)
}

/// Hesabın skini (launcher'ın önbelleğinden). Skini yoksa png: null; alınamadıysa hata (oyun sonra yeniden dener).
/// Yalnızca launcher'daki hesaplar sorulabilir: hesap `id` ile ya da oyundaki oturumun `uuid`/`name` bilgisiyle bulunur.
fn skin(bridge: &Bridge, body: &Value) -> Result<Value> {
    let state = call(bridge, Action::Read)?;
    let account = skin_account(&state.accounts, body).context("Hesap bulunamadı.")?;
    let uuid = (account.kind == crate::model::AccountKind::Microsoft).then_some(account.uuid.as_str());
    let found = crate::skins::fetch(&bridge.root, &account.name, uuid)?;
    Ok(json!({ "png": found.as_ref().and_then(|s| png_of(&s.data_url)), "slim": found.is_some_and(|s| s.slim) }))
}

fn skin_account<'a>(accounts: &'a [Account], body: &Value) -> Option<&'a Account> {
    if let Some(id) = body["id"].as_str() {
        return Uuid::parse_str(id).ok().and_then(|id| accounts.iter().find(|a| a.id == id));
    }
    let uuid = body["uuid"].as_str().and_then(|u| Uuid::parse_str(u).ok());
    accounts
        .iter()
        .find(|a| uuid.is_some() && Uuid::parse_str(&a.uuid).ok() == uuid)
        .or_else(|| accounts.iter().find(|a| Some(a.name.as_str()) == body["name"].as_str()))
}

fn session_json(account: &Account, client_id: &str) -> Result<Value> {
    let session = auth::session(account, client_id)?;
    Ok(json!({
        "name": session.name,
        "uuid": session.uuid,
        "access_token": session.access_token,
        "xuid": session.xuid,
        "kind": account.kind,
    }))
}

/// Oturum alınamazsa (ör. süresi dolmuş giriş) seçim değişmez.
fn select(bridge: &Bridge, id: Uuid) -> Result<Value> {
    let state = call(bridge, Action::Read)?;
    let account = state.accounts.iter().find(|a| a.id == id).context("Hesap bulunamadı.")?;
    let session = session_json(account, &state.settings.microsoft_client_id)?;
    let state = call(bridge, Action::SelectAccount { id })?;
    Ok(json!({ "session": session, "state": accounts_json(&state) }))
}

fn microsoft_start(bridge: &Arc<Bridge>) -> Result<Value> {
    let client_id = call(bridge, Action::Read)?.settings.microsoft_client_id;
    let cancel = Arc::new(AtomicBool::new(false));
    {
        let mut login = bridge.login.lock().map_err(|_| anyhow!("kilit"))?;
        ensure!(!login.active, "Microsoft girişi zaten sürüyor.");
        *login = Login { active: true, cancel: Some(cancel.clone()), ..Login::default() };
    }
    let bridge = bridge.clone();
    thread::spawn(move || {
        let notify = bridge.clone();
        let result = auth::login(&client_id, cancel, move |status| {
            if let (Some(code), Ok(mut login)) = (device_code(&status), notify.login.lock()) {
                login.code = Some(code);
            }
        });
        let outcome = result.map_err(|e| format!("{e:#}")).and_then(|account| {
            let name = account.name.clone();
            call(&bridge, Action::AccountLoggedIn { account }).map_err(|e| format!("{e:#}"))?;
            // Çekirdek olayı bir sonraki tikte işler; oyun hesabı listede bulabilsin.
            for _ in 0..40 {
                if call(&bridge, Action::Read).is_ok_and(|s| s.accounts.iter().any(|a| a.name == name)) {
                    break;
                }
                thread::sleep(Duration::from_millis(50));
            }
            Ok(name)
        });
        if let Ok(mut login) = bridge.login.lock() {
            login.active = false;
            login.cancel = None;
            match outcome {
                Ok(name) => login.done = Some(name),
                Err(error) => login.error = Some(error),
            }
        }
    });
    Ok(json!({ "ok": true }))
}

fn microsoft_status(bridge: &Bridge) -> Result<Value> {
    let login = bridge.login.lock().map_err(|_| anyhow!("kilit"))?;
    Ok(json!({
        "active": login.active,
        "code": login.code,
        "error": login.error,
        "done": login.done,
        "url": "https://microsoft.com/devicelogin",
    }))
}

fn microsoft_cancel(bridge: &Bridge) -> Result<Value> {
    let login = bridge.login.lock().map_err(|_| anyhow!("kilit"))?;
    if let Some(cancel) = &login.cancel {
        cancel.store(true, Ordering::Relaxed);
    }
    Ok(json!({ "ok": true }))
}

fn now_playing(bridge: &Bridge) -> Result<Value> {
    let mut cache = bridge.now_playing.lock().map_err(|_| anyhow!("kilit"))?;
    if let Some((at, value)) = cache.as_ref() {
        let control = bridge.media_control.lock().ok().and_then(|c| c.map(|at| at.elapsed()));
        if at.elapsed() < now_playing_ttl(control) {
            return Ok(value.clone());
        }
    }
    let value = serde_json::to_value(media::now_playing()?)?;
    *cache = Some((Instant::now(), value.clone()));
    Ok(value)
}

/// Modrinth görselleri WebP'dir ve oyun bu biçimi çözemez; izinli adreslerden PNG üretilir.
fn icon_png(url: &str, size: u32) -> Result<Value> {
    let image = crate::mod_images::fetch_sniffed(url)?;
    let bytes = STANDARD.decode(image.data)?;
    let mut png = Cursor::new(Vec::new());
    image::load_from_memory(&bytes)?.thumbnail(size, size).write_to(&mut png, image::ImageFormat::Png)?;
    Ok(json!({ "png": STANDARD.encode(png.into_inner()) }))
}

/// Launcher'ın zaten getirdiği haberler; görseller küçültülmüş PNG veri adresleridir.
fn news(bridge: &Bridge) -> Result<Value> {
    let service = bridge.app.state::<CoreService>();
    let reply = tauri::async_runtime::block_on(service.call(Action::News { refresh: false })).map_err(|e| anyhow!(e))?;
    Ok(json!({ "articles": reply.news.unwrap_or_default() }))
}

fn install_iris(bridge: &Bridge) -> Result<Value> {
    let minecraft = crate::pclient::selected(&bridge.root).minecraft;
    crate::pclient::install_iris(&bridge.root, minecraft)?;
    Ok(json!({ "ok": true }))
}

/// Yeniden açılışta dönülecek yer: tek oyunculu dünya klasörü ya da sunucu adresi (dünya önceliklidir).
pub(crate) fn resume_body(world: Option<&str>, server: Option<&str>) -> Option<Value> {
    let clean = |v: Option<&str>| v.map(str::trim).filter(|v| !v.is_empty()).map(str::to_string);
    match (clean(world), clean(server)) {
        (Some(world), _) => Some(json!({ "world": world })),
        (None, Some(server)) => Some(json!({ "server": server })),
        (None, None) => None,
    }
}

/// Hedefi PClient'ın açılışta okuyacağı `pclient/resume.json` dosyasına yazar.
fn write_resume(root: &Path, body: &Value) -> Result<()> {
    let dir = crate::pclient::game_dir(root).join("pclient");
    fs::create_dir_all(&dir)?;
    crate::profiles::atomic_write(&dir.join("resume.json"), &serde_json::to_vec(body)?)
}

/// Mod kurulum isteği: (proje, sürüm, oyunun Java ana sürümü).
fn install_request(body: &Value) -> Result<(String, Option<String>, u32)> {
    let project = text_field(body, "project")?;
    let version = body["version"].as_str().filter(|v| !v.is_empty()).map(str::to_string);
    let java = body["java"].as_u64().unwrap_or(21).min(u32::MAX as u64) as u32;
    Ok((project, version, java))
}

fn pclient_minecraft(bridge: &Bridge) -> &'static str {
    crate::pclient::selected(&bridge.root).minecraft
}

/// Dönüş hedefine yazıldığı an ve Minecraft sürümü eklenir: PClient eski ya da başka sürüme ait
/// bir hedefe dönmez (yeniden başlatma yarıda kaldıysa sonraki elle açılışta ışınlanma olmaz).
fn stamp(mut body: Value, minecraft: &str, at: u64) -> Value {
    body["minecraft"] = json!(minecraft);
    body["at"] = json!(at);
    body
}

/// Oyun süreci kapanana kadar bekler; süreç zaten yoksa hemen true. Süre dolarsa false.
#[cfg(windows)]
fn wait_for_exit(pid: u32, timeout: Duration) -> bool {
    use windows::Win32::{
        Foundation::{CloseHandle, WAIT_TIMEOUT},
        System::Threading::{OpenProcess, PROCESS_SYNCHRONIZE, WaitForSingleObject},
    };
    unsafe {
        let Ok(handle) = OpenProcess(PROCESS_SYNCHRONIZE, false, pid) else {
            return true;
        };
        let result = WaitForSingleObject(handle, timeout.as_millis().min(u32::MAX as u128) as u32);
        let _ = CloseHandle(handle);
        result != WAIT_TIMEOUT
    }
}

#[cfg(not(windows))]
fn wait_for_exit(_pid: u32, _timeout: Duration) -> bool {
    true
}

/// Launcher penceresini öne getirir: yeniden başlatma olmadıysa oyuncu nedenini görsün.
fn show_launcher(bridge: &Bridge) {
    if let Some(window) = bridge.app.webview_windows().values().next() {
        let _ = window.show();
        let _ = window.set_focus();
    }
}

/// Oyunun kapanmasını bekler ve PClient'ı yeniden başlatır. Oyun süreci (PClient'ın bildirdiği
/// kimlik) en çok 60 sn beklenir, ardından launcher'ın oyunu bitti saymasına en çok 15 sn verilir.
/// Yeniden başlatma olmazsa dönüş kaydı silinir ve launcher penceresi öne gelir.
fn restart(bridge: &Arc<Bridge>, body: &Value) -> Result<Value> {
    let target = resume_body(body["world"].as_str(), body["server"].as_str());
    let file = crate::pclient::game_dir(&bridge.root).join("pclient").join("resume.json");
    match target {
        Some(target) => {
            let now = std::time::SystemTime::now().duration_since(std::time::UNIX_EPOCH).map(|d| d.as_secs()).unwrap_or(0);
            write_resume(&bridge.root, &stamp(target, pclient_minecraft(bridge), now))?
        }
        None => {
            let _ = fs::remove_file(&file);
        }
    }
    let pid = body["pid"].as_u64().and_then(|p| u32::try_from(p).ok());
    let bridge = bridge.clone();
    thread::spawn(move || {
        let give_up = |reason: String| {
            eprintln!("PClient yeniden başlatılamadı: {reason}");
            let _ = fs::remove_file(&file);
            show_launcher(&bridge);
        };
        if let Some(pid) = pid {
            if !wait_for_exit(pid, Duration::from_secs(60)) {
                return give_up("oyun 60 saniyede kapanmadı".into());
            }
        }
        let deadline = Instant::now() + Duration::from_secs(if pid.is_some() { 15 } else { 60 });
        loop {
            match call(&bridge, Action::Read) {
                Ok(state) if !state.running && !state.busy => break,
                Ok(_) if Instant::now() < deadline => thread::sleep(Duration::from_millis(250)),
                Ok(_) => return give_up("launcher oyunu hâlâ açık görüyor".into()),
                Err(error) => return give_up(format!("{error:#}")),
            }
        }
        if let Err(error) = call(&bridge, Action::LaunchPClient) {
            give_up(format!("{error:#}"));
        }
    });
    Ok(json!({ "ok": true }))
}

fn route(bridge: &Arc<Bridge>, head: &Head, body: &[u8]) -> Result<Value> {
    let parsed: Value = if body.is_empty() { Value::Null } else { serde_json::from_slice(body)? };
    match (head.method.as_str(), head.path.as_str()) {
        ("GET", "/v1/ping") => Ok(json!({ "ok": true })),
        ("GET", "/v1/accounts") => Ok(accounts_json(&call(bridge, Action::Read)?)),
        ("POST", "/v1/accounts/local") => {
            let name = text_field(&parsed, "name")?;
            Ok(accounts_json(&call(bridge, Action::AddLocal { name })?))
        }
        ("POST", "/v1/accounts/select") => {
            let id = Uuid::parse_str(&text_field(&parsed, "id")?).context("Hesap kimliği geçersiz.")?;
            select(bridge, id)
        }
        ("POST", "/v1/accounts/remove") => {
            Ok(accounts_json(&call(bridge, Action::RemoveAccount { id: account_id(&parsed)? })?))
        }
        ("POST", "/v1/accounts/hidden") => {
            let hidden = parsed["hidden"].as_bool().context("hidden alanı eksik.")?;
            Ok(accounts_json(&call(bridge, Action::SetAccountHidden { id: account_id(&parsed)?, hidden })?))
        }
        ("POST", "/v1/accounts/move") => {
            let (id, to) = parse_move(&parsed)?;
            Ok(accounts_json(&call(bridge, Action::MoveAccount { id, to })?))
        }
        ("POST", "/v1/accounts/sort") => Ok(accounts_json(&call(bridge, Action::SortAccounts)?)),
        ("POST", "/v1/skin") => skin(bridge, &parsed),
        ("POST", "/v1/accounts/microsoft/start") => microsoft_start(bridge),
        ("GET", "/v1/accounts/microsoft/status") => microsoft_status(bridge),
        ("POST", "/v1/accounts/microsoft/cancel") => microsoft_cancel(bridge),
        ("POST", "/v1/image") => {
            let size = parsed["size"].as_u64().unwrap_or(64).clamp(32, 1024) as u32;
            icon_png(&text_field(&parsed, "url")?, size)
        }
        // Sohbet GIF'i: launcher indirir ve karelere ayırır, oyun yalnızca hazır şeridi çizer.
        ("POST", "/v1/gif") => crate::chat_media::strip_from_url(&text_field(&parsed, "url")?),
        // Sohbet emojileri: Twemoji atlası launcher'da tek kopya; oyun bir kez alır.
        ("GET", "/v1/emoji") => Ok(crate::chat_media::emoji_atlas().clone()),
        ("GET", "/v1/news") => news(bridge),
        // PatronLauncher hesabı (site hesabı): oyun içi hesap menüsü durumu gösterir, girişi launcher yürütür.
        // Arkadaşlar ve mesajlar: sitenin sosyal uçlarına aracı ve anlık olayların uzun sorgusu.
        ("POST", "/v1/social/api") => {
            let method = text_field(&parsed, "method")?;
            let path = text_field(&parsed, "path")?;
            let body = parsed.get("body").cloned().filter(|b| !b.is_null());
            crate::social::api(&method, &path, body)
        }
        ("GET", path) if path.starts_with("/v1/social/events") => {
            let since = path.split_once("since=").and_then(|(_, v)| v.split('&').next()).and_then(|v| v.parse().ok()).unwrap_or(0);
            Ok(crate::social::events_since(since, std::time::Duration::from_secs(10)))
        }
        ("GET", "/v1/patron") => Ok(serde_json::to_value(crate::patron_account::status())?),
        ("POST", "/v1/patron/login") => {
            let lang = parsed["lang"].as_str().unwrap_or("").to_string();
            Ok(serde_json::to_value(crate::patron_account::login(&lang)?)?)
        }
        ("POST", "/v1/patron/cancel") => Ok(serde_json::to_value(crate::patron_account::cancel())?),
        ("POST", "/v1/patron/reopen") => {
            crate::patron_account::reopen()?;
            Ok(json!({ "ok": true }))
        }
        ("POST", "/v1/patron/profile") => {
            crate::patron_account::open_profile()?;
            Ok(json!({ "ok": true }))
        }
        ("POST", "/v1/patron/player") => {
            crate::patron_account::open_player(&text_field(&parsed, "username")?)?;
            Ok(json!({ "ok": true }))
        }
        ("POST", "/v1/iris/install") => install_iris(bridge),
        ("GET", "/v1/mods") => crate::pclient_mods::listing(&bridge.root, pclient_minecraft(bridge)),
        ("POST", "/v1/mods/install") => {
            let (project, version, java) = install_request(&parsed)?;
            let mc = pclient_minecraft(bridge);
            let added = crate::pclient_mods::install(&bridge.root, mc, &project, version.as_deref(), java)?;
            let mut listing = crate::pclient_mods::listing(&bridge.root, mc)?;
            listing["added"] = json!(added);
            Ok(listing)
        }
        ("POST", "/v1/mods/remove") => {
            let mc = pclient_minecraft(bridge);
            crate::pclient_mods::remove(&bridge.root, mc, &text_field(&parsed, "id")?)?;
            crate::pclient_mods::listing(&bridge.root, mc)
        }
        ("POST", "/v1/mods/toggle") => {
            let enabled = parsed["enabled"].as_bool().context("enabled alanı eksik.")?;
            let mc = pclient_minecraft(bridge);
            crate::pclient_mods::toggle(&bridge.root, mc, &text_field(&parsed, "id")?, enabled)?;
            crate::pclient_mods::listing(&bridge.root, mc)
        }
        ("POST", "/v1/restart") => restart(bridge, &parsed),
        ("GET", "/v1/media/now") => now_playing(bridge),
        ("POST", "/v1/media/cover") => Ok(json!({ "png": media::cover(&text_field(&parsed, "key")?)? })),
        ("POST", "/v1/media/control") => {
            let action = text_field(&parsed, "action")?;
            media::control(&action, parsed["value"].as_i64())?;
            *bridge.now_playing.lock().map_err(|_| anyhow!("kilit"))? = None;
            *bridge.media_control.lock().map_err(|_| anyhow!("kilit"))? = Some(Instant::now());
            Ok(json!({ "ok": true }))
        }
        _ => Err(anyhow!("Bilinmeyen istek.")),
    }
}

fn handle(bridge: &Arc<Bridge>, mut stream: TcpStream, token: &str, port: u16) {
    let Ok((head, body)) = read_request(&mut stream) else {
        respond(&mut stream, "400 Bad Request", &json!({ "error": "İstek okunamadı." }));
        return;
    };
    if !authorized(&head, token, port) {
        respond(&mut stream, "403 Forbidden", &json!({ "error": "Yetkisiz istek." }));
        return;
    }
    match route(bridge, &head, &body) {
        Ok(value) => respond(&mut stream, "200 OK", &value),
        Err(error) => respond(&mut stream, "400 Bad Request", &json!({ "error": format!("{error:#}") })),
    }
}

fn publish(root: &Path, port: u16, token: &str) -> Result<()> {
    let dir = crate::pclient::game_dir(root).join("pclient");
    fs::create_dir_all(&dir)?;
    let body = serde_json::to_vec(&json!({ "port": port, "token": token }))?;
    crate::profiles::atomic_write(&dir.join("bridge.json"), &body)
}

/// Köprüyü arka planda başlatır. Başlatılamazsa launcher çalışmaya devam eder; yalnızca oyun içi
/// hesap ve Spotify özellikleri "launcher'a ulaşılamıyor" uyarısı gösterir.
pub fn start(app: AppHandle, root: &Path) {
    let prepare = || -> Result<(TcpListener, u16, String)> {
        let listener = TcpListener::bind(("127.0.0.1", 0))?;
        let port = listener.local_addr()?.port();
        let token = format!("{}{}", Uuid::new_v4().simple(), Uuid::new_v4().simple());
        publish(root, port, &token)?;
        Ok((listener, port, token))
    };
    let (listener, port, token) = match prepare() {
        Ok(ready) => ready,
        Err(error) => {
            eprintln!("PClient köprüsü başlatılamadı: {error:#}");
            return;
        }
    };
    let bridge = Arc::new(Bridge { app, root: root.to_path_buf(), login: Mutex::default(), now_playing: Mutex::new(None), media_control: Mutex::new(None) });
    let token = Arc::new(token);
    let active = Arc::new(AtomicUsize::new(0));
    thread::spawn(move || {
        for stream in listener.incoming().flatten() {
            if active.load(Ordering::Relaxed) >= MAX_CONNECTIONS {
                continue;
            }
            active.fetch_add(1, Ordering::Relaxed);
            let (bridge, token, active) = (bridge.clone(), token.clone(), active.clone());
            thread::spawn(move || {
                handle(&bridge, stream, &token, port);
                active.fetch_sub(1, Ordering::Relaxed);
            });
        }
    });
}

#[cfg(test)]
mod tests {
    use super::*;

    fn head(host: &str, authorization: &str) -> Head {
        Head {
            method: "GET".into(),
            path: "/v1/ping".into(),
            host: host.into(),
            authorization: authorization.into(),
            length: 0,
        }
    }

    #[test]
    fn skin_is_found_by_id_uuid_or_name_and_never_guessed() {
        let account = |name: &str, kind: &str| -> Account {
            serde_json::from_value(json!({ "id": Uuid::new_v4(), "name": name, "uuid": Uuid::new_v4(), "kind": kind })).unwrap()
        };
        let accounts = [account("Yerel_1", "Local"), account("Premium", "Microsoft")];
        let name = |body: Value| skin_account(&accounts, &body).map(|a| a.name.clone());
        assert_eq!(name(json!({ "id": accounts[1].id })).as_deref(), Some("Premium"));
        // Oyun UUID'yi tiresiz de gönderebilir.
        let bare = accounts[1].uuid.replace('-', "");
        assert_eq!(name(json!({ "uuid": bare, "name": "Başka" })).as_deref(), Some("Premium"));
        assert_eq!(name(json!({ "uuid": Uuid::new_v4(), "name": "Yerel_1" })).as_deref(), Some("Yerel_1"));
        assert_eq!(name(json!({ "name": "Tanınmayan" })), None);
        assert_eq!(name(json!({ "id": Uuid::new_v4(), "name": "Yerel_1" })), None);
        assert_eq!(name(json!({})), None);
    }

    #[test]
    fn resume_body_prefers_world() {
        assert_eq!(resume_body(Some("New World"), Some("play.example.net")), Some(json!({ "world": "New World" })));
        assert_eq!(resume_body(None, Some("play.example.net")), Some(json!({ "server": "play.example.net" })));
    }

    #[test]
    fn resume_body_is_none_without_target() {
        assert_eq!(resume_body(None, None), None);
        assert_eq!(resume_body(Some(""), Some("  ")), None);
    }

    #[test]
    fn restart_writes_resume_file() {
        let root = std::env::temp_dir().join(format!("patron-bridge-{}", Uuid::new_v4()));
        write_resume(&root, &json!({ "world": "New World" })).unwrap();
        let file = crate::pclient::game_dir(&root).join("pclient").join("resume.json");
        let saved: Value = serde_json::from_slice(&fs::read(file).unwrap()).unwrap();
        assert_eq!(saved, json!({ "world": "New World" }));
        fs::remove_dir_all(root).unwrap();
    }

    #[test]
    fn resume_is_stamped_with_time_and_version() {
        assert_eq!(
            stamp(json!({ "world": "New World" }), "1.21.11", 1_800_000_000),
            json!({ "world": "New World", "minecraft": "1.21.11", "at": 1_800_000_000u64 })
        );
    }

    #[cfg(windows)]
    #[test]
    fn waiting_for_the_game_ends_when_its_process_exits() {
        let mut child = std::process::Command::new("cmd").args(["/c", "exit"]).spawn().unwrap();
        let pid = child.id();
        child.wait().unwrap();
        assert!(wait_for_exit(pid, Duration::from_secs(5)));
        assert!(!wait_for_exit(std::process::id(), Duration::from_millis(50)));
    }

    #[test]
    fn install_body_needs_a_project() {
        assert!(install_request(&json!({ "java": 21 })).is_err());
        assert_eq!(
            install_request(&json!({ "project": "AANobbMI", "java": 21 })).unwrap(),
            ("AANobbMI".to_string(), None, 21)
        );
        assert_eq!(
            install_request(&json!({ "project": "AANobbMI", "version": "abc", "java": 25 })).unwrap(),
            ("AANobbMI".to_string(), Some("abc".to_string()), 25)
        );
    }

    #[test]
    fn move_body_needs_an_id_and_a_position() {
        let id = Uuid::new_v4();
        assert_eq!(parse_move(&json!({ "id": id.to_string(), "to": 2 })).unwrap(), (id, 2));
        assert!(parse_move(&json!({ "id": id.to_string() })).is_err());
        assert!(parse_move(&json!({ "id": id.to_string(), "to": -1 })).is_err());
        assert!(parse_move(&json!({ "id": "x", "to": 0 })).is_err());
    }

    #[test]
    fn media_state_is_fresh_right_after_a_control() {
        assert_eq!(now_playing_ttl(None), NOW_PLAYING_TTL);
        assert_eq!(now_playing_ttl(Some(Duration::from_secs(1))), AFTER_CONTROL_TTL);
        assert_eq!(now_playing_ttl(Some(Duration::from_secs(60))), NOW_PLAYING_TTL);
    }

    #[test]
    fn skin_png_is_cut_from_the_data_url() {
        assert_eq!(png_of("data:image/png;base64,QUJD"), Some("QUJD".to_string()));
        assert_eq!(png_of("x"), None);
    }

    #[test]
    fn request_head_is_parsed() {
        let parsed = parse_head("POST /v1/x HTTP/1.1\r\nHost: 127.0.0.1:9\r\nAuthorization: Bearer t\r\ncontent-length: 12").unwrap();
        assert_eq!(parsed.method, "POST");
        assert_eq!(parsed.path, "/v1/x");
        assert_eq!(parsed.host, "127.0.0.1:9");
        assert_eq!(parsed.authorization, "Bearer t");
        assert_eq!(parsed.length, 12);
        assert!(parse_head("").is_none());
        assert!(parse_head("GET /\r\nContent-Length: x").is_none());
    }

    #[test]
    fn only_the_token_holder_on_loopback_is_authorized() {
        assert!(authorized(&head("127.0.0.1:9", "Bearer abc"), "abc", 9));
        assert!(!authorized(&head("127.0.0.1:9", "Bearer abd"), "abc", 9));
        assert!(!authorized(&head("127.0.0.1:9", ""), "abc", 9));
        // DNS yeniden bağlama: tarayıcıdan gelen başka bir Host reddedilir.
        assert!(!authorized(&head("evil.test:9", "Bearer abc"), "abc", 9));
        assert!(!authorized(&head("127.0.0.1:8", "Bearer abc"), "abc", 9));
    }

    #[test]
    fn device_code_comes_from_the_login_notice() {
        assert_eq!(
            device_code("Microsoft girişi: https://microsoft.com/devicelogin adresini açın. Kod: AB12-CD").as_deref(),
            Some("AB12-CD")
        );
        assert_eq!(device_code("Minecraft hesabı doğrulanıyor…"), None);
    }
}
