# PClient Mods tab and quick restart — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Install Fabric mods from PClient's Modrinth screen, stored per Minecraft version, and offer "restart now / later" with a quick restart that returns the player to the same world or server.

**Architecture:** The launcher owns mod files: a per-version store `root/pclient/mods/<mc>/` driven by the existing `mods.rs` resolver/installer, synced into `pclient/game/mods` as `PatronMod-*` files in `pclient::prepare`. PClient talks to it over the existing token bridge. Restart: PClient asks the bridge, which records `resume.json`, waits for the game to exit and relaunches PClient; PClient consumes `resume.json` on its title screen using existing `Game.openWorld` / `Game.connect`.

**Tech Stack:** Rust (Tauri launcher, `anyhow`, `serde_json`, `zip`), Java 8 core + Fabric adapters, JUnit 5.

**Spec:** `Docs/superpowers/specs/2026-11-29-pclient-mods-tab-design.md`

## Global Constraints

- Core stays Java 8, no Minecraft imports. No adapter changes are expected: `Game` already has `worldKey()`, `currentServer()`, `disconnect()`, `quit()`, `openWorld(id, parent)`, `connect(address, parent)`, `isModLoaded(id)`.
- Launcher game-launch code (`game.rs`, the launch half of `core/app.rs`) is not modified; restart dispatches the existing `Action::LaunchPClient`.
- Store files live in `root/pclient/mods/<mc>/` (with `mods/` and `mods.lock.json`, the `mods.rs` layout). Synced copies in `game/mods` are named `PatronMod-<filename>`; nothing else in `game/mods` is touched.
- PClient lang files: `tr_tr.json` and `en_us.json` (both get every new key). No launcher UI in this plan.
- Live release untouched; no Co-Authored-By; `./build.ps1` last, final line `Son sürüm: <path>`.

## Review Focus

1. Incompatible dependency in an install → no file from that install remains in the store (Task 2 test `failed_check_rolls_back_the_whole_install`).
2. 26.3 ↔ 1.21.11 switching → each version's `game/mods` has only its own `PatronMod-*` (Task 1 test `sync_keeps_only_this_versions_mods`).
3. Restart on title screen → no resume target, game simply reopens (Task 4 test `titleScreenRestartHasNoTarget`).
4. Launcher closed → restart button degrades to "Oyunu kapat", no hang (Task 4 test `restartWithoutBridgeQuitsOnly`).
5. Hand-dropped jar in `game/mods` survives sync (Task 1 test `sync_never_touches_foreign_jars`).

---

### Task 1: Per-version store, sync and pending count (Rust)

**Files:** Create `patronlauncher-tauri/src-tauri/src/pclient_mods.rs` (+ `mod pclient_mods;` in `main.rs`); modify `pclient.rs` (`prepare` calls `pclient_mods::sync` after `sync_performance`).

**Interfaces — produces:** `pub fn store(root: &Path, mc: &str) -> PathBuf`; `pub fn sync(root: &Path, mc: &str) -> Result<()>`; `pub fn pending(root: &Path, mc: &str) -> Result<usize>`; `pub const PREFIX: &str = "PatronMod-";`

- [ ] **Step 1: Tests** (in-module, temp root, manifest written with `mods::Manifest`/`Entry` and matching files):
  - `sync_copies_enabled_store_mods`: `a.jar` enabled, `b.jar` disabled → `game/mods/PatronMod-a.jar` exists, no `PatronMod-b.jar`.
  - `sync_keeps_only_this_versions_mods`: store `26.3` has `x.jar`, store `1.21.11` has `y.jar`; `sync("26.3")` then `sync("1.21.11")` → only `PatronMod-y.jar`.
  - `sync_never_touches_foreign_jars`: `handmade.jar` and `PClient.jar` in `game/mods` survive.
  - `pending_counts_differences`: after `sync` → 0; add an enabled entry → 1; disable a synced one → 1.
