//! Hazır bekleyen PClient: launcher oyunu gizli pencereyle önceden açar; "Oyna" anahtar eşleşirse süreci
//! devralıp standart girdiye `SHOW` yazar (oturum yenileme, doğrulama ve Java açılışı atlanır).
//! Tek bir hazır oyun tutulur. Gizli oyun standart girdisi kapanınca (launcher kapandı/çöktü) kendini kapatır.

use crate::game::{Notify, ServerTarget};
use crate::model::Profile;
use std::io::Write;
use std::process::{Child, ChildStdin};
use std::sync::atomic::{AtomicBool, AtomicU32, Ordering};
use std::sync::{Arc, Mutex};
use std::thread::JoinHandle;
use std::time::{Duration, Instant};
use uuid::Uuid;

/// Bu yaştan eski hazır oyun devralınmaz: oyuna verilen Microsoft erişim belirteci eskimiş olabilir.
pub const MAX_AGE: Duration = Duration::from_secs(8 * 60 * 60);
/// `QUIT` sonrası kapanması beklenen süre; dolarsa süreç sonlandırılır.
const QUIT_GRACE: Duration = Duration::from_secs(5);

/// Hazır oyunun hangi koşullarla açıldığı; "Oyna" anındaki anahtar farklıysa oyun devralınmaz.
#[derive(Clone, PartialEq, Eq, Debug)]
pub struct Key {
    pub account: Option<Uuid>,
    pub minecraft: String,
    pub memory_mb: u32,
    pub java_path: String,
    /// PClient'ın mod/performans/sürüm girdilerinin parmak izi (`pclient::inputs_fingerprint`).
    pub inputs: String,
}

/// Gizli pencereyle açılmış, "Oyna"yı bekleyen oyun.
pub struct WarmGame {
    pub child: Child,
    pub stdin: Option<ChildStdin>,
    pub key: Key,
    pub started: Instant,
    /// Oyun çıktısındaki durumların gideceği yer: devralınana kadar boş (kullanıcıya hiçbir şey gösterilmez).
    pub sink: Arc<Mutex<Option<Notify>>>,
    pub readers: Vec<JoinHandle<()>>,
    pub profile: Profile,
    pub crash: crate::stuck::Crash,
    /// Launcher'la birlikte kapanma bağı; devralınınca çözülür.
    pub tether: Option<crate::stuck::Tether>,
}

impl WarmGame {
    pub fn new(mut child: Child, key: Key, profile: Profile) -> Self {
        let stdin = child.stdin.take();
        let tether = crate::stuck::Tether::attach(&child);
        Self {
            child,
            stdin,
            key,
            started: Instant::now(),
            sink: Arc::new(Mutex::new(None)),
            readers: vec![],
            profile,
            crash: Default::default(),
            tether,
        }
    }

    /// Çıktı okuyucularına verilecek bildirim: devralınana kadar sessiz, sonra çekirdeğe iletir.
    pub fn forward(sink: &Arc<Mutex<Option<Notify>>>) -> Notify {
        let sink = sink.clone();
        Arc::new(move |status| {
            let target = sink.lock().ok().and_then(|s| s.clone());
            if let Some(notify) = target {
                notify(status);
            }
        })
    }
}

impl WarmGame {
    /// Oynanabilir durumda mı. Çöken oyun kapanmamış olsa bile çalışmıyor sayılır.
    fn alive(&mut self) -> bool {
        matches!(self.child.try_wait(), Ok(None)) && !self.crash.happened()
    }
}

static SLOT: Mutex<Option<WarmGame>> = Mutex::new(None);
static PREPARING: AtomicBool = AtomicBool::new(false);
/// Süren hazırlığın iptal bayrağı (başka bir iş başlarken kesilir).
static PREP_CANCEL: Mutex<Option<Arc<AtomicBool>>> = Mutex::new(None);
/// Kapanması beklenen hazır oyun sayısı: kapanana kadar mod dosyalarını tutar.
static CLOSING: AtomicU32 = AtomicU32::new(0);
static FAILURES: AtomicU32 = AtomicU32::new(0);

/// Hazır oyunu saklar; önceki varsa kapatılır.
pub fn store(game: WarmGame) {
    let previous = SLOT.lock().map(|mut slot| slot.replace(game)).unwrap_or(None);
    if let Some(previous) = previous {
        close(previous, false);
    }
}

/// Anahtar eşleşir, süreç yaşıyor ve `MAX_AGE`'den gençse hazır oyunu verir; aksi halde varsa kapatır.
pub fn take(key: &Key) -> Option<WarmGame> {
    let mut game = SLOT.lock().ok()?.take()?;
    let alive = game.alive();
    if alive && game.key == *key && game.started.elapsed() < MAX_AGE {
        return Some(game);
    }
    if !alive {
        FAILURES.fetch_add(1, Ordering::Relaxed);
    }
    // "Oyna" iş parçacığı: eski oyun dosyaları bırakmadan soğuk hazırlık başlamasın.
    close(game, true);
    None
}

