//! Takılı kalan oyun süreçleri. Çöken oyun bazen hiç kapanmaz (Java'nın kapanış kancası takılır) ve mod dosyalarını
//! kilitler: sonraki açılışta hiçbir sürüm kurulamaz ("Erişim engellendi"). Üç önlem: hazır oyun launcher'la birlikte
//! kapanır (`Tether`), çöktüğünü yazan oyuna kısa süre tanınır (`Crash`), dosyaları tutan penceresiz Java sonlandırılır.
use std::path::{Path, PathBuf};
use std::sync::{Arc, Mutex};
use std::time::{Duration, Instant};

/// Minecraft çökünce çıktıya yazdığı satır (çökme raporunun yolu da bu satırdadır).
const CRASH_MARKER: &str = "#@!@# Game crashed!";
/// Çöktüğünü yazan oyunun kendiliğinden kapanması için tanınan süre (PClient'ın kendi bekçisi 8 saniyede kapatır).
const CRASH_GRACE: Duration = Duration::from_secs(12);
/// Bundan genç penceresiz oyuna dokunulmaz: henüz açılıyor olabilir.
const MIN_AGE: Duration = Duration::from_secs(60);

/// Oyunun çıktısından anlaşılan çökme anı.
#[derive(Clone, Default)]
pub struct Crash(Arc<Mutex<Option<Instant>>>);

impl Crash {
    pub fn observe(&self, line: &str) {
        if line.contains(CRASH_MARKER)
            && let Ok(mut at) = self.0.lock()
        {
            at.get_or_insert_with(Instant::now);
        }
    }
    pub fn happened(&self) -> bool {
        self.0.lock().is_ok_and(|at| at.is_some())
    }
    /// Çöktü ama süresi içinde kapanmadı.
    pub fn stuck(&self) -> bool {
        self.stuck_after(CRASH_GRACE)
    }
    fn stuck_after(&self, grace: Duration) -> bool {
        self.0.lock().is_ok_and(|at| at.is_some_and(|at| at.elapsed() >= grace))
    }
}

/// Süreç kapanana kadar bekler; çöktüğünü yazıp kapanmazsa sonlandırır.
pub fn wait(child: &mut std::process::Child, crash: &Crash) -> std::io::Result<std::process::ExitStatus> {
    loop {
        if let Some(status) = child.try_wait()? {
            return Ok(status);
        }
        if crash.stuck() {
            let _ = child.kill();
            return child.wait();
        }
        std::thread::sleep(Duration::from_millis(200));
    }
}

/// Dosyayı tutan süreç.
#[derive(Debug, Clone)]
struct Holder {
    pid: u32,
    exe: PathBuf,
    age: Duration,
    window: bool,
}

impl Holder {
    /// Ekranda hiçbir penceresi olmayan, yeni açılmamış Java: çöküp takılmış oyundur.
    fn stuck(&self) -> bool {
        let java = self
            .exe
            .file_stem()
            .and_then(|n| n.to_str())
            .is_some_and(|n| n.eq_ignore_ascii_case("java") || n.eq_ignore_ascii_case("javaw"));
        java && !self.window && self.age >= MIN_AGE
    }
}

/// Klasördeki jar'ları tutan takılı oyunları sonlandırır; kaç tanesini kapattığını döner.
pub fn release(mods: &Path) -> usize {
    holders(&jars(mods)).iter().filter(|h| h.stuck()).filter(|h| terminate(h.pid)).count()
}

/// Klasördeki jar'ları hâlâ bir oyun tutuyor mu (oyuncu oyunu açık bırakmış).
pub fn in_use(mods: &Path) -> bool {
    !holders(&jars(mods)).is_empty()
}

fn jars(mods: &Path) -> Vec<PathBuf> {
    std::fs::read_dir(mods)
        .map(|entries| {
            entries
                .flatten()
                .map(|e| e.path())
                .filter(|p| p.extension().is_some_and(|x| x.eq_ignore_ascii_case("jar")))
                .collect()
        })
        .unwrap_or_default()
}

