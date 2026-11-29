# İlk açılış kurulumu ve içe aktarma — uygulama planı

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** İlk açılışta Dil → Veri klasörü → İçe aktar sihirbazı; `.minecraft` (ya da seçilen klasör) içeriğini PClient'a ve/veya yeni bir vanilla profile kopyalama; aynı içe aktarma Ayarlar'dan da açılır.

**Architecture:** Rust: `nbt.rs` (servers.dat), `import.rs` (bul/tara/kopyala), `location.rs` (veri klasörü işaretçisi + klasör seçici), core'da `Action::Import` işi. Java: `ImportedOptions` ön yüklemede PClient ayarlarını birleştirir. React: `SetupWizard` + `ImportPanel`.

**Tech Stack:** Rust (Tauri 2, windows 0.62 COM), Java 21/25 (Fabric), React + TypeScript.

**Spec:** `Docs/superpowers/specs/2026-11-30-first-run-import-design.md`

## Global Constraints

- Kaynak klasöre asla yazılmaz; bağlantı/junction izlenmez.
- Modlar, hesap dosyaları ve `config/` asla kopyalanmaz.
- Yeni Rust bağımlılığı eklenmez (klasör seçici `windows` COM ile; yalnızca özellik eklenir).
- Yeni komutlar `main.rs`, `build.rs` ve `permissions/core.toml`'a eklenir (`acl_tests` korur).
- Arayüz metinleri Türkçe kaynak; `node scripts/i18n.mjs --write` sonrası 9 dil doldurulur; `node scripts/i18n.mjs` temiz.
- Commit'lerde Co-Authored-By yok. Görev sonunda `./build.ps1`.
- Çalışma testi: `cargo test --locked` (CARGO_HOME/RUSTUP_HOME = `.tools/cargo`, `.tools/rustup`).

## Review Focus

1. Hedefte aynı adlı dünya varken içe aktarma — eskisi asla üzerine yazılmamalı.
2. Yarıda iptal/hata — hedefte yarım dünya ya da gizli hazırlık klasörü kalmamalı.
3. PClient'ı hiç açmamış oyuncu — içe aktarmadan sonra ilk açılışta önerilen video ayarları yine uygulanmalı.
4. Özel veri klasörü seçildikten sonra yeniden açılış — eski veri taşıma kodu yanlış klasörde çalışmamalı; sihirbaz 3. adımdan sürmeli.
5. Bozuk `servers.dat` — içe aktarmanın geri kalanı yine tamamlanmalı.

---

### Task 1: NBT okuyucu/yazıcı ve sunucu birleştirme

**Files:** Create `patronlauncher-tauri/src-tauri/src/nbt.rs`; Modify `main.rs` (`mod nbt;`).

**Interfaces — Produces:**
- `pub enum Tag { End, Byte(i8), Short(i16), Int(i32), Long(i64), Float(f32), Double(f64), ByteArray(Vec<i8>), String(String), List(u8, Vec<Tag>), Compound(Vec<(String, Tag)>), IntArray(Vec<i32>), LongArray(Vec<i64>) }`
- `pub fn read(bytes: &[u8]) -> Result<(String, Tag)>` (kök adı + kök compound), `pub fn write(name: &str, tag: &Tag) -> Vec<u8>`
- `pub fn server_count(bytes: &[u8]) -> Result<usize>`
- `pub fn merge_servers(target: Option<&[u8]>, source: &[u8]) -> Result<(Vec<u8>, usize)>` (yeni dosya, eklenen sayısı)

- [ ] Testler: `round_trip_preserves_all_tags` (her etiket türünü içeren compound yaz→oku→yaz aynı bayt), `merge_skips_same_address` (hedef `Play.Example.net:25565` varken kaynak `play.example.net` ve `other.net` → 1 eklenir, hedefin kendi girdileri ve alanları korunur), `merge_without_target_copies_source`, `truncated_file_is_error`. Önce çalıştır, derlenmez/başarısız.
- [ ] Uygula: big-endian; `TAG_String` Java'nın değiştirilmiş UTF-8'i (standart UTF-8 + `\0` → C0 80 dönüşümü yeterli); derinlik sınırı 64; dizi uzunlukları kalan bayttan büyükse hata. Adres anahtarı: `ip` trim, küçük harf, sonda `:25565` atılır.
- [ ] `cargo test --locked nbt` → geçer. Commit `feat: NBT reader/writer and server list merge`.