/// Hazır oyunu (varsa) kapatır ve kapanmasını bekler (dosyaları bırakmadan hazırlık başlamasın).
pub fn discard_and_wait() {
    let game = SLOT.lock().ok().and_then(|mut slot| slot.take());
    if let Some(game) = game {
        close(game, true);
    }
}

/// Hazır oyunu (varsa) kapatır.
pub fn discard() {
    let game = SLOT.lock().ok().and_then(|mut slot| slot.take());
    if let Some(game) = game {
        close(game, false);
    }
}

/// Launcher kapanıyor: hazır oyuna kapanması söylenir, kısa süre beklenir, kapanmazsa sonlandırılır.
/// (Beklenmeden çıkılınca takılmış bir oyun arkada açık kalıp mod dosyalarını kilitliyordu.)
pub fn discard_on_exit() {
    let game = SLOT.lock().ok().and_then(|mut slot| slot.take());
    if let Some(game) = game {
        close_within(game, Duration::from_millis(1500));
    }
}

/// Saklanan hazır oyunun anahtarı (yoksa None).
pub fn current_key() -> Option<Key> {
    SLOT.lock().ok().and_then(|slot| slot.as_ref().map(|game| game.key.clone()))
}

/// Hazırlık başarısız oldu: kendiliğinden kapanma gibi sayılır (ardışık hatalarda yeniden denenmez).
pub fn note_failure() {
    FAILURES.fetch_add(1, Ordering::Relaxed);
}

/// Bir hazırlık sürüyor mu.
pub fn preparing() -> bool {
    PREPARING.load(Ordering::Acquire)
}

pub fn exists() -> bool {
    SLOT.lock().map(|slot| slot.is_some()).unwrap_or(false)
}

/// Hazır oyun kendiliğinden kapandıysa kaydı siler, hata sayacını artırır ve true döner.
pub fn reap() -> bool {
    let Ok(mut slot) = SLOT.lock() else {
        return false;
    };
    let dead = slot.as_mut().is_some_and(|game| !game.alive());
    if dead {
        // Çöküp kapanmayan oyun da burada kapatılır; kapanana kadar yeni hazırlık başlamaz.
        if let Some(game) = slot.take() {
            close(game, false);
        }
        FAILURES.fetch_add(1, Ordering::Relaxed);
    }
    dead
}

/// Bu oturumda kendiliğinden kapanan hazır oyun sayısı.
pub fn failures() -> u32 {
    FAILURES.load(Ordering::Relaxed)
}

/// Hazırlık başlarken (iş parçacığı açılmadan, çekirdekte) çağrılır; hazırlığın iptal bayrağını döner.
/// Zaten bir hazırlık sürüyorsa None.
pub fn begin_preparing() -> Option<Arc<AtomicBool>> {
    PREPARING
        .compare_exchange(false, true, Ordering::AcqRel, Ordering::Acquire)
        .ok()?;
    let cancel = Arc::new(AtomicBool::new(false));
    if let Ok(mut slot) = PREP_CANCEL.lock() {
        *slot = Some(cancel.clone());
    }
    Some(cancel)
}

pub fn end_preparing() {
    if let Ok(mut slot) = PREP_CANCEL.lock() {
        *slot = None;
    }
    PREPARING.store(false, Ordering::Release);
}

/// Başka bir iş başlıyor: süren hazırlık bir sonraki adımında durur.
pub fn interrupt() {
    if let Some(cancel) = PREP_CANCEL.lock().ok().and_then(|slot| slot.clone()) {
        cancel.store(true, Ordering::Relaxed);
    }
}

/// Kapanmakta olan hazır oyun var mı (mod dosyalarını hâlâ tutuyor olabilir).
pub fn closing() -> bool {
    CLOSING.load(Ordering::Acquire) > 0
}

/// Süren hazırlık ve kapanan hazır oyunlar bitene kadar (en fazla `timeout`, `cancel` gelene kadar) bekler:
/// iki hazırlık aynı dosyalara yazmasın, kapanan oyunun tuttuğu mod dosyaları değiştirilmesin.
pub fn wait_idle(timeout: Duration, cancel: &AtomicBool) {
    let deadline = Instant::now() + timeout;
    while (PREPARING.load(Ordering::Acquire) || closing())
        && !cancel.load(Ordering::Relaxed)
        && Instant::now() < deadline
    {
        std::thread::sleep(Duration::from_millis(50));
    }
}