- [ ] **Step 2:** `cargo test pclient_mods` → FAIL (module missing).
- [ ] **Step 3:** Implement. `pending` = symmetric difference of `{PREFIX+filename | enabled}` and `{PatronMod-* in game/mods}`. `sync` writes only when bytes differ (`profiles::atomic_write`).
- [ ] **Step 4:** `cargo test` → PASS.
- [ ] **Step 5:** Commit `feat(launcher): per-version PClient mod store synced at launch`.

### Task 2: Install / remove / toggle with a jar compatibility check (Rust)

**Files:** `pclient_mods.rs`; widen `fabric_meta`, `constraint_matches`, `any_constraint` in `pclient.rs` to `pub(crate)`; add `pub(crate) fn profile_for(root: &Path, mc: &str) -> Result<Profile>` in `pclient.rs`, shared with `prepare`.

**Interfaces — produces:** `pub fn install(root, mc, project: &str, version: Option<&str>, java: u32) -> Result<Vec<String>>` (added filenames); `pub fn check(jar: &Path, mc: &str, loader: &str, java: u32, present: &[(String, String)]) -> Result<(), Refusal>`; `pub enum Refusal { Minecraft, Loader, Java, Breaks(String) }` with Turkish `Display`; `pub fn remove(root, mc, id)`; `pub fn toggle(root, mc, id, enabled)`; `pub fn listing(root, mc) -> Result<Value>` = `{ "mods": [{id, filename, enabled, user_selected}], "pending": n }`.

- [ ] **Step 1: Tests** (fake jars built with `zip::ZipWriter` holding a `fabric.mod.json`; a local `Fake` `Source` like the one in `mods.rs` tests):
  - `check_rejects_wrong_minecraft`: `depends.minecraft = "~1.21.11"`, mc `26.3` → `Refusal::Minecraft`.
  - `check_rejects_new_java`: `depends.java = ">=25"`, java 21 → `Refusal::Java`.
  - `check_rejects_breaks`: `breaks.sodium = "*"`, present `[("sodium","0.8.14")]` → `Refusal::Breaks("sodium")`.
  - `check_accepts_matching_jar` → `Ok`.
  - `failed_check_rolls_back_the_whole_install`: dependency fails `check` → store manifest and `mods/` identical to before.
