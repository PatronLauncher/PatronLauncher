#![cfg_attr(not(debug_assertions), windows_subsystem = "windows")]
#[cfg(all(not(debug_assertions), not(feature = "custom-protocol")))]
compile_error!(
    "Release builds must embed the frontend: enable custom-protocol or use npm run desktop:build."
);
#[cfg(test)]
mod acl_tests;
mod appearance;
mod auth;
mod background;
mod catalog;
mod chat_media;
mod cli;
mod commands;
mod content;
mod crash;
mod core;
mod curseforge;
mod media;
mod discord;
mod fabric;
mod forge;
mod import;
mod loaders;
mod location;
mod optifine;
mod game;
mod migration;
mod mod_images;
mod model;
mod modrinth;
mod modpack;
mod mods;
mod nbt;
mod net;
mod news;
mod pclient;
mod pclient_bridge;
mod pclient_mods;
mod patron_account;
mod social;
mod skins;
mod performance;
mod profile_appearance;
mod profile_creation;
mod profile_management;
mod profiles;
mod repair;
mod runtime;
mod servers;
mod storage;
mod store;
mod stuck;
mod toast;
mod uninstall;
mod verified;
mod warm;
use tauri::{Emitter, Manager};
/// Sistem tepsisi simgesi (bir kez oluşturulur): tıklayınca pencere açılır, menüden tamamen kapatılır.
/// Ana pencereyi görünür yapıp öne getirir (tepsi tıklaması ya da ikinci kez açma denemesi).
fn show_main<R: tauri::Runtime>(app: &tauri::AppHandle<R>) {
    if let Some(window) = app.get_webview_window("main") {
        let _ = window.unminimize();
        let _ = window.show();
        let _ = window.set_focus();
    }
}
fn tray_menu<R: tauri::Runtime, M: Manager<R>>(app: &M, text: &background::TrayText) -> tauri::Result<tauri::menu::Menu<R>> {
    use tauri::menu::{Menu, MenuItem};
    let open = MenuItem::with_id(app, "open", text.open, true, None::<&str>)?;
    let quit = MenuItem::with_id(app, "quit", text.quit, true, None::<&str>)?;
    Menu::with_items(app, &[&open, &quit])
}
/// Launcher'ın dili değişti: açık tepsi simgesinin menüsü ve ipucu yeni dile geçer.
pub(crate) fn tray_language(app: &tauri::AppHandle, language: Option<&str>) {
    let Some(tray) = app.tray_by_id("main") else { return };
    let text = background::tray_text(language);
    if let Ok(menu) = tray_menu(app, &text) {
        let _ = tray.set_menu(Some(menu));
    }
    let _ = tray.set_tooltip(Some(text.running));
}
fn tray<R: tauri::Runtime, M: Manager<R>>(app: &M) -> tauri::Result<()> {
    use tauri::tray::{MouseButton, MouseButtonState, TrayIconBuilder, TrayIconEvent};
    if app.app_handle().tray_by_id("main").is_some() {
        return Ok(());
    }
    let text = background::tray_text(appearance::Preferences::load(&model::data_root()).language.as_deref());
    let menu = tray_menu(app, &text)?;
    let show = |app: &tauri::AppHandle<R>| show_main(app);
    let mut builder = TrayIconBuilder::with_id("main")
        .tooltip(text.running)
        .menu(&menu)
        .show_menu_on_left_click(false)
        .on_menu_event(move |app, event| match event.id.as_ref() {
            "open" => show(app),
            "quit" => app.exit(0),
            _ => {}
        })
        .on_tray_icon_event(move |tray, event| {
            if let TrayIconEvent::Click { button: MouseButton::Left, button_state: MouseButtonState::Up, .. } = event {
                show(tray.app_handle());
            }
        });
    if let Some(icon) = app.app_handle().default_window_icon() {
        builder = builder.icon(icon.clone());
    }
    builder.build(app)?;
    Ok(())
}
fn main() {
    // Windows kaldırıcısı: yalnızca geri bildirim penceresi (oyun çekirdeği, köprü, hesap başlatılmaz).
    let uninstall_mode = std::env::args().nth(1).as_deref() == Some(uninstall::FEEDBACK_ARG);
    // Yeni sürüm kurulurken eski sürüm kaldırılıyor: bu bir ayrılma değil, pencere gösterilmez.
    if uninstall_mode && uninstall::opened_by_setup() {
        return;
    }
    match if uninstall_mode { Ok(false) } else { cli::run(&std::env::args().skip(1).collect::<Vec<_>>()) } {
        Ok(true) => return,
        Ok(false) => {}
        Err(error) => {
            eprintln!("{error:#}");
            std::process::exit(1);
        }
    }
    let mut builder = tauri::Builder::default();
    if !uninstall_mode {
        // Tek kopya: launcher zaten açıksa (başka bir sürümün exe'si bile olsa) ikinci açılış yeni süreç başlatmaz,
        // açık olan pencere öne gelir. Aynı veri klasörünü iki sürecin birden yazması ve iki hazır oyun engellenir.
        builder = builder.plugin(tauri_plugin_single_instance::init(|app, args, _cwd| {
            if !args.iter().any(|a| a == background::ARG) {
                show_main(app);
            }
        }));
    }
    builder
        .plugin(tauri_plugin_updater::Builder::new().build())
        .setup(move |app| {
            if uninstall_mode {
                app.manage(uninstall::Mode);
                tauri::WebviewWindowBuilder::new(app, "main", tauri::WebviewUrl::App("index.html?uninstall=1".into()))
                    .title("PatronLauncher")
                    .inner_size(580.0, 780.0)
                    .resizable(false)
                    .center()
                    .on_navigation(core::security::approved_navigation)
                    .on_new_window(|_, _| tauri::webview::NewWindowResponse::Deny)
                    .build()?;
                return Ok(());
            }
            let handle = app.handle().clone();
            let root = model::data_root();
            // Windows başlangıç kaydı seçimle eşitlenir (yalnızca kurulu launcher).
            let autostart_root = root.clone();
            std::thread::spawn(move || background::sync_autostart(&autostart_root));
            let prefs = appearance::Preferences::load(&model::data_root());
            discord::set_language(&prefs.discord_language);
            // Rich Presence açılıştaki arayüze göre PatronLauncher ya da PClient uygulamasıyla başlar.
            discord::set_pclient_mode(prefs.launch_ui() == "pclient");
            app.manage(performance::PlanStore::default());
            app.manage(mods::Plans::default());
            app.manage(modpack::Store::default());
            app.manage(servers::Store::default());
            app.manage(core::CoreService::start(
                model::data_root(),
                move |notice| match notice {
                    core::types::Notification::Event(event) => {
                        let _ = handle.emit_to("main", "patronlauncher://core-event", event);
                    }
                    core::types::Notification::State(state) => {
                        let _ = handle.emit_to("main", "patronlauncher://state", state);
                    }
                },
            ));
            pclient_bridge::start(app.handle().clone(), &model::data_root());
            patron_account::start(app.handle().clone(), &model::data_root());
            social::start(app.handle().clone());
            // Windows açılışında arka planda başlatıldıysa pencere gizli açılır (hazır oyun hazırlanır).
            let hidden = std::env::args().any(|a| a == background::ARG);
            tauri::WebviewWindowBuilder::from_config(app, &app.config().app.windows[0])?
                .visible(!hidden)
                .on_navigation(core::security::approved_navigation)
                .on_new_window(|_, _| tauri::webview::NewWindowResponse::Deny)
                .build()?;
            if hidden || background::enabled(&root) {
                tray(app)?;
            }
            Ok(())
        })
        .on_window_event(|window, event| {
            // Arka planda çalışma açıksa kapatınca pencere gizlenir, launcher tepside kalır.
            if let tauri::WindowEvent::CloseRequested { api, .. } = event
                && window.label() == "main"
                && !std::env::args().any(|a| a == uninstall::FEEDBACK_ARG)
                && background::enabled(&model::data_root())
            {
                api.prevent_close();
                let _ = window.hide();
                let _ = tray(window.app_handle());
                // Lunar Client gibi: kapatınca sağ altta "arka planda çalışıyor" bildirimi.
                let text = background::tray_text(appearance::Preferences::load(&model::data_root()).language.as_deref());
                toast::background_notice(text.running, text.hint);
            }
        })
        .invoke_handler(tauri::generate_handler![
            commands::get_state,
            commands::read_appearance,
            commands::save_appearance,
            commands::mods_search,
            commands::mods_fetch_image,
            commands::mods_project,
            commands::mods_versions,
            commands::mods_plan,
            commands::mods_install,
            commands::mods_list,
            commands::mods_removal_plan,
            commands::mods_remove,
            commands::mods_set_enabled,
            commands::mods_check_updates,
            commands::mods_create_fabric_profile,
            commands::list_versions,
            commands::list_loader_versions,
            commands::set_profile_loader,
            commands::preview_performance_pack,
            commands::create_configured_profile,
            commands::list_version_catalog,
            commands::list_profiles,
            commands::create_profile,
            commands::repair,
            commands::background_state,
            commands::quit_app,
            commands::repair_hint_dismiss,
            commands::uninstall_info,
            commands::uninstall_finish,
            commands::open_uninstaller,
            commands::crash_fix,
            commands::crash_dismiss,
            commands::import_scan,
            commands::import_start,
            commands::pick_folder,
            commands::data_folder,
            commands::set_data_folder,
            commands::create_wizard_profile,
            commands::rename_profile,
            commands::copy_profile,
            commands::install_profile,
            commands::install_version,
            commands::list_installed_versions,
            commands::is_installed,
            commands::remove_version,
            commands::launch_quick,
            commands::select_quick,
            commands::profile_statuses,
            commands::profile_action,
            commands::remove_profile,
            commands::select_profile,
            commands::select_version,
            commands::list_accounts,
            commands::add_local_account,
            commands::microsoft_login,
            commands::remove_account,
            commands::set_account_hidden,
            commands::move_account,
            commands::sort_accounts,
            commands::select_account,
            commands::read_settings,
            commands::save_settings,
            commands::get_news,
            commands::check_java,
            commands::install_java,
            commands::launch_game,
            commands::pclient_play,
            commands::pclient_install,
            commands::pclient_versions,
            commands::pclient_performance,
            commands::pclient_remove,
            commands::pclient_performance_notice,
            commands::pclient_performance_hide,
            commands::pclient_select_version,
            commands::player_skin,
            commands::cancel_operation,
            commands::backup_profile,
            commands::restore_profile,
            commands::recover_profiles,
            commands::open_folder,
            commands::open_external,
            commands::storage_usage,
            commands::system_memory,
            commands::servers_list,
            commands::server_ping,
            commands::join_server,
            commands::join_friend,
            commands::server_open_link,
            commands::servers_votes,
            commands::server_vote,
            commands::server_rate,
            commands::server_favorite,
            commands::content_versions,
            commands::content_worlds,
            commands::content_installed,
            commands::content_install,
            commands::content_library,
            commands::content_remove,
            commands::mods_projects,
            commands::curseforge_key_status,
            commands::update_check,
            commands::update_install,
            commands::media_now_playing,
            commands::media_control,
            commands::media_cover,
            commands::curseforge_set_key,
            commands::curseforge_clear_key,
            commands::curseforge_search,
            commands::curseforge_categories,
            commands::curseforge_project,
            commands::curseforge_files,
            commands::curseforge_plan,
            commands::curseforge_install,
            commands::modpack_inspect,
            commands::modpack_check,
            commands::modpack_install,
            commands::curseforge_content_install,
            commands::patron_account_status,
            commands::patron_account_login,
            commands::patron_account_cancel,
            commands::patron_account_reopen,
            commands::patron_account_logout,
            commands::patron_account_profile,
            commands::patron_open_player,
            commands::patron_account_language,
            commands::patron_open_help,
            commands::social_api,
            commands::social_status
        ])
        .run(tauri::generate_context!())
        .expect("PatronLauncher başlatılamadı");
}