/// Hazır oyuna gönderilecek gösterme satırı.
pub fn show_line(server: Option<&ServerTarget>) -> String {
    match server {
        None => "SHOW".into(),
        Some(target) => match target.port {
            Some(port) => format!("SHOW server {}:{port}", target.host),
            None => format!("SHOW server {}", target.host),
        },
    }
}

/// Oyuna kapanmasını söyler; süre dolarsa süreci sonlandırır. `wait` değilse çağıranı bekletmez.
fn close(game: WarmGame, wait: bool) {
    CLOSING.fetch_add(1, Ordering::AcqRel);
    let finish = move || {
        close_within(game, QUIT_GRACE);
        CLOSING.fetch_sub(1, Ordering::AcqRel);
    };
    if wait {
        finish();
    } else {
        std::thread::spawn(finish);
    }
}

fn close_within(mut game: WarmGame, grace: Duration) {
    if let Some(mut stdin) = game.stdin.take() {
        let _ = writeln!(stdin, "QUIT");
        let _ = stdin.flush();
    }
    let deadline = Instant::now() + grace;
    while Instant::now() < deadline && matches!(game.child.try_wait(), Ok(None)) {
        std::thread::sleep(Duration::from_millis(100));
    }
    if matches!(game.child.try_wait(), Ok(None)) {
        let _ = game.child.kill();
    }
    let _ = game.child.wait();
}

#[cfg(test)]
pub(crate) mod tests {
    use super::*;
    use std::process::{Command, Stdio};

    /// Testler tek bir küresel yuvayı paylaşır; sırayla çalışırlar.
    pub(crate) static SERIAL: Mutex<()> = Mutex::new(());

    pub(crate) fn key(account: u128) -> Key {
        Key {
            account: Some(Uuid::from_u128(account)),
            minecraft: "1.21.11".into(),
            memory_mb: 4096,
            java_path: String::new(),
            inputs: "abc".into(),
        }
    }

    pub(crate) fn profile() -> Profile {
        crate::pclient::profile_for(&std::env::temp_dir(), "1.21.11").unwrap()
    }

    /// Standart girdisi kapanınca kendiliğinden çıkan süreç (gizli oyun gibi).
    pub(crate) fn waiting_process() -> Child {
        Command::new("cmd")
            .args(["/c", "more"])
            .stdin(Stdio::piped())
            .stdout(Stdio::null())
            .spawn()
            .unwrap()
    }

    fn exited_within(mut child: Child, limit: Duration) -> bool {
        let deadline = Instant::now() + limit;
        while Instant::now() < deadline {
            if !matches!(child.try_wait(), Ok(None)) {
                return true;
            }
            std::thread::sleep(Duration::from_millis(50));
        }
        let _ = child.kill();
        false
    }

    /// Süreç kimliği artık çalışan bir sürece ait değil.
    fn process_gone(pid: u32, limit: Duration) -> bool {
        let deadline = Instant::now() + limit;
        while Instant::now() < deadline {
            let out = Command::new("tasklist")
                .args(["/FI", &format!("PID eq {pid}"), "/NH"])
                .output()
                .unwrap();
            if !String::from_utf8_lossy(&out.stdout).contains(&pid.to_string()) {
                return true;
            }
            std::thread::sleep(Duration::from_millis(200));
        }
        false
    }

    #[test]
    fn forward_is_silent_until_adopted() {
        let sink = Arc::new(Mutex::new(None));
        let forward = WarmGame::forward(&sink);
        forward("Minecraft çalışıyor · işlem 1".into());
        let seen = Arc::new(Mutex::new(Vec::<String>::new()));
        let record = seen.clone();
        *sink.lock().unwrap() = Some(Arc::new(move |s: String| record.lock().unwrap().push(s)) as Notify);
        forward("Minecraft açıldı".into());
        assert_eq!(*seen.lock().unwrap(), vec!["Minecraft açıldı".to_string()]);
    }

    #[test]
    fn current_key_reports_the_stored_game() {
        let _serial = SERIAL.lock().unwrap_or_else(|e| e.into_inner());
        discard();
        assert_eq!(current_key(), None);
        store(WarmGame::new(waiting_process(), key(7), profile()));
        assert_eq!(current_key(), Some(key(7)));
        discard();
        assert_eq!(current_key(), None);
    }

    #[test]
    fn show_line_without_and_with_server() {
        assert_eq!(show_line(None), "SHOW");
        let target = ServerTarget { host: "play.test.net".into(), port: Some(25570) };
        assert_eq!(show_line(Some(&target)), "SHOW server play.test.net:25570");
        let target = ServerTarget { host: "play.test.net".into(), port: None };
        assert_eq!(show_line(Some(&target)), "SHOW server play.test.net");
    }

