# PClient Mods tab and quick restart — design

Date: 2026-11-29 · Branch: `feat/pclient-multi-version` · Status: approved in conversation (option B)

## Intent

The player can find and install Fabric mods from inside the game (PClient's Modrinth screen) without going
back to the launcher, and never has to restart the game by hand: they choose to restart now — and land back
in the same world or server automatically — or keep playing and restart later.

## Why not real live loading

Hotwire (the inspiration) is "Modified PolyForm Strict": Minecraft clients may not use, ship, copy, study or
call its API without written permission. Rebuilding its technique ourselves (class redefinition + Mixin
re-application) is months of work, still beta-quality in Hotwire, and cannot touch Sodium/Lithium/Fabric API.
The user chose option B: install in game + one-click quick restart. Partial live loading of mixin-free mods
is out of scope on purpose (rare, risky, half-working mods hurt trust).

## Goals

1. A **Mods** tab next to Resource packs / Shaders / Installed in `PClientModrinthScreen`, listing Fabric mods
   for the running Minecraft version only.
2. Installing a mod also installs its required dependencies; the launcher's existing resolver does the work.
3. Before a file is kept, its `fabric.mod.json` must accept the running Minecraft, Fabric Loader and Java
   versions; otherwise the install is refused with a plain message (prevents most "Incompatible mods found").
4. After an install / removal / toggle, a toast: "N değişiklik yeniden başlatınca geçerli olacak" with
   **[Şimdi yeniden başlat]** and **[Sonra]**. "Sonra" keeps the game running; a "pending changes" badge stays
   on the PClient menu button and the Mods tab until restart.
5. **Quick restart**: world saved, game closes, launcher relaunches PClient with the same account and
   version, and the player is put back into the same singleplayer world or multiplayer server.
6. **Duplicates of PClient features** (e.g. Zoomify vs. PClient Zoom): shown with a "PClient'ta zaten var"
   badge naming the module; install button replaced by "Modülü aç". "Yine de kur" is available in the detail
   view behind a confirmation (the player may prefer the original mod).
7. Performance-pack mods (Sodium, Lithium, FerriteCore, ImmediatelyFast, Krypton, BadOptimizations, Iris) show
   as "Performans paketiyle kurulu" and cannot be installed twice.
8. Installed mods appear under **Installed** with remove and enable/disable.

## Non-goals

- Loading or unloading mod code without a restart.
- Forge/NeoForge/Quilt mods in PClient; CurseForge as a source.
- Mods in the launcher's normal profiles (unchanged).

## Constraints

- PClient's game folder `pclient/game` is shared by every Minecraft version. User mods are therefore stored
  **per version** in `pclient/mods/<minecraft>/` (launcher data root) and synced into `pclient/game/mods`
  at launch, the same way the performance pack is synced; mods of other versions are removed from
  `game/mods` on launch. Files the user dropped into `game/mods` by hand are left alone.
- Core stays Java 8 with no Minecraft imports; game-specific bits (save & quit, opening a world/server)
  go through `Game` in each adapter.
- Game-launch code in the launcher is not modified; the restart reuses the existing launch command and its
  existing join-server arguments.
- Live release (`v1.1.0`, `release/1.1.0-live`) untouched. No Co-Authored-By. `./build.ps1` at the end.

## Approaches considered

- **A. Own live-loading engine** — rejected: months, fragile across 13+ versions, licence risk if it resembles Hotwire.
- **B. Install in game + quick restart** — chosen by the user.
- **C. Ask Hotwire's author for permission** — optional in parallel; covers 1.21.1+ only. Not part of this work.

## Design

### Launcher (Rust)

- New module `pclient_mods.rs`:
  - `store(root, mc) -> PathBuf` = `root/pclient/mods/<mc>`; uses the existing `mods::Manifest` format so
    `mods::install_with` / `list` / `remove` / `toggle` work unchanged on that directory.
  - `install(root, mc, project, version?)` → resolves with `mods::resolve` for Fabric + `mc`, downloads into
    the store, then runs `check(jar, mc, loader, java)` on every new file; on failure removes the new files and
    returns a reason (`minecraft`, `loader`, `java`, `conflict:<modid>`, `duplicate:<modid>`).
  - `sync(root, profile)` called from `pclient::prepare` after `sync_performance`: copies enabled store jars
    into `game/mods` with a `PatronMod-` prefix, deletes `PatronMod-*` files not in the store for this version.
- Bridge endpoints (token-protected, as today): `GET /v1/mods` (installed list + pending count),
  `POST /v1/mods/install {project, version?, force?}`, `POST /v1/mods/remove {id}`, `POST /v1/mods/toggle {id, enabled}`,
  `POST /v1/restart {world?|server?}`.
- `/v1/restart`: stores the resume target in `pclient/game/pclient/resume.json`, waits for the running game
  process to exit (max 60 s), then calls the same launch path the PClient Play button uses. If the launch
  fails, the launcher window is shown with the error.

### PClient (core + adapters)

- `Modrinth.Kind.MOD`; search uses `project_type:mod` and facets `categories:fabric` + `versions:<mc>`.
- `PClientModrinthScreen`: `Tab.MOD`, sections from Modrinth mod categories, detail view and install via
  the bridge (not a direct download).
- `ModDuplicates` (core): Modrinth project slug → PClient module id, e.g. `zoomify`, `ok-zoomer`,
  `logical-zoom` → zoom; keystrokes-type mods → keystrokes; toggle-sprint-type → toggle sprint;
  fullbright-type → fullbright. AppleSkin is *not* a duplicate. Final list is the builder's, from `modules/`.
- `PendingChanges` (core): count + toast + badge; cleared on the next game start.
- Quick restart: `Game.saveAndQuit()` then the bridge call; on the next start, if `resume.json` exists,
  PClient opens the world (`Game.openWorld(name)`) or joins the server (`Game.joinServer(address)`) from the
  title screen, then deletes the file. Works on every version (no launcher quick-play dependency).
- If the bridge is unreachable (launcher closed), "Şimdi yeniden başlat" becomes "Oyunu kapat" with a note
  that changes apply on next start.

## Review focus

1. A mod whose dependency is incompatible: nothing from that install stays on disk.
2. Switching PClient from 26.3 to 1.21.11 and back: each version only sees its own mods.
3. Restart pressed on a server or world: player returns there; on the title screen: returns to the title screen.
4. Launcher closed while playing: no hang, clear message.
5. A hand-dropped jar in `game/mods` is never deleted by sync.

## Left to the builder

Exact UI layout of the Mods tab (follow the existing Resource/Shader tabs), category list, copy wording
in 10 languages, duplicate slug list.