- [ ] **Step 2:** `cargo test pclient_mods` → new tests FAIL.
- [ ] **Step 3:** Implement: resolve with the Fabric profile for `mc` → `mods::install` into `store` → `check` every added file against `present` (fabric ids of the store's other enabled jars + performance-pack jars) → on refusal `mods::remove` every added entry and return the refusal as the error.
- [ ] **Step 4:** `cargo test` → PASS.
- [ ] **Step 5:** Commit `feat(launcher): install PClient mods with a fabric.mod.json check`.

### Task 3: Bridge endpoints and restart (Rust)

**Files:** `pclient_bridge.rs`.

**Interfaces — produces:** routes `GET /v1/mods`; `POST /v1/mods/install {project, version?, java}`; `POST /v1/mods/remove {id}`; `POST /v1/mods/toggle {id, enabled}`; `POST /v1/restart {world?, server?}` → `{ "ok": true }` at once. `pub(crate) fn resume_body(world: Option<&str>, server: Option<&str>) -> Option<Value>`; file `game/pclient/resume.json`.

- [ ] **Step 1: Tests:** `resume_body_prefers_world`, `resume_body_is_none_without_target`, `restart_writes_resume_file`, `install_body_needs_a_project`.
- [ ] **Step 2:** `cargo test pclient_bridge` → FAIL.
- [ ] **Step 3:** Implement. mc = `pclient::selected(root).minecraft`. Restart thread: poll `call(bridge, Action::Read)` every 250 ms until `!running && !busy` (max 60 s, then log and stop), then `call(bridge, Action::LaunchPClient)`; on error show and focus the main window.
- [ ] **Step 4:** `cargo test` → PASS.
- [ ] **Step 5:** Commit `feat(launcher): bridge endpoints for PClient mods and quick restart`.

### Task 4: PClient core — store client, duplicates, quick restart

**Files:** Create `pclient/core/src/main/java/com/patron/pclient/bridge/{ModStore,ModDuplicates,QuickRestart}.java`; modify `bridge/Modrinth.java` (`Kind.MOD("mod", "mods", "[\"fabric\"]")`, MOD search adds facet `categories:fabric`, `Hit` gains `slug`), `gui/PClientTitleScreen.java` (`QuickRestart.resume(this)` in `init`). Tests in `pclient/core/src/test/java/com/patron/pclient/bridge/`.

**Interfaces — produces:**
- `ModStore`: `CompletableFuture<Void> install(String project, String version)`, `remove(String id)`, `toggle(String id, boolean on)`, `CompletableFuture<Listing> refresh()`, `static int pending()`, `static boolean installed(String project)`.
- `ModDuplicates`: `static String moduleFor(String slug)` (module id or null): `zoomify, ok-zoomer, logical-zoom, wi-zoom → zoom`; keystrokes-type → `keystrokes`; toggle-sprint-type → `sprint`; fullbright-type → `fullbright`. `static boolean performancePack(String slug)`: `sodium, lithium, ferrite-core, immediatelyfast, krypton, badoptimizations, iris`.
- `QuickRestart`: `static JsonObject target(String worldKey)` (pure); `static void restart()` (send target, then `disconnect()` + `quit()`; sender injectable `static Function<JsonObject, Boolean> sender`); `static boolean available()`; `static void resume(ScreenRef title)` (reads + deletes `gameDir()/pclient/resume.json`, then `openWorld` or `connect`).

- [ ] **Step 1: Tests:** `zoomifyIsTheZoomModule`, `appleSkinIsNoDuplicate`, `sodiumIsInThePerformancePack`; with `FakeGame` recording `worldKey`, opened world, connect address, quit: `worldRestartTargetsTheWorld` (`sp:New World` → `{"world":"New World"}`), `titleScreenRestartHasNoTarget`, `resumeOpensTheWorldOnce`, `resumeJoinsTheServer`, `restartWithoutBridgeQuitsOnly`.
- [ ] **Step 2:** `bash .superpowers/sdd/2026-11-27-pclient-1-21-11/gradle-test.sh` → FAIL.
- [ ] **Step 3:** Implement.
- [ ] **Step 4:** test script → PASS.
- [ ] **Step 5:** Commit `feat(pclient): mod store client, duplicates and quick restart`.

### Task 5: Mods tab, pending toast and badge (PClient GUI)

**Files:** `gui/PClientModrinthScreen.java` (`Tab.MOD` like RESOURCE/SHADER; sections from Modrinth mod categories `optimization, utility, decoration, adventure, magic, technology, storage, food, equipment, mobs, worldgen, library`; per-hit action: duplicate → "Modülü aç" opens that module's `ModuleSettingsScreen`, perf pack → disabled "Performans paketiyle kurulu", installed → enable/disable, else "İndir"; detail view "Yine de kur" behind `askConfirm` for duplicates; Installed tab includes store mods), `gui/PcScreen.java` (pending badge on the PClient menu entry when `ModStore.pending() > 0`), `gui/MessageToasts.java` (pending toast with `mods.restartNow` / `mods.later`; "later" hides it until the next change; when `!QuickRestart.available()` the button reads `mods.quitGame`), lang `tr_tr.json` / `en_us.json`, DevShots shot `55-modrinth-mods` in both adapters.

- [ ] **Step 1: Test:** `PClientModrinthScreenTest.modsTabMarksZoomifyAsPClientZoom` (action label for a `Hit` with slug `zoomify` equals `L.t("mods.openModule")`); existing lang-parity test covers tr/en.
- [ ] **Step 2:** test script → FAIL.
- [ ] **Step 3:** Implement.
- [ ] **Step 4:** test script → PASS; DevShots on 1.21.11, look at `55-modrinth-mods.png`.
- [ ] **Step 5:** Commit `feat(pclient): Mods tab with restart-now-or-later`.

### Task 6: End-to-end check and build

- [ ] With the built launcher: install a small mod in 1.21.11, pick "Sonra", see the badge; pick "Şimdi" in a singleplayer world → game reopens into that world. Report any step that could not be run.
- [ ] `./build.ps1` → last line `Son sürüm: ...`.
- [ ] Final whole-branch review per executing-plans; commit fixes.