#[cfg(windows)]
pub use win::Tether;
#[cfg(windows)]
use win::{holders, terminate};

#[cfg(windows)]
mod win {
    use super::Holder;
    use std::os::windows::ffi::OsStrExt;
    use std::os::windows::io::AsRawHandle;
    use std::path::PathBuf;
    use std::time::{Duration, SystemTime};
    use windows::Win32::Foundation::{CloseHandle, HANDLE, HWND, LPARAM};
    use windows::Win32::System::JobObjects::*;
    use windows::Win32::System::RestartManager::*;
    use windows::Win32::System::Threading::*;
    use windows::Win32::UI::WindowsAndMessaging::{EnumWindows, GetWindowThreadProcessId, IsWindowVisible};
    use windows::core::{BOOL, PCWSTR, PWSTR};

    /// Süreci launcher'a bağlar: launcher nasıl kapanırsa kapansın (çökme dahil) süreç de kapanır.
    pub struct Tether(HANDLE);
    // SAFETY: iş nesnesi tanıtıcısı herhangi bir iş parçacığından kullanılabilir.
    unsafe impl Send for Tether {}
    unsafe impl Sync for Tether {}

    impl Tether {
        pub fn attach(child: &std::process::Child) -> Option<Self> {
            // SAFETY: tanıtıcılar bu işlev boyunca geçerli; başarısız olursa iş nesnesi Drop ile kapanır.
            unsafe {
                let tether = Self(CreateJobObjectW(None, PCWSTR::null()).ok()?);
                tether.limit(JOB_OBJECT_LIMIT_KILL_ON_JOB_CLOSE).ok()?;
                AssignProcessToJobObject(tether.0, HANDLE(child.as_raw_handle())).ok()?;
                Some(tether)
            }
        }
        /// Bağı çözer: oyun artık oyuncunun, launcher kapansa da açık kalır.
        pub fn untie(self) {
            let _ = self.limit(JOB_OBJECT_LIMIT(0));
        }
        fn limit(&self, flags: JOB_OBJECT_LIMIT) -> windows::core::Result<()> {
            let mut info = JOBOBJECT_EXTENDED_LIMIT_INFORMATION::default();
            info.BasicLimitInformation.LimitFlags = flags;
            // SAFETY: yapı türü ve boyutu bilgi sınıfıyla eşleşir.
            unsafe {
                SetInformationJobObject(
                    self.0,
                    JobObjectExtendedLimitInformation,
                    (&raw const info).cast(),
                    size_of::<JOBOBJECT_EXTENDED_LIMIT_INFORMATION>() as u32,
                )
            }
        }
    }
    impl Drop for Tether {
        fn drop(&mut self) {
            // SAFETY: tanıtıcı yalnızca burada kapanır.
            unsafe {
                let _ = CloseHandle(self.0);
            }
        }
    }