### Task 2: Kaynak bulma, tarama, sürüm çözümleme

**Files:** Create `src/import.rs`; Modify `main.rs`.

**Interfaces — Produces:**
- `pub fn default_source() -> Option<PathBuf>` (`%APPDATA%\.minecraft`, varsa)
- `pub fn locate(picked: &Path) -> Result<PathBuf>` (kendisi, `.minecraft`, `minecraft` sırasıyla; işaret: `saves/` dizini ya da `options.txt`/`servers.dat` dosyası)
- `#[derive(Serialize)] pub struct Scan { path: String, worlds: Vec<World>, servers: usize, options: bool, screenshots: usize, screenshots_bytes: u64, packs_bytes: u64, last_version: Option<String> }`, `pub struct World { folder: String, bytes: u64 }`
- `pub fn scan(source: &Path) -> Result<Scan>`
- `pub fn resolve_version(last: Option<&str>, releases: &[String]) -> Option<String>` (`releases` en yeniden eskiye)
- `fn last_version_id(source: &Path) -> Option<String>` (`launcher_profiles.json`, en yeni `lastUsed`)

- [ ] Testler: `locate_descends_into_instance_folder` (`x/.minecraft/saves` → `x/.minecraft`), `locate_rejects_unrelated_folder`, `scan_counts_worlds_with_level_dat_only` (level.dat'sız klasör sayılmaz; boyut toplanır), `scan_counts_servers_and_screenshots`, `resolve_version_cases` (`latest-release`→ilk, `fabric-loader-0.16.10-1.21.4`→`1.21.4` (`1.21` de listede iken), `1.21.11`→aynı, bilinmeyen→ilk, `None`→ilk, boş liste→None).
- [ ] Uygula: `storage::size` ile boyut (bağlantı izlemez); sembolik bağlantı olan dünya klasörleri atlanır; bozuk `servers.dat` → `servers: 0`.
- [ ] Testler geçer. Commit `feat: detect and scan Minecraft folders for import`.

### Task 3: Kopyalama motoru

**Files:** Modify `src/import.rs`; Modify `Cargo.toml` (`windows` özelliği `Win32_Storage_FileSystem`).

**Interfaces — Produces:**
- `#[derive(Deserialize, Clone)] pub struct Plan { source: String, pclient: bool, profile: Option<Uuid>, packs: bool }` (profil core tarafından önceden oluşturulur)
- `#[derive(Serialize, Clone, Default)] pub struct Summary { worlds: usize, renamed: usize, servers: usize, screenshots: usize, packs: usize, options: bool, servers_unreadable: bool, cancelled: bool }`
- `pub fn run(root: &Path, plan: &Plan, profile: Option<&Profile>, cancel: &AtomicBool, progress: impl FnMut(String)) -> Result<Summary>`
- `pub fn required_bytes(scan: &Scan, packs: bool) -> u64`, `pub fn free_bytes(path: &Path) -> Option<u64>`
- `pub const PCLIENT_IMPORT_OPTIONS: &str = "patron-import-options.txt"`
- `fn pclient_options(source_options: &str) -> String` (süzgeç; spec'teki önek listesi + `version`)

- [ ] Testler (geçici klasörlerle): `world_copy_never_overwrites_existing` (hedefte `World` varken → `World (içe aktarıldı)`, sonra `World (içe aktarıldı 2)`; eski içerik aynı), `session_lock_and_mods_are_not_copied`, `cancel_leaves_no_staging_folder` (ilk dosyadan sonra iptal → `saves` altında `.patron-import-*` yok, yarım dünya yok), `screenshot_same_size_is_skipped_different_is_renamed`, `pclient_options_filtered` (`key_key.jump`, `fov`, `soundCategory_master`, `version` kalır; `renderDistance`, `graphicsMode` düşer), `profile_target_gets_full_options_and_servers`, `pclient_servers_are_merged`, `bad_servers_file_does_not_stop_import` (`servers_unreadable: true`, dünyalar kopyalandı), `source_is_unchanged` (kaynak ağacının dosya listesi+boyutları önce/sonra aynı).
- [ ] Uygula: dünya → `<hedef>/saves/.patron-import-<uuid>/` içine kopya, bitince `rename`; hata/iptalde hazırlık silinir. Dosya kopyası 8 MB parçalı, parça başı iptal kontrolü. Paketler (`resourcepacks`, `shaderpacks`) yalnızca `packs` ise. PClient ayarları `PCLIENT_IMPORT_OPTIONS`'a (varsa üzerine yazılır). Profil hedefinde `options.txt`/`servers.dat` aynen. `free_bytes`: `GetDiskFreeSpaceExW`.
- [ ] Testler geçer. Commit `feat: safe copy engine for importing worlds, servers and settings`.

### Task 4: Core'a bağlama ve komutlar

**Files:** Modify `src/core/types.rs`, `src/core/app.rs`, `src/commands.rs`, `src/main.rs`, `build.rs`, `permissions/core.toml`.

**Interfaces:**
- Consumes: Task 2-3.
- Produces: `Action::Import { source: String, pclient: bool, profile_version: Option<String>, packs: bool }`; `Event::Imported(Result<import::Summary, String>)`; `Snapshot.import_result: Option<import::Summary>` (son içe aktarmanın sonucu; yeni içe aktarma başlarken `None`); komutlar `import_scan(path: Option<String>) -> Option<Scan>` (None: varsayılan kaynak yok), `import_start(source, pclient, profile_version, packs) -> Reply`.

- [ ] Testler (`app.rs`): `import_refused_while_game_running`, `import_creates_profile_and_reports_summary` (geçici kök + geçici kaynak, `profile_version` sürüm listesindeyken profil eklenir, `Event::Imported` sonrası `import_result.worlds == 1`, `busy == false`), `import_into_pclient_discards_warm_game`.
- [ ] Uygula: `dispatch`'te doğrulama (hiç hedef yoksa hata; `running`/`busy` ise "Önce oyunu kapat" hatası; disk alanı yetmezse eksik MB ile hata); profil `profile_creation::persist` ile adı `Minecraft (içe aktarıldı)` (`ProfileKind::Custom`, vanilla); iş parçacığı `import::run`, ilerleme `Event::Status`, iptal `self.cancel`. `Imported` işlenirken `busy=false`, PClient hedefse `warm::discard()`. `import_scan` core'dan geçmez (`spawn_blocking`).
- [ ] `cargo test --locked` tamamı geçer. Commit `feat: import job in launcher core`.

### Task 5: Veri klasörü seçimi

**Files:** Create `src/location.rs`; Modify `src/migration.rs`, `src/appearance.rs` (`setup_pending: bool`), `src/commands.rs`, `src/main.rs`, `build.rs`, `permissions/core.toml`, `Cargo.toml` (`windows` özellikleri `Win32_UI_Shell`, `Win32_UI_Shell_Common`).

**Interfaces — Produces:**
- `migration::default_root() -> PathBuf`; `data_root()` işaretçiyi okur (`location::pointed(&default_root())`).
- `location::POINTER = "data-location.json"`, `pub fn pointed(default: &Path) -> Option<PathBuf>`, `pub fn target_for(picked: &Path) -> Result<PathBuf>`, `pub fn switch(current: &Path, default: &Path, target: &Path) -> Result<()>` (dosyaları kopyalar, appearance'a `setup_pending: true` yazar, işaretçiyi yazar ya da hedef varsayılansa siler), `pub fn fresh(root: &Path) -> bool` (settings'te hesap ve profil yok), `pub fn pick_folder() -> Option<PathBuf>` (IFileOpenDialog, `FOS_PICKFOLDERS`)
- Komutlar: `pick_folder() -> Option<String>`, `data_folder() -> DataFolder { path, default_path, fresh }`, `set_data_folder(path: String)` (doğrular, `switch`, `app.restart()`).

- [ ] Testler: `pointer_is_followed`, `missing_pointer_uses_default`, `target_for_uses_empty_folder_as_is`, `target_for_nests_into_non_empty_folder`, `target_for_reuses_existing_data_folder`, `target_for_rejects_system_and_minecraft_folders`, `switch_copies_language_and_marks_setup_pending`, `switch_to_default_removes_pointer`, `migration_skipped_for_pointed_root` (`ensure_for_root` işaretçili kökte eski klasöre bakmaz), `appearance_accepts_setup_pending`.
- [ ] Uygula; testler geçer; commit `feat: choose launcher data folder on first run`.

### Task 6: PClient ayar birleştirme (Java)

**Files:** Create `pclient/core/src/main/java/com/patron/pclient/config/ImportedOptions.java`, test `pclient/core/src/test/java/com/patron/pclient/config/ImportedOptionsTest.java`; Modify iki `PClientPreLaunch.java`; yeniden derlenen jar'lar `patronlauncher-tauri/src-tauri/resources/pclient/{,1.21.11/}PClient.jar`.

**Interfaces — Produces:** `public static boolean merge(Path gameDir)` (dosya yoksa false; birleştirip içe aktarma dosyasını siler).

- [ ] Testler: `mergesIntoExistingOptions` (aynı anahtar değişir, yenisi eklenir, `version` korunur, diğer satırlar aynı sırada), `createsOptionsWithVersionWhenMissing`, `noImportFileDoesNothing`, `importFileIsDeletedAfterMerge`.
- [ ] Uygula; ön yüklemede `markFreshOptions` satırından **sonra** çağır. Çekirdek testleri + iki katman derlenir; jar'lar kopyalanır. Commit `feat: PClient merges imported settings on launch` ve `build: bundled PClient jars with imported settings`.

### Task 7: Arayüz

**Files:** Create `src/components/SetupWizard.tsx`, `src/components/ImportPanel.tsx`; Modify `src/appearance.tsx` (dil kartı yerine sihirbaz; `setup_pending` alanı normalize/defaults), `src/types/core.ts` (`import_result`, `Scan`, `DataFolder`), `src/components/SettingsPage.tsx` (Genel'de "Başka launcher'dan içe aktar" satırı, modal), stil dosyası, i18n.

- [ ] Sihirbaz: adım çubuğu (1-3), Dil (mevcut `LanguageGrid`), Klasör (yalnız `fresh`; varsayılan kartı + "Başka klasör seç" → `pick_folder` → seçilen yol gösterilir → Devam `set_data_folder`), İçe aktar (`ImportPanel`). Bitir/Atla → `setup_pending:false`.
- [ ] `ImportPanel`: `import_scan()` sonucu kartı; "Başka klasör seç" → `pick_folder` → `import_scan(path)`; "Kopyala"/"Aktarma" seçimi; hedef kutuları (PClient; Yeni profil · `resolve` edilmiş sürüm); paket kutusu (boyutla); gereken/boş alan; Başlat → `import_start`; çalışırken `status` ve İptal (`cancel`); `import_result` gelince özet.
- [ ] `npm run build` temiz; `node scripts/i18n.mjs --write` + 9 dil; `node scripts/i18n.mjs` temiz. Commit `feat: first-run setup wizard and import panel`.

### Task 8: Bitiş

- [ ] `./build.ps1` başarılı.
- [ ] Gerçek kaynakla kuru deneme: `#[ignore]` bir test ile `import::scan(%APPDATA%\.minecraft)` çıktısı kontrol; geçici hedefe tam içe aktarma, kaynak değişmedi.
- [ ] Son inceleme (tüm dal farkı), bulguların düzeltilmesi, rapor.
