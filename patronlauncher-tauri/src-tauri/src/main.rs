#![cfg_attr(not(debug_assertions), windows_subsystem = "windows")]
#[cfg(all(not(debug_assertions), not(feature = "custom-protocol")))]
compile_error!(
    "Release builds must embed the frontend: enable custom-protocol or use npm run desktop:build."
);
#[cfg(test)]
mod acl_tests;
mod appearance;
mod auth;
mod catalog;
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
mod uninstall;
mod verified;
mod warm;
use tauri::{Emitter, Manager};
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
    tauri::Builder::default()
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
            let prefs = appearance::Preferences::load(&model::data_root());
            discord::set_language(&prefs.discord_language);
            // Rich Presence açılıştaki arayüze göre PatronLauncher ya da PClient uygulamasıyla başlar.
            discord::set_pclient_mode(prefs.launch_ui() == "pclient");
            app.manage(performance::PlanStore::default());
            app.manage(mods::Plans::default());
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
            tauri::WebviewWindowBuilder::from_config(app, &app.config().app.windows[0])?
                .on_navigation(core::security::approved_navigation)
                .on_new_window(|_, _| tauri::webview::NewWindowResponse::Deny)
                .build()?;
            Ok(())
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