    /// Dosyalardan en az birini açık tutan süreçler (Windows Restart Manager).
    pub fn holders(files: &[PathBuf]) -> Vec<Holder> {
        if files.is_empty() {
            return vec![];
        }
        let names: Vec<Vec<u16>> = files.iter().map(|f| f.as_os_str().encode_wide().chain([0]).collect()).collect();
        let pointers: Vec<PCWSTR> = names.iter().map(|n| PCWSTR(n.as_ptr())).collect();
        let mut session = 0;
        let mut key = [0u16; CCH_RM_SESSION_KEY as usize + 1];
        let mut list = vec![RM_PROCESS_INFO::default(); 32];
        let mut count = 0;
        // SAFETY: bütün arabellekler çağrılar boyunca yaşar; açılan oturum her durumda kapatılır.
        unsafe {
            if RmStartSession(&mut session, None, PWSTR(key.as_mut_ptr())).is_err() {
                return vec![];
            }
            if RmRegisterResources(session, Some(&pointers), None, None).is_ok() {
                let (mut needed, mut reasons) = (0, 0);
                let mut size = list.len() as u32;
                if RmGetList(session, &mut needed, &mut size, Some(list.as_mut_ptr()), &mut reasons).is_ok() {
                    count = size as usize;
                }
            }
            let _ = RmEndSession(session);
        }
        list.truncate(count);
        let windows = windowed();
        list.iter()
            .filter(|p| p.Process.dwProcessId != std::process::id())
            .filter_map(|p| {
                let pid = p.Process.dwProcessId;
                let t = p.Process.ProcessStartTime;
                let seconds = (u64::from(t.dwHighDateTime) << 32 | u64::from(t.dwLowDateTime)) / 10_000_000;
                // FILETIME 1601'den, SystemTime 1970'ten başlar.
                let started = SystemTime::UNIX_EPOCH + Duration::from_secs(seconds.checked_sub(11_644_473_600)?);
                let age = started.elapsed().unwrap_or_default();
                Some(Holder { pid, exe: exe(pid)?, age, window: windows.contains(&pid) })
            })
            .collect()
    }

    fn exe(pid: u32) -> Option<PathBuf> {
        // SAFETY: arabellek uzunluğu çağrıya verilir; tanıtıcı kapatılır.
        unsafe {
            let process = OpenProcess(PROCESS_QUERY_LIMITED_INFORMATION, false, pid).ok()?;
            let mut buffer = [0u16; 1024];
            let mut len = buffer.len() as u32;
            let result = QueryFullProcessImageNameW(process, PROCESS_NAME_WIN32, PWSTR(buffer.as_mut_ptr()), &mut len);
            let _ = CloseHandle(process);
            result.ok()?;
            Some(PathBuf::from(String::from_utf16_lossy(&buffer[..len as usize])))
        }
    }

    /// Ekranda görünen penceresi olan süreçler.
    fn windowed() -> Vec<u32> {
        unsafe extern "system" fn each(window: HWND, out: LPARAM) -> BOOL {
            // SAFETY: `out`, aşağıdaki çağrı boyunca yaşayan vektördür.
            unsafe {
                if IsWindowVisible(window).as_bool() {
                    let mut pid = 0;
                    GetWindowThreadProcessId(window, Some(&mut pid));
                    (*(out.0 as *mut Vec<u32>)).push(pid);
                }
            }
            true.into()
        }
        let mut pids: Vec<u32> = vec![];
        // SAFETY: geri çağırma eşzamanlıdır, vektör çağrıdan uzun yaşar.
        unsafe {
            let _ = EnumWindows(Some(each), LPARAM(&raw mut pids as isize));
        }
        pids
    }

    /// Süreci sonlandırır ve dosyaları bırakmasını bekler.
    pub fn terminate(pid: u32) -> bool {
        // SAFETY: tanıtıcı kullanımdan sonra kapatılır.
        unsafe {
            let Ok(process) = OpenProcess(PROCESS_TERMINATE | PROCESS_SYNCHRONIZE, false, pid) else { return false };
            let done = TerminateProcess(process, 1).is_ok();
            if done {
                WaitForSingleObject(process, 5000);
            }
            let _ = CloseHandle(process);
            done
        }
    }
}

