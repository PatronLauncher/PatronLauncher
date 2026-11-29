# PClient Hazır Bekleyen Oyun Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Launcher PClient'ı gizli pencereyle önceden açık tutar; "Oyna" ~1-2 sn içinde ana menüyü gösterir.

**Architecture:** Launcher'da yeni `warm.rs` tek bir gizli oyun sürecini (stdin borusu, stdout okuyucuları, anahtar,
başlangıç zamanı) tutar. Hazırlık `game::run`'ın gizli modu ile yapılır; "Oyna" anahtar eşleşirse oturum/doğrulama
adımlarını atlayıp süreci devralır ve stdin'e `SHOW` yazar. PClient çekirdeğindeki `WarmStart` stdin satırlarını
işler; sürüm katmanları pencereyi gizli oluşturur, gizliyken sesi ve kare hızını kısar.

**Tech Stack:** Rust (Tauri 2), React/TS, Java 21/25 + Fabric Mixin (26.3 `fabric/`, 1.21.11 `fabric-1.21/`).

**Spec:** `Docs/superpowers/specs/2026-11-29-pclient-warm-start-design.md`

## Global Constraints

- Yalnızca PClient; diğer profillerin açılışı değişmez (hazır oyun varsa diğer profil başlarken kapatılır).
- Ayar adı "Oyunu önceden hazırla"; varsayılan: toplam RAM ≥ 11264 MB (12 GB'lık makineler ~11,9 GB raporlar) ise açık.
- Hazır oyun 8 saatten eskiyse devralınmaz, kapatılır.
- Gizliyken: pencere görünmez, ses 0, kare sınırı 5 FPS; `PCLIENT_READY` yalnızca gösterildikten sonra yazılır,
  gizliyken bir kez `PCLIENT_WARM_READY` yazılır.
- stdin protokolü satır tabanlı UTF-8: `SHOW`, `SHOW server <host[:port]>`, `QUIT`. Gizliyken stdin EOF → oyun kapanır.
- Hazırlık hatası sessizdir; "Oyna" bugünkü soğuk açılışa düşer. Ardışık 2 kendiliğinden kapanmada o oturumda yeniden
  denenmez.
- Microsoft oturumu her açılışta ağdan yenilenir (4-5 istek); devralma bu adımı atlamalıdır, yoksa hedef tutmaz.
- AGENTS.md: görev sonunda `./build.ps1`; Co-Authored-By eklenmez.

## Review Focus

1. Gizli oyunun arkadaşlara/Discord'a "oyunda" görünmesi — `SHOW` öncesi launcher'a "Minecraft çalışıyor" durumu
   gitmemeli (Task 4 testi: hazırlık sırasında `running` false kalır).
2. Launcher çökerse gizli JVM sonsuza dek kalmamalı — stdin EOF'ta gizliyse çıkar (Task 1 testi).
3. "Oyna" hazırlık sürerken basılırsa iki hazırlık aynı dosyalara yazmamalı — `wait_idle` (Task 3 testi).
4. Hazır oyun kendiliğinden ölürse "Oyna" ölü süreci devralmamalı ve soğuk açmalı (Task 3 testi).
5. Hesap/bellek/Java/mod değişince eski oturumlu oyun devralınmamalı — anahtar uyuşmazlığı (Task 3, Task 4 testleri).

---

### Task 1: PClient çekirdeği — WarmStart ve hazır işaretleri

**Files:**
- Create: `pclient/core/src/main/java/com/patron/pclient/platform/WarmStart.java`
- Modify: `pclient/core/src/main/java/com/patron/pclient/platform/Game.java` (yeni `void showWindow();`)
- Modify: `pclient/core/src/main/java/com/patron/pclient/platform/Hooks.java` (`announceReady`)
- Test: `pclient/core/src/test/java/com/patron/pclient/platform/WarmStartTest.java`, `FakeGame` (`showWindow` → `calls.add("show")`)

**Interfaces:**
- Produces: `WarmStart.PROPERTY = "pclient.warm"`, `WarmStart.HIDDEN_FPS = 5`, `WarmStart.READY_MARKER = "PCLIENT_WARM_READY"`,
  `static boolean hidden()`, `static void begin(boolean warm)` (gizli durumu kurar; test için de kullanılır),
  `static void start(java.io.InputStream in)` (warm ise daemon okuyucu başlatır), `static void handle(String line)`,
  `static void endOfInput()`.
- `Game.showWindow()`: pencereyi göster + odakla + ses düzeylerini yenile (sürüm katmanı, render iş parçacığında çağrılır).

- [ ] **Step 1: Failing tests** (`WarmStartTest`, FakeGame `execute` hemen çalıştırır)
  - `showRevealsWindowAndEndsHidden`: `begin(true)`; `hidden()` true; `handle("SHOW")` → `hidden()` false, `calls == [show]`.
  - `showServerConnects`: `handle("SHOW server play.example.net:25565")` → `calls == [show, connect play.example.net:25565]`.
  - `quitLineQuits`: `handle("QUIT")` → `calls` içinde `quit`.
  - `endOfInputWhileHiddenQuits` / `endOfInputAfterShowKeepsPlaying`: `endOfInput()` gizliyken `quit`, gösterildikten sonra hiçbir çağrı.
  - `unknownLineIsIgnored`: `handle("HELLO")` → çağrı yok, hâlâ gizli.
  - `coldStartIsNeverHidden`: `begin(false)` → `hidden()` false; `handle("SHOW")` yine `show` çağırmaz (soğuk oyunda protokol kapalı).
- [ ] **Step 2:** core testleri → FAIL (sınıf yok).
- [ ] **Step 3:** `WarmStart` + `Game.showWindow` + FakeGame; `Hooks.announceReady`: gizliyken menüye ulaşınca bir kez
  `PCLIENT_WARM_READY` yazar ve `PCLIENT_READY`'yi yazmaz; gösterildikten sonraki ilk uygun tikte `PCLIENT_READY`.
  `handle` çağrıları `Platform.game().execute` içinde çalışır; okuyucu iş parçacığı yalnızca satırı iletir.
- [ ] **Step 4:** Testler PASS + tüm core test paketi yeşil.
- [ ] **Step 5:** Commit `feat(pclient): warm start protocol in core`.

### Task 2: Sürüm katmanları — gizli pencere, ses, kare sınırı (26.3 ve 1.21.11)

**Files (her iki katmanda aynı adlarla):**
- Create: `pclient/<katman>/src/main/java/com/patron/pclient/mixin/WindowMixin.java` (Window kurucusunda
  `GLFW.glfwCreateWindow` çağrısından hemen önce `WarmStart.hidden()` ise `glfwWindowHint(GLFW_VISIBLE, GLFW_FALSE)`)
- Create: `.../mixin/SoundVolumeMixin.java` (ses motorunun kaynak sesi hesapladığı yöntemin dönüşü gizliyken 0)
- Modify: `.../mixin/FramerateLimitTrackerMixin.java` (gizliyken `HIDDEN_FPS`), mixins json, `Game121`/`Game26.showWindow()`,
  `PClientFabric` başlangıcı `WarmStart.begin(Boolean.getBoolean(WarmStart.PROPERTY)); WarmStart.start(System.in)`.
- Modify: ölçüm betiği `scratchpad/bench/bench.py` — `WARM=1` modu.

- [ ] **Step 1:** Her iki katman derlenir: `cd pclient && gradle build` → BUILD SUCCESSFUL.
- [ ] **Step 2 (kabul ölçümü, 1.21.11):** bench `WARM=1`: `-Dpclient.warm=true` + stdin borusu ile başlat;
  `PCLIENT_WARM_READY` gelene kadar `Get-Process java` ana pencere başlığı boş kalmalı; ardından `SHOW` yaz;
  `SHOW → PCLIENT_READY` ≤ 2,0 sn. Ayrıca stdin kapatılınca süreç 10 sn içinde kendiliğinden çıkmalı.
- [ ] **Step 3 (kabul ölçümü, 26.3):** aynı ölçüm Java 25 ve 26.3 sürüm dosyalarıyla.
- [ ] **Step 4:** Commit `feat(pclient): hidden warm window, muted sound and capped fps until shown`.

### Task 3: Launcher — warm.rs ve game.rs gizli başlatma/devralma

**Files:**
- Create: `patronlauncher-tauri/src-tauri/src/warm.rs` (`mod warm;` main.rs)
- Modify: `patronlauncher-tauri/src-tauri/src/game.rs` (`run` sonundaki izleme kısmı `fn watch(...)`'a ayrılır; gizli mod; `adopt`)

**Interfaces:**
- Produces (warm.rs):
  - `#[derive(Clone, PartialEq, Debug)] pub struct Key { pub account: Option<Uuid>, pub minecraft: String, pub memory_mb: u32, pub java_path: String, pub inputs: String }`
  - `pub struct WarmGame { child, stdin: ChildStdin, key: Key, started: Instant, sink: Arc<Mutex<Option<Notify>>>, readers: Vec<JoinHandle<()>>, profile: Profile }`
  - `pub const MAX_AGE: Duration = 8 saat`; `pub fn store(game: WarmGame)`; `pub fn take(key: &Key) -> Option<WarmGame>`
    (eşleşen, canlı, `MAX_AGE`'den genç ise; aksi halde atılır); `pub fn discard()` (`QUIT` + 5 sn sonra kill);
    `pub fn exists() -> bool`; `pub fn begin_preparing() -> bool` / `end_preparing()`; `pub fn wait_idle(timeout)`;
    `pub fn reap() -> bool` (kendiliğinden ölmüşse atar, hata sayacını artırır, true döner); `pub fn failures() -> u32`;
    `pub fn show_line(server: Option<&ServerTarget>) -> String`.
- Produces (game.rs): `pub fn warm(root, state, version, cancel, key) -> Result<()>` (sessiz notify, `-Dpclient.warm=true`
  argümanların başına, stdin borulu, `warm::store`), `pub fn adopt(root, game: WarmGame, notify, server) -> Result<()>`
  (stdin'e `show_line`, sink'i notify'a bağlar, "Minecraft çalışıyor · işlem N" bildirir, `watch` ile bekler).

- [ ] **Step 1: Failing tests (warm.rs)** — test süreci: `cmd /c more` (stdin borulu; EOF'ta kapanır).
  - `show_line_without_and_with_server`: `"SHOW"`, `"SHOW server play.test.net:25570"`, port yoksa `"SHOW server play.test.net"`.
  - `take_returns_matching_live_game`; `take_discards_mismatched_key` (süreç 6 sn içinde kapanmış, `exists()` false).
  - `take_discards_game_older_than_max_age` (`started` = şimdi − 8 sa − 1 sn).
  - `dead_game_is_reaped_and_counted` (`cmd /c exit 1`; `reap()` true, `failures()` 1, `take` None).
  - `wait_idle_returns_after_preparing_ends` (başka iş parçacığı 200 ms sonra `end_preparing`).
- [ ] **Step 2:** `cargo test --locked warm` → FAIL (modül yok).
- [ ] **Step 3:** warm.rs + game.rs; `run` davranışı soğuk açılışta birebir aynı kalır (mevcut testler).
- [ ] **Step 4:** `cargo test --locked` tümü PASS.
- [ ] **Step 5:** Commit `feat(launcher): warm game slot with hidden spawn and adopt`.

### Task 4: Launcher — PClient girdi parmak izi ve çekirdek entegrasyonu

**Files:**
- Modify: `src-tauri/src/pclient.rs` (`pub fn inputs_fingerprint(root) -> String`, `pub fn write_side_files(root)`)
- Modify: `src-tauri/src/model.rs` (`State.warm_start: Option<bool>`), `core/types.rs` (`Settings.warm_start: bool`),
  `core/app.rs` (zamanlama, `start_game` devralma yolu, yeniden hazırlama tetikleri)

**Interfaces:**
- Consumes: Task 3 `warm::*`, `game::warm`, `game::adopt`.
- Produces: `pub fn warm_default(total_mb: Option<u64>) -> bool` (≥ 11264), `State::warm_enabled(&self) -> bool`.

- [ ] **Step 1: Failing tests**
  - `fingerprint_changes_when_mod_store_or_performance_changes` (pclient.rs): kilit dosyası/performans klasörü değişince farklı, değişmeyince aynı.
  - `warm_default_follows_memory`: `Some(16_000)` true, `Some(11_900)` true, `Some(8_000)` false, `None` false.
  - `settings_round_trip_warm_start` (model.rs): kayıtta yoksa `None`, kaydedilen değer korunur.
  - app: `warm_is_scheduled_after_start_and_after_game_ends` (`warm_at` set), `preparing_warm_does_not_mark_running`
    (gizli hazırlığın durum iletileri `running`'i açmaz), `select_account_discards_and_reschedules`.
- [ ] **Step 2:** `cargo test --locked` → yeni testler FAIL.
- [ ] **Step 3:** Uygula:
  - `inputs_fingerprint`: sha256(pclient.json baytları, seçili sürümün mod deposu kilidi + depo/performans klasörü ad+boyut listesi, gömülü jar uzunluğu).
  - Tick: `warm::reap()`; `warm_at` geçmiş, ayar açık, `!busy && !running`, hesap seçili, `failures() < 2`, sürüm listede,
    Java hazır ve `!warm::exists()` ise iş parçacığında `begin_preparing` → `pclient::prepare` → `game::warm` → `end_preparing`.
    `warm_at`: açılışta +5 sn, `Event::Finished` sonrası +5 sn, hesap seçimi/ayar kaydı/performans kur-reddet/PClient sürüm seçimi
    sonrası `discard` + 3 sn.
  - `start_game` iş parçacığı: önce `wait_idle(120 sn)`. PClient oyna (kurulum değil) ise `Key` kur; `take` → `write_side_files` +
    `game::adopt`; yoksa `discard` + bugünkü yol. PClient dışı başlatmada `discard`.
  - Uygulama kapanırken `discard` (Tauri çıkış olayı).
- [ ] **Step 4:** `cargo test --locked` PASS.
- [ ] **Step 5:** Commit `feat(launcher): schedule, invalidate and adopt the warm PClient`.

### Task 5: Ayarlar sayfası

**Files:** `src/types/core.ts` (`warm_start: boolean`), `src/components/SettingsPage.tsx` (oyun kategorisinde satır
id `warm`, başlık "Oyunu önceden hazırla", açıklama "PClient arka planda hazır bekler; Oyna'ya basınca anında açılır.
Launcher açıkken yaklaşık 1,5-2,5 GB bellek kullanır.", `Switch` → `save_settings`), çeviri dosyası varsa İngilizce karşılık.

- [ ] **Step 1:** `npm run build` (tsc dahil) → PASS.
- [ ] **Step 2:** Commit `feat(ui): warm start setting`.

### Task 6: Uçtan uca doğrulama ve derleme

- [ ] **Step 1:** `./build.ps1` → başarılı, `Son sürüm:` satırı.
- [ ] **Step 2:** Yeni launcher ile elle doğrulanamayan adımlar kullanıcıya listelenir (Oyna süresi, hesap değiştirme, sunucuya katıl).
- [ ] **Step 3:** Commit bundled PClient jars `build: bundled PClient jars with warm start`.