    #[test]
    fn take_returns_matching_live_game() {
        let _serial = SERIAL.lock().unwrap_or_else(|e| e.into_inner());
        store(WarmGame::new(waiting_process(), key(1), profile()));
        let game = take(&key(1)).expect("eşleşen hazır oyun");
        assert!(!exists());
        drop(game.stdin);
        assert!(exited_within(game.child, Duration::from_secs(5)));
    }

    #[test]
    fn take_discards_mismatched_key() {
        let _serial = SERIAL.lock().unwrap_or_else(|e| e.into_inner());
        let game = WarmGame::new(waiting_process(), key(1), profile());
        let pid = game.child.id();
        store(game);
        assert!(take(&key(2)).is_none());
        assert!(!exists());
        assert!(process_gone(pid, Duration::from_secs(6)));
    }

    #[test]
    fn take_discards_game_older_than_max_age() {
        let _serial = SERIAL.lock().unwrap_or_else(|e| e.into_inner());
        let mut game = WarmGame::new(waiting_process(), key(1), profile());
        game.started = Instant::now() - MAX_AGE - Duration::from_secs(1);
        let pid = game.child.id();
        store(game);
        assert!(take(&key(1)).is_none());
        assert!(process_gone(pid, Duration::from_secs(6)));
    }

    #[test]
    fn dead_game_is_reaped_and_counted() {
        let _serial = SERIAL.lock().unwrap_or_else(|e| e.into_inner());
        let child = Command::new("cmd").args(["/c", "exit 1"]).stdin(Stdio::piped()).spawn().unwrap();
        store(WarmGame::new(child, key(1), profile()));
        std::thread::sleep(Duration::from_millis(500));
        let before = failures();
        assert!(reap());
        assert_eq!(failures(), before + 1);
        assert!(take(&key(1)).is_none());
    }

    #[test]
    fn crashed_game_that_stays_open_is_reaped_and_closed() {
        let _serial = SERIAL.lock().unwrap_or_else(|e| e.into_inner());
        let game = WarmGame::new(waiting_process(), key(5), profile());
        let pid = game.child.id();
        game.crash.observe("#@!@# Game crashed! Crash report saved to: #@!@# x.txt");
        store(game);
        assert!(reap());
        assert!(!exists());
        assert!(process_gone(pid, Duration::from_secs(8)));
    }

    #[test]
    fn closing_the_launcher_waits_for_the_hidden_game() {
        let _serial = SERIAL.lock().unwrap_or_else(|e| e.into_inner());
        let game = WarmGame::new(waiting_process(), key(6), profile());
        let pid = game.child.id();
        store(game);
        discard_on_exit();
        assert!(process_gone(pid, Duration::from_millis(300)), "launcher kapanırken gizli oyun açık kaldı");
    }

    #[test]
    fn interrupt_cancels_running_preparation() {
        let _serial = SERIAL.lock().unwrap_or_else(|e| e.into_inner());
        let cancel = begin_preparing().expect("hazırlık başlar");
        assert!(!cancel.load(Ordering::Relaxed));
        interrupt();
        assert!(cancel.load(Ordering::Relaxed));
        end_preparing();
    }

    #[test]
    fn wait_idle_stops_when_play_is_cancelled() {
        let _serial = SERIAL.lock().unwrap_or_else(|e| e.into_inner());
        let _prep = begin_preparing().unwrap();
        let cancelled = AtomicBool::new(true);
        let started = Instant::now();
        wait_idle(Duration::from_secs(10), &cancelled);
        assert!(started.elapsed() < Duration::from_secs(2));
        end_preparing();
    }

    #[test]
    fn wait_idle_waits_for_a_closing_game() {
        let _serial = SERIAL.lock().unwrap_or_else(|e| e.into_inner());
        let game = WarmGame::new(waiting_process(), key(3), profile());
        let pid = game.child.id();
        store(game);
        discard();
        wait_idle(Duration::from_secs(10), &AtomicBool::new(false));
        assert!(process_gone(pid, Duration::from_millis(300)), "eski oyun kapanmadan beklemek bitti");
    }

    #[test]
    fn wait_idle_returns_after_preparing_ends() {
        let _serial = SERIAL.lock().unwrap_or_else(|e| e.into_inner());
        assert!(begin_preparing().is_some());
        assert!(begin_preparing().is_none());
        let ender = std::thread::spawn(|| {
            std::thread::sleep(Duration::from_millis(200));
            end_preparing();
        });
        let started = Instant::now();
        wait_idle(Duration::from_secs(10), &AtomicBool::new(false));
        assert!(started.elapsed() >= Duration::from_millis(150));
        assert!(started.elapsed() < Duration::from_secs(5));
        ender.join().unwrap();
    }
}