#[cfg(not(windows))]
pub struct Tether;
#[cfg(not(windows))]
impl Tether {
    pub fn attach(_: &std::process::Child) -> Option<Self> {
        None
    }
    pub fn untie(self) {}
}
#[cfg(not(windows))]
fn holders(_: &[PathBuf]) -> Vec<Holder> {
    vec![]
}
#[cfg(not(windows))]
fn terminate(_: u32) -> bool {
    false
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::process::{Child, Command, Stdio};

    fn sleeper() -> Child {
        Command::new("cmd").args(["/c", "more"]).stdin(Stdio::piped()).stdout(Stdio::null()).spawn().unwrap()
    }
    fn exits(child: &mut Child, limit: Duration) -> bool {
        let until = Instant::now() + limit;
        while Instant::now() < until {
            if !matches!(child.try_wait(), Ok(None)) {
                return true;
            }
            std::thread::sleep(Duration::from_millis(50));
        }
        false
    }
    fn holder(exe: &str, age: u64, window: bool) -> Holder {
        Holder { pid: 1, exe: PathBuf::from(exe), age: Duration::from_secs(age), window }
    }

    #[test]
    fn only_an_old_java_without_a_window_is_stuck() {
        assert!(holder("C:/x/java.exe", 120, false).stuck());
        assert!(holder("C:/x/javaw.exe", 120, false).stuck());
        assert!(!holder("C:/x/java.exe", 120, true).stuck(), "oynanan oyun kapatılmaz");
        assert!(!holder("C:/x/java.exe", 10, false).stuck(), "yeni açılan oyun kapatılmaz");
        assert!(!holder("C:/x/explorer.exe", 120, false).stuck(), "başka uygulama kapatılmaz");
    }

    #[test]
    fn crash_is_read_from_the_game_output() {
        let crash = Crash::default();
        crash.observe("[22:04:01] [main/INFO]: Stopping!");
        assert!(!crash.happened());
        crash.observe("#@!@# Game crashed! Crash report saved to: #@!@# C:\\game\\crash-reports\\x.txt");
        assert!(crash.happened());
        assert!(!crash.stuck(), "kapanması için süre tanınır");
        assert!(crash.stuck_after(Duration::ZERO));
    }

    #[test]
    fn a_crashed_game_that_never_exits_is_ended() {
        let mut child = sleeper();
        let crash = Crash(Arc::new(Mutex::new(Some(Instant::now() - CRASH_GRACE))));
        let started = Instant::now();
        assert!(!wait(&mut child, &crash).unwrap().success());
        assert!(started.elapsed() < Duration::from_secs(5));
    }

    #[cfg(windows)]
    #[test]
    fn a_tethered_game_ends_with_the_launcher_unless_untied() {
        let mut child = sleeper();
        drop(Tether::attach(&child).expect("iş nesnesi"));
        assert!(exits(&mut child, Duration::from_secs(5)), "launcher kapanınca gizli oyun da kapanır");
        let mut played = sleeper();
        Tether::attach(&played).expect("iş nesnesi").untie();
        assert!(!exits(&mut played, Duration::from_secs(1)), "oyuncunun açtığı oyun launcher'la kapanmaz");
        let _ = played.kill();
    }

    #[cfg(windows)]
    #[test]
    fn finds_the_process_that_locks_a_mod() {
        let dir = std::env::temp_dir().join(format!("patronlauncher-stuck-{}", uuid::Uuid::new_v4()));
        std::fs::create_dir_all(&dir).unwrap();
        let jar = dir.join("PClient.jar");
        std::fs::write(&jar, b"x").unwrap();
        assert!(!in_use(&dir));
        let script = format!("$f=[IO.File]::Open('{}','Open','Read','Read'); Start-Sleep 60", jar.display());
        let mut child = Command::new("powershell").args(["-NoProfile", "-Command", &script]).stdin(Stdio::null()).spawn().unwrap();
        let until = Instant::now() + Duration::from_secs(20);
        while !in_use(&dir) && Instant::now() < until {
            std::thread::sleep(Duration::from_millis(200));
        }
        assert_eq!(holders(&[jar]).iter().map(|h| h.pid).collect::<Vec<_>>(), [child.id()]);
        assert_eq!(release(&dir), 0, "Java olmayan uygulama kapatılmaz");
        assert!(terminate(child.id()));
        assert!(exits(&mut child, Duration::from_secs(5)));
        assert!(!in_use(&dir));
        std::fs::remove_dir_all(dir).unwrap();
    }
}
