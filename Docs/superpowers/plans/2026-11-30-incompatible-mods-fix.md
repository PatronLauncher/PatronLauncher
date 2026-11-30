# Uyumsuz mod onarımı — uygulama planı

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Fabric "Incompatible mods" / bozuk mod çökmesini tanımak, anlaşılır bir pencerede göstermek ve tek tıkla düzeltip oyunu yeniden açmak.

**Architecture:** Rust `crash.rs` (günlük ayrıştırma, mod envanteri, saf plan, uygulama); oyun iş parçacığı çöküşte `crash::report` üretir; çekirdek `Event::Crashed` → `Snapshot.crash`; `Action::FixCrash` işi planı uygular; React `CrashDialog` gösterir ve başarıdan sonra aynı oyunu yeniden başlatır. Fabric açılışlarına `-Dfabric.noGui=true`.

**Tech Stack:** Rust (Tauri 2), React + TypeScript.

**Spec:** `Docs/superpowers/specs/2026-11-30-incompatible-mods-fix-design.md`

## Global Constraints

- Temel modlar (`PClient.jar`, `PatronPerf-*`) asla kapatılmaz, taşınmaz, silinmez.
- Hiçbir mod silinmez: mağaza modu manifestte kapatılır, elle atılmış jar `patron-disabled-mods/` klasörüne taşınır.
- Güncelleme/kurulum yalnızca PClient mağazasında (`pclient_mods::install`); launcher profillerinde yalnızca kapatma/kenara alma.
- Yeni komutlar `main.rs`, `build.rs`, `permissions/core.toml`'a eklenir. Metinler Türkçe kaynak + 9 dil.
- Commit'lerde Co-Authored-By yok. Görev sonunda `./build.ps1`.

## Review Focus

1. Günlükte tanınan blok yokken (başka çökme) yanlışlıkla mod kapatılmamalı; bugünkü hata satırı kalmalı.
2. Yalnızca temel modların karıştığı çakışmada otomatik düzeltme sunulmamalı.
3. Kapatılan mağaza moduna bağlı etkin modlar da kapatılmalı; aksi halde oyun yine açılmaz.
4. Düzeltme sırasında hazır oyun dosyaları tutuyor olmamalı (düzeltmeden önce kapatılır).
5. Bozuk jar yolu mods klasörü dışını gösteriyorsa ona dokunulmamalı.

---

### Task 1: Günlük ayrıştırma — `crash::parse`

**Files:** Create `src-tauri/src/crash.rs`; `main.rs` (`mod crash;`).

**Produces:** `Diagnosis { involved: Vec<ModRef>, replace, remove, add, corrupt: Vec<String>, details: String }`, `ModRef { id, name }`, `pub fn parse(log: &str) -> Option<Diagnosis>`, `pub fn read_log(game_dir: &Path) -> Option<String>` (son 2 MB; `patronlauncher-game.log`, boşsa `logs/latest.log`).

- [ ] Testler (gerçek üç örnek): `parses_sodium_iris_replace`, `parses_breaks_any_version`, `parses_corrupt_jar`, `parses_missing_dependency`, `unrelated_crash_is_none`.
- [ ] Uygula; commit `feat: recognise Fabric incompatible-mod crashes`.

### Task 2: Envanter ve plan

**Produces:** `Kind { Base, Store { project, installed_at }, Manual }`, `Jar { file, id, kind }`, `pub fn inventory(mods: &Path, store: Option<&Manifest>, prefix: &str) -> Vec<Jar>`; `Step { Update{id,name,project}, Install{id}, Disable{id,name,project}, SetAside{id,name,file}, Reinstall{name,project} }`; `pub fn plan(diag, jars, can_update: bool) -> Vec<Step>`.

- [ ] Testler: `store_target_is_updated_when_possible`, `store_target_is_disabled_without_updates`, `manual_target_is_set_aside`, `base_only_conflict_has_no_plan`, `base_target_disables_newest_involved_user_mod`, `corrupt_store_jar_reinstalled_manual_set_aside`, `missing_dependency_installs_when_store_else_disables_requirer`.
- [ ] Uygula; commit `feat: plan fixes for incompatible mods`.

### Task 3: Uygulama + `-Dfabric.noGui`

**Produces:** `Target { Pclient { mc }, Profile(Profile) }`, `pub fn report(root, target) -> Option<CrashReport>`, `CrashReport { pclient, profile: Option<Uuid>, diagnosis, steps, fixable }`, `pub fn apply(root, target, steps, java: u32) -> Result<Vec<String>>`, `pub const DISABLED: &str = "patron-disabled-mods"`.

- [ ] Testler: `set_aside_moves_manual_jar_into_disabled_folder`, `disable_store_mod_also_disables_dependents`, `corrupt_path_outside_mods_is_ignored`, `report_from_log_in_game_dir`, `fabric_launch_disables_fabric_gui`.
- [ ] Commit `feat: apply incompatible-mod fixes`.

### Task 4: Çekirdek ve komutlar

**Produces:** `Event::Crashed(CrashReport)`, `Snapshot.crash`, `Action::FixCrash`, `Action::DismissCrash`, `Event::CrashFixed(Result<Vec<String>, String>)` → `Snapshot.crash_fixed`; komutlar `crash_fix`, `crash_dismiss`.

- [ ] Testler: `crashed_event_publishes_report`, `fix_crash_refused_while_running`, `fix_crash_applies_and_clears_report`.
- [ ] `start_game` iş parçacığı oyun hatasında `crash::report` → `Event::Crashed`. Commit `feat: crash report and fix job in core`.

### Task 5: Arayüz

**Files:** Create `src/components/CrashDialog.tsx`; Modify `src/App.tsx`, `src/types/core.ts`, stiller, i18n.

- [ ] Pencere: "Oyun açılamadı", sebep cümlesi, adım listesi, Otomatik düzelt / Ayrıntılar / Kapat; bitince özet + "Oyunu başlat".
- [ ] `npm run build`, i18n 9 dil. Commit `feat: crash dialog with one-click fix`.

### Task 6: Bitiş

- [ ] `./build.ps1`; gerçek uçtan uca deneme (kopya klasörde çakışan iki jar ile 1.21.11 → tanı → düzeltme → menü).
- [ ] Son inceleme, düzeltmeler, rapor.
