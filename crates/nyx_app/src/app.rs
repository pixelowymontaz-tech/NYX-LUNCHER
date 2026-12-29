//! Stan aplikacji, zadania w tle i szkielet okna (górny pasek + strony).

use crate::skin::{self, ModelView, SkinTex};
use crate::i18n::t;
use crate::theme;
use eframe::egui::{self, pos2, vec2, Align2, Color32, Frame, Margin, Rect, RichText, Sense};
use nyx_auth::msa::{self, DeviceCode};
use nyx_auth::{Account, AccountKind, AccountStore};
use nyx_core::import::ExternalProfile;
use nyx_core::instance::{self, Instance, Loader, ModFile};
use nyx_core::launch::LaunchAuth;
use nyx_core::manifest::VersionEntry;
use nyx_core::modrinth::Hit;
use nyx_core::paths::Paths;
use nyx_core::settings::{run_shell, Settings, WhilePlaying};
use nyx_core::{fabric, install, launch, manifest, net, Event, Sink};
use reqwest::blocking::Client;
use std::collections::{HashMap, VecDeque};
use std::path::PathBuf;
use std::process::Child;
use std::sync::atomic::{AtomicBool, Ordering};
use std::sync::{Arc, Mutex, MutexGuard};
use std::time::{Duration, Instant};

const MAX_LOG_LINES: usize = 8000;

#[derive(Clone, PartialEq, Eq)]
pub enum View {
    Home,
    Versions,
    Instance(String),
    Browse,
    Wardrobe,
    Settings(SettingsPage),
    Console,
}

#[derive(Clone, Copy, PartialEq, Eq)]
pub enum SettingsPage {
    Appearance,
    Nyx,
    Minecraft,
    Java,
    Launcher,
    Accounts,
    About,
}

pub struct CopyDialog {
    pub inst: Instance,
    pub name: String,
    pub worlds: bool,
    /// Rozmiar bez światów i samych światów – liczony w tle.
    pub size: Arc<Mutex<Option<(u64, u64)>>>,
}

#[derive(Clone)]
pub enum LoginState {
    Idle,
    Requesting,
    Waiting(DeviceCode),
    Working(String),
    Error(String),
    /// Logowanie przez przeglądarkę: czekamy na wklejony adres.
    Browser,
}

pub struct Task {
    pub title: String,
    pub stage: String,
    pub done: usize,
    pub total: usize,
    pub instance: Option<String>,
}

pub struct Toast {
    pub text: String,
    pub error: bool,
    pub at: Instant,
}

/// Surowe bajty skina pobrane w tle (tekstury tworzy wątek UI).
pub struct SkinBytes {
    pub account: String,
    pub skin: Option<Vec<u8>>,
    pub slim: bool,
    pub cape: Option<Vec<u8>>,
}

/// Stan autoaktualizacji launchera.
#[derive(Default, Clone, PartialEq)]
pub enum UpdateState {
    #[default]
    None,
    Downloading(String, f32),
    Ready(String),
    Failed(String),
}

/// Stan dzielony z wątkami w tle.
#[derive(Default)]
pub struct Shared {
    pub logs: VecDeque<String>,
    pub task: Option<Task>,
    pub child: Option<Child>,
    /// Drugi Minecraft (konto offline) uruchomiony obok pierwszego.
    pub second: Option<Child>,
    pub second_starting: bool,
    /// Autoaktualizacja z GitHuba.
    pub update: UpdateState,
    pub game_started: Option<(Instant, String)>,
    pub login: Option<LoginState>,
    pub new_account: Option<Account>,
    pub versions: Option<Vec<VersionEntry>>,
    pub fabric_loaders: Vec<String>,
    pub mod_hits: Vec<Hit>,
    pub mod_busy: bool,
    pub toasts: Vec<Toast>,
    pub reload: bool,
    pub skins: Vec<SkinBytes>,
    pub open_console: bool,
    pub close_app: bool,
    pub select: Option<String>,
    pub catalog: Option<HashMap<String, nyx_core::modrinth::ProjectInfo>>,
}

impl Shared {
    pub fn log(&mut self, line: impl Into<String>) {
        if self.logs.len() >= MAX_LOG_LINES {
            self.logs.pop_front();
        }
        self.logs.push_back(line.into());
    }

    pub fn notify(&mut self, msg: impl Into<String>, error: bool) {
        let text = msg.into();
        self.log(format!("[Nyx] {text}"));
        self.toasts.push(Toast { text, error, at: Instant::now() });
    }

    pub fn busy(&self) -> bool {
        self.task.is_some() || self.child.is_some()
    }

    pub fn login_state(&self) -> LoginState {
        self.login.clone().unwrap_or(LoginState::Idle)
    }
}

pub enum SkinSlot {
    Loading,
    Ready(SkinTex),
    Missing,
}

pub struct NyxApp {
    pub paths: Paths,
    pub client: Client,
    pub settings: Settings,
    pub accounts: AccountStore,
    pub instances: Vec<Instance>,
    pub view: View,
    pub view_since: Instant,
    pub shared: Arc<Mutex<Shared>>,
    pub ctx: egui::Context,
    pub login_cancel: Arc<AtomicBool>,

    pub skins: HashMap<String, SkinSlot>,
    pub default_skin: SkinTex,
    pub home_model: ModelView,
    pub wardrobe_model: ModelView,
    pub onboard_model: ModelView,
    pub system_ram_mb: u32,

    // formularze
    pub new_name: String,
    pub new_version: String,
    pub show_snapshots: bool,
    pub new_fabric: bool,
    pub new_fabric_version: String,
    pub show_new_instance: bool,
    /// Otwarte okienko kopiowania instancji.
    pub copy: Option<CopyDialog>,
    pub version_filter: String,
    pub offline_name: String,
    pub mod_query: String,
    pub mods_instance: Option<String>,
    pub installed_mods: Vec<ModFile>,
    pub mods_for: Option<String>,
    pub installed_packs: Vec<nyx_core::packs::Pack>,
    pub packs_for: Option<String>,
    /// Przeglądarka: false = mody, true = paczki zasobów
    pub browse_packs: bool,
    pub confirm_delete: Option<String>,
    pub console_filter: String,
    pub java_test: Option<String>,
    pub onboard_step: u8,
    pub onb_version: String,
    pub onb_fabric: bool,
    pub skin_slim_choice: bool,
    pub rename: String,
    pub instance_tab: u8,
    pub onb_mode: u8,
    pub onb_profile: Option<usize>,
    pub ext_profiles: Option<Vec<ExternalProfile>>,
    pub import_worlds: bool,
    pub show_import: bool,
    pub new_mc_version: String,
    pub onb_tab: usize,
    pub catalog_requested: bool,
    pub started: Instant,
    pub splash_done: bool,
    /// Otwarte okno „Co nowego”: pokazuje wersje nowsze niż ta.
    pub news: Option<String>,
    /// Ekran instalatora / deinstalatora (Windows).
    pub setup: Option<crate::installer::Setup>,
    /// Import ustawień MC z innych launcherów.
    pub opt_sources: Option<Vec<nyx_core::options_import::Source>>,
    pub opt_pick: usize,
    pub opt_what: [bool; 3],
        /// Proces okienka logowania Microsoft (`--msa-login`).
    pub login_child: Arc<Mutex<Option<std::process::Child>>>,
}

impl NyxApp {
    pub fn new(cc: &eframe::CreationContext) -> Self {
        egui_extras::install_image_loaders(&cc.egui_ctx);
        let paths = Paths::new();
        let settings = Settings::load(&paths);
        theme::apply(&cc.egui_ctx, &settings.theme, settings.accent);
        crate::i18n::set_language(&settings.language);
        if settings.start_maximized {
            cc.egui_ctx.send_viewport_cmd(egui::ViewportCommand::Maximized(true));
        }

        let system_ram_mb = {
            let mut sys = sysinfo::System::new();
            sys.refresh_memory();
            (sys.total_memory() / 1024 / 1024) as u32
        };
        let default_skin = SkinTex { skin: skin::default_skin(&cc.egui_ctx), slim: false, cape: None };

        let app = Self {
            client: net::client(),
            accounts: AccountStore::load(&paths.accounts_file()),
            instances: instance::list(&paths),
            settings,
            paths,
            view: View::Home,
            view_since: Instant::now(),
            shared: Arc::new(Mutex::new(Shared::default())),
            ctx: cc.egui_ctx.clone(),
            login_cancel: Arc::new(AtomicBool::new(false)),
            skins: HashMap::new(),
            default_skin,
            home_model: ModelView { draggable: true, ..Default::default() },
            wardrobe_model: ModelView { yaw: 0.5, ..Default::default() },
            onboard_model: ModelView { draggable: false, yaw: 0.35, ..Default::default() },
            system_ram_mb,
            new_name: String::new(),
            new_version: String::new(),
            show_snapshots: false,
            new_fabric: true,
            new_fabric_version: String::new(),
            show_new_instance: false,
            copy: None,
            version_filter: String::new(),
            offline_name: String::new(),
            mod_query: String::new(),
            mods_instance: None,
            installed_mods: Vec::new(),
            mods_for: None,
            installed_packs: Vec::new(),
            packs_for: None,
            browse_packs: false,
            confirm_delete: None,
            console_filter: String::new(),
            java_test: None,
            onboard_step: 0,
            onb_version: String::new(),
            onb_fabric: true,
            skin_slim_choice: false,
            rename: String::new(),
            instance_tab: 0,
            onb_mode: 0,
            onb_profile: None,
            ext_profiles: None,
            import_worlds: false,
            show_import: false,
            new_mc_version: String::new(),
            onb_tab: 0,
            catalog_requested: false,
            started: Instant::now(),
            splash_done: false,
            news: None,
            setup: crate::installer::startup(),
            opt_sources: None,
            opt_pick: 0,
            opt_what: [true, true, false],
            login_child: Arc::new(Mutex::new(None)),
        };
        let mut app = app;
        // Tylko do testów: NYX_VIEW=onboarding:3 | home | versions | instance | browse | wardrobe | settings:N | console
        if let Ok(tab) = std::env::var("NYX_TAB") {
            app.browse_packs = tab == "packs";
            app.instance_tab = tab.parse().unwrap_or(0);
        }
        if let Ok(v) = std::env::var("NYX_VIEW") {
            let (name, arg) = v.split_once(':').unwrap_or((v.as_str(), "0"));
            let n: u8 = arg.parse().unwrap_or(0);
            match name {
                "onboarding" => {
                    app.settings.onboarded = false;
                    app.onboard_step = n;
                }
                other => {
                    app.settings.onboarded = true;
                    app.view = match other {
                        "versions" => View::Versions,
                        "browse" => View::Browse,
                        "wardrobe" => View::Wardrobe,
                        "console" => View::Console,
                        "instance" => match app.settings.selected_instance.clone() {
                            Some(id) => View::Instance(id),
                            None => View::Versions,
                        },
                        "settings" => View::Settings(
                            [SettingsPage::Appearance, SettingsPage::Nyx, SettingsPage::Minecraft, SettingsPage::Java, SettingsPage::Launcher, SettingsPage::Accounts, SettingsPage::About]
                                [n as usize % 7],
                        ),
                        _ => View::Home,
                    };
                }
            }
            if let Ok(theme) = std::env::var("NYX_THEME") {
                app.settings.theme = theme;
                theme::apply(&app.ctx, &app.settings.theme, app.settings.accent);
            }
            if let Ok(lang) = std::env::var("NYX_LANG") {
                crate::i18n::set_language(&lang);
            }
        }
        app.init_news();
        app.load_metadata();
        app.check_update();
        app
    }

    /// Sprawdź GitHub Releases i (jeśli jest nowsza wersja) pobierz ją w tle.
    fn check_update(&self) {
        nyx_core::update::cleanup();
        if std::env::var("NYX_NO_UPDATE").is_ok() {
            return;
        }
        let (client, shared, ctx) = (self.client.clone(), self.shared.clone(), self.ctx.clone());
        std::thread::spawn(move || {
            let rel = match nyx_core::update::check(&client) {
                Ok(Some(r)) => r,
                Ok(None) => return,
                Err(e) => {
                    shared.lock().unwrap().logs.push_back(format!("[Nyx] Aktualizacja: {e:#}"));
                    return;
                }
            };
            let v = rel.version.clone();
            shared.lock().unwrap().update = UpdateState::Downloading(v.clone(), 0.0);
            ctx.request_repaint();
            let res = nyx_core::update::install(&client, &rel, |f| {
                shared.lock().unwrap().update = UpdateState::Downloading(v.clone(), f);
                ctx.request_repaint_after(Duration::from_millis(100));
            });
            shared.lock().unwrap().update = match res {
                Ok(()) => UpdateState::Ready(v),
                Err(e) => UpdateState::Failed(format!("{e:#}")),
            };
            ctx.request_repaint();
        });
    }

    /// Pasek aktualizacji (lewy dolny róg).
    fn update_banner(&mut self, ctx: &egui::Context) {
        let (state, running) = {
            let s = self.shared();
            (s.update.clone(), s.child.is_some() || s.second.is_some())
        };
        if matches!(state, UpdateState::None) {
            return;
        }
        let mut restart = false;
        let mut close = false;
        egui::Area::new(egui::Id::new("nyx_update"))
            .anchor(Align2::LEFT_BOTTOM, vec2(18.0, -18.0))
            .order(egui::Order::Foreground)
            .show(ctx, |ui| {
                theme::card_frame().fill(island_fill()).corner_radius(theme::r(22)).show(ui, |ui| {
                    ui.set_width(300.0);
                    match &state {
                        UpdateState::Downloading(v, f) => {
                            ui.horizontal(|ui| {
                                ui.add(egui::Spinner::new().color(theme::accent()));
                                ui.label(RichText::new(format!("{} {v}", t("Pobieranie aktualizacji"))).font(theme::semibold(13.5)));
                            });
                            theme::progress(ui, Some(*f), 300.0, ctx.input(|i| i.time));
                        }
                        UpdateState::Ready(v) => {
                            ui.label(RichText::new(format!("✔ {} {v}", t("Aktualizacja gotowa:"))).font(theme::semibold(13.5)).color(theme::OK));
                            ui.label(RichText::new(t("Nowa wersja włączy się po ponownym uruchomieniu.")).size(12.0).color(theme::muted()));
                            ui.add_space(4.0);
                            ui.horizontal(|ui| {
                                if running {
                                    ui.label(RichText::new(t("Zamknij grę, żeby zrestartować.")).size(12.0).color(theme::dim()));
                                } else if ui.button(t("Uruchom ponownie")).clicked() {
                                    restart = true;
                                }
                                if ui.button(t("Później")).clicked() {
                                    close = true;
                                }
                            });
                        }
                        UpdateState::Failed(e) => {
                            ui.label(RichText::new(t("Nie udało się zaktualizować")).font(theme::semibold(13.5)).color(theme::DANGER));
                            ui.label(RichText::new(e).size(11.5).color(theme::muted()));
                            if ui.button(t("OK")).clicked() {
                                close = true;
                            }
                        }
                        UpdateState::None => {}
                    }
                });
            });
        if close {
            self.shared().update = UpdateState::None;
        }
        if restart {
            match nyx_core::update::restart() {
                Ok(()) => ctx.send_viewport_cmd(egui::ViewportCommand::Close),
                Err(e) => self.notify(format!("{e:#}"), true),
            }
        }
    }

    pub fn shared(&self) -> MutexGuard<'_, Shared> {
        self.shared.lock().unwrap()
    }

    pub fn notify(&self, msg: impl Into<String>, error: bool) {
        self.shared().notify(msg, error);
    }

    pub fn go(&mut self, view: View) {
        if self.view != view {
            self.view = view;
            self.view_since = Instant::now();
            self.confirm_delete = None;
            self.mods_for = None;
            self.packs_for = None;
        }
    }

    /// Uruchom pracę w tle; błąd trafia do powiadomienia.
    pub fn spawn(&self, job: impl FnOnce(&Client, &Arc<Mutex<Shared>>, &egui::Context) -> anyhow::Result<()> + Send + 'static) {
        let (client, shared, ctx) = (self.client.clone(), self.shared.clone(), self.ctx.clone());
        std::thread::spawn(move || {
            if let Err(e) = job(&client, &shared, &ctx) {
                let mut s = shared.lock().unwrap();
                s.task = None;
                s.mod_busy = false;
                s.notify(format!("{e:#}"), true);
            }
            ctx.request_repaint();
        });
    }

    fn load_metadata(&self) {
        let paths = self.paths.clone();
        self.spawn(move |client, shared, _| {
            let m = manifest::fetch_manifest(client, &paths)?;
            shared.lock().unwrap().versions = Some(m.versions);
            let loaders = fabric::loader_versions(client)
                .map(|v| v.into_iter().filter(|l| l.stable).map(|l| l.version).collect())
                .unwrap_or_default();
            shared.lock().unwrap().fabric_loaders = loaders;
            Ok(())
        });
    }

    pub fn reload_instances(&mut self) {
        self.instances = instance::list(&self.paths);
        self.mods_for = None;
        self.packs_for = None;
    }

    pub fn instance(&self, id: &str) -> Option<&Instance> {
        self.instances.iter().find(|i| i.id == id)
    }

    pub fn selected_instance(&self) -> Option<&Instance> {
        let id = self.settings.selected_instance.as_deref();
        self.instances.iter().find(|i| Some(i.id.as_str()) == id).or(self.instances.first())
    }

    pub fn select_instance(&mut self, id: &str) {
        self.settings.selected_instance = Some(id.to_string());
        self.settings.save(&self.paths);
    }

    pub fn save_settings(&self) {
        self.settings.save(&self.paths);
    }

    pub fn save_accounts(&mut self) {
        if let Err(e) = self.accounts.save() {
            self.notify(format!("Nie zapisano kont: {e}"), true);
        }
    }

    pub fn installed_packs(&mut self, inst: &Instance) -> &[nyx_core::packs::Pack] {
        if self.packs_for.as_deref() != Some(inst.id.as_str()) {
            self.installed_packs = nyx_core::packs::list(inst);
            self.packs_for = Some(inst.id.clone());
        }
        &self.installed_packs
    }

    pub fn installed_mods(&mut self, inst: &Instance) -> &[ModFile] {
        if self.mods_for.as_deref() != Some(inst.id.as_str()) {
            self.installed_mods = instance::list_mods(inst);
            self.mods_for = Some(inst.id.clone());
        }
        &self.installed_mods
    }

    pub fn sink(&self) -> Sink {
        let (shared, ctx) = (self.shared.clone(), self.ctx.clone());
        Arc::new(move |event| {
            let mut s = shared.lock().unwrap();
            match event {
                Event::Stage(stage) => {
                    if let Some(t) = s.task.as_mut() {
                        t.stage = stage;
                        t.done = 0;
                        t.total = 0;
                    }
                }
                Event::Progress { done, total } => {
                    if let Some(t) = s.task.as_mut() {
                        t.done = done;
                        t.total = total;
                    }
                }
                Event::Log(line) => s.log(line),
            }
            ctx.request_repaint_after(Duration::from_millis(50));
        })
    }

    // ───────────── Skórki ─────────────

    /// Skin konta (albo domyślny, dopóki się nie wczyta).
    pub fn skin_for(&mut self, account: Option<&Account>) -> SkinTex {
        let Some(acc) = account else { return self.default_skin.clone() };
        match self.skins.get(&acc.id) {
            Some(SkinSlot::Ready(s)) => s.clone(),
            Some(_) => self.default_skin.clone(),
            None => {
                self.skins.insert(acc.id.clone(), SkinSlot::Loading);
                self.fetch_skin(acc.clone());
                self.default_skin.clone()
            }
        }
    }

    fn fetch_skin(&self, acc: Account) {
        let cache = self.paths.root.join("skins");
        self.spawn(move |client, shared, ctx| {
            let disk = cache.join(format!("{}.png", acc.id));
            let result = (|| -> anyhow::Result<SkinBytes> {
                let uuid = match acc.kind {
                    AccountKind::Microsoft => acc.id.clone(),
                    AccountKind::Offline => nyx_auth::skin::uuid_for_name(client, &acc.name)?,
                };
                let info = nyx_auth::skin::fetch_info(client, &uuid)?;
                let skin = info.skin_url.as_deref().map(|u| nyx_auth::skin::download(client, u)).transpose()?;
                let cape = info.cape_url.as_deref().and_then(|u| nyx_auth::skin::download(client, u).ok());
                if let Some(bytes) = &skin {
                    let _ = std::fs::create_dir_all(&cache);
                    let _ = std::fs::write(&disk, bytes);
                }
                Ok(SkinBytes { account: acc.id.clone(), skin, slim: info.slim, cape })
            })();
            let bytes = result.unwrap_or_else(|_| SkinBytes {
                account: acc.id.clone(),
                skin: std::fs::read(&disk).ok(),
                slim: false,
                cape: None,
            });
            shared.lock().unwrap().skins.push(bytes);
            ctx.request_repaint();
            Ok(())
        });
    }

    fn upload_skins(&mut self) {
        let pending: Vec<SkinBytes> = std::mem::take(&mut self.shared().skins);
        for b in pending {
            let slot = match b.skin.as_deref().and_then(|png| skin::skin_texture(&self.ctx, &format!("skin-{}", b.account), png)) {
                Some(tex) => SkinSlot::Ready(SkinTex {
                    skin: tex,
                    slim: b.slim,
                    cape: b.cape.as_deref().and_then(|png| skin::cape_texture(&self.ctx, &format!("cape-{}", b.account), png)),
                }),
                None => SkinSlot::Missing,
            };
            self.skins.insert(b.account, slot);
        }
    }

    pub fn upload_new_skin(&mut self, path: PathBuf, slim: bool) {
        let Some(acc) = self.accounts.selected().cloned() else { return };
        let png = match std::fs::read(&path) {
            Ok(p) => p,
            Err(e) => return self.notify(format!("Nie można odczytać pliku: {e}"), true),
        };
        if skin::skin_texture(&self.ctx, "skin-check", &png).is_none() {
            return self.notify(t("To nie jest poprawny skin (PNG 64×64 lub 64×32)"), true);
        }
        let account_id = acc.id.clone();
        let cape = match self.skins.get(&acc.id) {
            Some(SkinSlot::Ready(s)) => s.cape.clone(),
            _ => None,
        };
        // od razu pokaż lokalnie
        if let Some(tex) = skin::skin_texture(&self.ctx, &format!("skin-{account_id}"), &png) {
            self.skins.insert(account_id.clone(), SkinSlot::Ready(SkinTex { skin: tex, slim, cape }));
        }
        let _ = std::fs::create_dir_all(self.paths.root.join("skins"));
        let _ = std::fs::write(self.paths.root.join("skins").join(format!("{account_id}.png")), &png);

        if acc.kind != AccountKind::Microsoft {
            return self.notify(t("Skin ustawiony lokalnie (konto offline – inni go nie zobaczą)"), false);
        }
        self.spawn(move |client, shared, _| {
            let mut acc = acc;
            if acc.is_expired() {
                acc = msa::refresh(client, &acc)?;
                shared.lock().unwrap().new_account = Some(acc.clone());
            }
            nyx_auth::skin::upload(client, &acc.access_token, png, slim)?;
            shared.lock().unwrap().notify(t("Nowy skin ustawiony na koncie Minecraft"), false);
            Ok(())
        });
    }

    // ───────────── Import / wersje ─────────────

    pub fn external_profiles(&mut self) -> &[ExternalProfile] {
        self.ext_profiles.get_or_insert_with(nyx_core::import::find_profiles)
    }

    /// Import profilu innego launchera jako nowa instancja (w tle).
    pub fn start_import(&mut self, profile: ExternalProfile, version: String, fabric: Option<String>, worlds: bool) {
        if version.is_empty() {
            return self.notify(crate::i18n::t("Wybierz wersję Minecrafta"), true);
        }
        {
            let mut s = self.shared();
            if s.task.is_some() {
                return;
            }
            s.task = Some(Task { title: format!("Import: {}", profile.name), stage: "Start".into(), done: 0, total: 0, instance: None });
        }
        let loader = fabric.map(|version| Loader::Fabric { version }).unwrap_or(Loader::Vanilla);
        let (paths, sink) = (self.paths.clone(), self.sink());
        self.spawn(move |client, shared, _| {
            let (inst, ok, failed) = nyx_core::import::import(client, &paths, &profile, &version, loader, worlds, &sink)?;
            let mut s = shared.lock().unwrap();
            s.task = None;
            s.select = Some(inst.id.clone());
            if failed.is_empty() {
                s.notify(format!("Zaimportowano {} ({ok} modów dla {version})", inst.name), false);
            } else {
                s.notify(format!("Zaimportowano {} – {ok} modów, {} bez wersji dla {version}", inst.name, failed.len()), true);
            }
            Ok(())
        });
    }

    /// Otwórz okienko kopiowania instancji.
    pub fn ask_copy(&mut self, inst: &Instance) {
        let size = Arc::new(Mutex::new(None));
        let (slot, src, ctx) = (size.clone(), inst.clone(), self.ctx.clone());
        std::thread::spawn(move || {
            let s = instance::copy_size(&src);
            *slot.lock().unwrap() = Some(s);
            ctx.request_repaint();
        });
        self.copy = Some(CopyDialog { inst: inst.clone(), name: format!("{} – {}", inst.name, t("kopia")), worlds: true, size });
    }

    /// Kopiuj instancję w tle i wybierz gotową kopię.
    pub fn start_copy(&mut self, src: Instance, name: String, worlds: bool) {
        {
            let mut s = self.shared();
            if s.busy() {
                return;
            }
            s.task = Some(Task { title: format!("{}: {}", t("Kopiowanie"), src.name), stage: t("Kopiowanie plików").into(), done: 0, total: 0, instance: None });
        }
        let (paths, sink) = (self.paths.clone(), self.sink());
        self.spawn(move |_, shared, _| {
            let inst = instance::duplicate(&paths, &src, &name, worlds, &sink)?;
            let mut s = shared.lock().unwrap();
            s.task = None;
            s.notify(format!("{} {}", t("Skopiowano:"), inst.name), false);
            s.select = Some(inst.id);
            Ok(())
        });
    }

    /// Zmień wersję MC instancji i podmień mody na pasujące.
    pub fn change_instance_version(&mut self, inst: &Instance, version: String) {
        if version == inst.mc_version || self.shared().busy() {
            return;
        }
        let mut inst = inst.clone();
        inst.mc_version = version.clone();
        if let Loader::Fabric { .. } = inst.loader {
            if let Some(l) = self.shared().fabric_loaders.first().cloned() {
                inst.loader = Loader::Fabric { version: l };
            }
        }
        if let Err(e) = inst.save() {
            return self.notify(format!("{e:#}"), true);
        }
        self.reload_instances();
        if inst.loader.modrinth_name().is_none() {
            return self.notify(format!("Zmieniono wersję na {version}"), false);
        }
        self.shared().task = Some(Task { title: format!("{} → {version}", inst.name), stage: "Start".into(), done: 0, total: 0, instance: Some(inst.id.clone()) });
        let sink = self.sink();
        self.spawn(move |client, shared, _| {
            let (ok, failed) = nyx_core::modrinth::migrate(client, &inst, &sink)?;
            let mut s = shared.lock().unwrap();
            s.task = None;
            s.reload = true;
            if failed.is_empty() {
                s.notify(format!("Wersja {version}: zaktualizowano {ok} modów"), false);
            } else {
                s.notify(format!("Wersja {version}: {ok} modów OK, {} bez wersji (stare w mods/.nyx-old)", failed.len()), true);
            }
            Ok(())
        });
    }

    // ───────────── Gra ─────────────

    pub fn launch(&mut self, inst_id: &str) {
        let Some(mut inst) = self.instance(inst_id).cloned() else { return };
        let Some(account) = self.accounts.selected().cloned() else {
            self.notify(t("Najpierw dodaj konto"), true);
            self.go(View::Settings(SettingsPage::Accounts));
            return;
        };
        {
            let mut s = self.shared();
            if s.busy() {
                return;
            }
            s.task = Some(Task {
                title: inst.name.clone(),
                stage: "Przygotowanie".into(),
                done: 0,
                total: 0,
                instance: Some(inst.id.clone()),
            });
        }
        self.select_instance(inst_id);
        inst.last_played = Some(nyx_core::now());
        let _ = inst.save();

        let (paths, settings, sink) = (self.paths.clone(), self.settings.clone(), self.sink());
        let java_override = Some(settings.java_path.trim()).filter(|p| !p.is_empty()).map(PathBuf::from);

        self.spawn(move |client, shared, ctx| {
            let mut account = account;
            if account.is_expired() {
                sink(Event::Stage("Odświeżanie sesji Microsoft".into()));
                account = msa::refresh(client, &account)?;
                shared.lock().unwrap().new_account = Some(account.clone());
            }

            let prepared = install::prepare(client, &paths, &inst, java_override, &sink)?;
            // gdy działa drugi Minecraft, pliki modów są zablokowane – zostawiamy je
            if shared.lock().unwrap().second.is_none() {
                nyx_core::nyxmod::prepare(client, &inst, &settings, settings.accent, &sink)?;
            }
            let auth = LaunchAuth {
                name: account.name.clone(),
                uuid: account.id.clone(),
                access_token: account.access_token.clone(),
                xuid: account.xuid.clone().unwrap_or_else(|| "0".into()),
                user_type: account.user_type().into(),
            };
            let child = launch::spawn(&prepared, &inst, &auth, &settings, &sink)?;
            {
                let mut s = shared.lock().unwrap();
                s.child = Some(child);
                s.task = None;
                s.game_started = Some((Instant::now(), inst.id.clone()));
                s.reload = true;
                s.open_console = settings.open_console_on_launch;
            }
            match settings.while_playing {
                WhilePlaying::Keep => {}
                WhilePlaying::Minimize => ctx.send_viewport_cmd(egui::ViewportCommand::Minimized(true)),
                WhilePlaying::Close => shared.lock().unwrap().close_app = true,
            }
            ctx.request_repaint();

            // czekaj na koniec gry
            let code = loop {
                std::thread::sleep(Duration::from_millis(500));
                let mut s = shared.lock().unwrap();
                let Some(child) = s.child.as_mut() else { break None };
                match child.try_wait() {
                    Ok(None) => continue,
                    Ok(Some(status)) => {
                        s.child = None;
                        break Some(status.code().unwrap_or(-1));
                    }
                    Err(_) => {
                        s.child = None;
                        break None;
                    }
                }
            };
            let started = shared.lock().unwrap().game_started.take();
            if let Some((t, _)) = started {
                inst.play_time_secs += t.elapsed().as_secs();
                let _ = inst.save();
            }
            if !settings.post_exit_cmd.trim().is_empty() {
                let _ = run_shell(&settings.post_exit_cmd, &inst.dir);
            }
            let mut s = shared.lock().unwrap();
            match code {
                Some(0) => s.notify(t("Gra zamknięta"), false),
                Some(c) => s.notify(format!("Gra zakończyła się z kodem {c} – zajrzyj do konsoli"), true),
                None => s.notify(t("Gra została zatrzymana"), false),
            }
            s.reload = true;
            if settings.while_playing == WhilePlaying::Minimize {
                ctx.send_viewport_cmd(egui::ViewportCommand::Minimized(false));
                ctx.send_viewport_cmd(egui::ViewportCommand::Focus);
            }
            Ok(())
        });
    }

    /// Drugi Minecraft na koncie offline (non-premium) – działa obok pierwszej gry, w tej samej instancji.
    pub fn launch_second(&mut self, inst_id: &str) {
        let Some(inst) = self.instance(inst_id).cloned() else { return };
        let account = match nyx_auth::offline::offline_account(&self.settings.second_nick) {
            Ok(a) => a,
            Err(e) => return self.notify(format!("{e:#}"), true),
        };
        {
            let mut s = self.shared();
            if s.second.is_some() || s.second_starting || s.task.is_some() {
                return;
            }
            s.second_starting = true;
        }
        self.save_settings();
        let (paths, settings, sink) = (self.paths.clone(), self.settings.clone(), self.sink());
        let java_override = Some(settings.java_path.trim()).filter(|p| !p.is_empty()).map(PathBuf::from);
        self.notify(format!("Uruchamianie drugiego Minecrafta jako {}", account.name), false);
        self.spawn(move |client, shared, ctx| {
            let result = (|| -> anyhow::Result<Child> {
                let prepared = install::prepare(client, &paths, &inst, java_override, &sink)?;
                // gdy pierwsza gra działa, jej pliki modów są zablokowane – nie ruszamy ich
                if shared.lock().unwrap().child.is_none() {
                    nyx_core::nyxmod::prepare(client, &inst, &settings, settings.accent, &sink)?;
                }
                let auth = LaunchAuth {
                    name: account.name.clone(),
                    uuid: account.id.clone(),
                    access_token: account.access_token.clone(),
                    xuid: "0".into(),
                    user_type: account.user_type().into(),
                };
                launch::spawn(&prepared, &inst, &auth, &settings, &sink)
            })();
            {
                let mut s = shared.lock().unwrap();
                s.second_starting = false;
                match result {
                    Ok(child) => s.second = Some(child),
                    Err(e) => {
                        s.notify(format!("Drugi Minecraft: {e:#}"), true);
                        return Ok(());
                    }
                }
            }
            ctx.request_repaint();
            loop {
                std::thread::sleep(Duration::from_millis(500));
                let mut s = shared.lock().unwrap();
                let Some(child) = s.second.as_mut() else { break };
                if !matches!(child.try_wait(), Ok(None)) {
                    s.second = None;
                    s.notify(t("Drugi Minecraft zamknięty"), false);
                    break;
                }
            }
            ctx.request_repaint();
            Ok(())
        });
    }

    pub fn kill_second(&self) {
        if let Some(child) = self.shared().second.as_mut() {
            let _ = child.kill();
        }
    }

    pub fn kill_game(&self) {
        if let Some(child) = self.shared().child.as_mut() {
            let _ = child.kill();
        }
    }

    // ───────────── Konta ─────────────

    pub fn start_microsoft_login(&self) {
        self.login_cancel.store(false, Ordering::Relaxed);
        self.shared().login = Some(LoginState::Requesting);
        let cancel = self.login_cancel.clone();
        let (client, shared, ctx) = (self.client.clone(), self.shared.clone(), self.ctx.clone());
        std::thread::spawn(move || {
            let set = |state: LoginState| {
                shared.lock().unwrap().login = Some(state);
                ctx.request_repaint();
            };
            let code = match msa::begin_device_login(&client) {
                Ok(code) => code,
                Err(e) => return set(LoginState::Error(format!("{e:#}"))),
            };
            if cancel.load(Ordering::Relaxed) {
                return; // w międzyczasie wybrano logowanie przez przeglądarkę
            }
            set(LoginState::Waiting(code.clone()));
            match msa::finish_device_login(&client, &code, &cancel, |stage| set(LoginState::Working(stage.into()))) {
                Ok(account) => {
                    let mut s = shared.lock().unwrap();
                    s.notify(format!("Zalogowano jako {}", account.name), false);
                    s.new_account = Some(account);
                    s.login = None;
                    ctx.request_repaint();
                }
                Err(_) if cancel.load(Ordering::Relaxed) => {
                    let mut s = shared.lock().unwrap();
                    if matches!(s.login, Some(LoginState::Waiting(_)) | Some(LoginState::Requesting)) {
                        s.login = None;
                    }
                }
                Err(e) => set(LoginState::Error(format!("{e:#}"))),
            }
        });
    }

    /// Logowanie w okienku Microsoft (WebView2) – kod przechwytujemy sami, bez kopiowania.
    pub fn start_browser_login(&mut self) {
        use std::io::BufRead;
        self.login_cancel.store(true, Ordering::Relaxed); // zatrzymaj ewentualne logowanie kodem
        if let Some(mut c) = self.login_child.lock().unwrap().take() {
            let _ = c.kill();
        }
        let exe = match std::env::current_exe() {
            Ok(e) => e,
            Err(e) => return self.shared().login = Some(LoginState::Error(format!("{e}"))),
        };
        let child = std::process::Command::new(exe).arg("--msa-login").stdout(std::process::Stdio::piped()).spawn();
        let mut child = match child {
            Ok(c) => c,
            Err(e) => return self.shared().login = Some(LoginState::Error(format!("Nie udało się otworzyć okna logowania: {e}"))),
        };
        let stdout = child.stdout.take();
        *self.login_child.lock().unwrap() = Some(child);
        self.shared().login = Some(LoginState::Browser);
        let (client, shared, ctx, holder) = (self.client.clone(), self.shared.clone(), self.ctx.clone(), self.login_child.clone());
        std::thread::spawn(move || {
            let set = |state: Option<LoginState>| {
                shared.lock().unwrap().login = state;
                ctx.request_repaint();
            };
            let mut line = String::new();
            if let Some(out) = stdout {
                let _ = std::io::BufReader::new(out).read_line(&mut line);
            }
            if let Some(mut c) = holder.lock().unwrap().take() {
                let _ = c.wait();
            }
            let line = line.trim();
            if let Some(code) = line.strip_prefix("CODE:") {
                set(Some(LoginState::Working("Microsoft".into())));
                match msa::finish_browser_login(&client, &format!("code={code}"), |stage| set(Some(LoginState::Working(stage.into())))) {
                    Ok(account) => {
                        let mut s = shared.lock().unwrap();
                        s.notify(format!("Zalogowano jako {}", account.name), false);
                        s.new_account = Some(account);
                        s.login = None;
                        ctx.request_repaint();
                    }
                    Err(e) => set(Some(LoginState::Error(format!("{e:#}")))),
                }
            } else if let Some(err) = line.strip_prefix("ERROR:") {
                set(Some(LoginState::Error(format!("Logowanie Microsoft: {err}"))));
            } else if matches!(shared.lock().unwrap().login, Some(LoginState::Browser)) {
                set(None); // okno zamknięte bez logowania
            }
        });
    }

    pub fn cancel_login(&self) {
        self.login_cancel.store(true, Ordering::Relaxed);
        if let Some(mut c) = self.login_child.lock().unwrap().take() {
            let _ = c.kill();
        }
        self.shared().login = None;
    }

    pub fn add_offline(&mut self) {
        match nyx_auth::offline::offline_account(&self.offline_name) {
            Ok(acc) => {
                self.notify(format!("Dodano konto offline {}", acc.name), false);
                self.accounts.upsert(acc);
                self.save_accounts();
                self.offline_name.clear();
            }
            Err(e) => self.notify(format!("{e}"), true),
        }
    }

    // ───────────── Pętla ─────────────

    /// Dane modów z pakietów (ikony, opisy) – raz, w tle.
    pub fn request_catalog(&mut self) {
        if self.catalog_requested {
            return;
        }
        self.catalog_requested = true;
        let ids: Vec<String> = nyx_core::bundles::BUNDLES.iter().flat_map(|b| b.mods.iter().map(|m| m.0.to_string())).collect();
        self.spawn(move |client, shared, _| {
            let list = nyx_core::modrinth::projects(client, &ids)?;
            shared.lock().unwrap().catalog = Some(list.into_iter().map(|p| (p.id.clone(), p)).collect());
            Ok(())
        });
    }

    /// Ekran ładowania: czekamy na skin aktywnego konta (max 5 s), żeby launcher otwierał się już z Twoją postacią.
    fn splash(&mut self, ctx: &egui::Context) -> bool {
        if self.splash_done {
            return false;
        }
        let account = self.accounts.selected().cloned();
        let ready = match &account {
            None => true,
            Some(acc) => {
                let _ = self.skin_for(Some(acc));
                matches!(self.skins.get(&acc.id), Some(SkinSlot::Ready(_)) | Some(SkinSlot::Missing))
            }
        };
        let waited = self.started.elapsed();
        if (ready && waited > Duration::from_millis(300)) || waited > Duration::from_secs(4) {
            self.splash_done = true;
            self.view_since = Instant::now();
            return false;
        }
        egui::CentralPanel::default().frame(Frame::new().fill(theme::bg())).show(ctx, |ui| {
            let full = ui.max_rect();
            let time = ui.input(|i| i.time);
            theme::backdrop(ui.painter(), full, time, self.settings.starfield, egui::Vec2::ZERO);
            let c = full.center();
            let pulse = 1.0 + 0.06 * (time as f32 * 3.0).sin();
            theme::paint_logo(ui.painter(), c - vec2(0.0, 30.0), 64.0 * pulse);
            ui.painter().text(c + vec2(0.0, 22.0), Align2::CENTER_CENTER, "NYX", theme::bold(26.0), theme::strong());
            let label = match &account {
                Some(a) => format!("{} {}", crate::i18n::t("Wczytywanie skina"), a.name),
                None => crate::i18n::t("Uruchamianie…").to_string(),
            };
            ui.painter().text(c + vec2(0.0, 52.0), Align2::CENTER_CENTER, label, egui::FontId::proportional(13.0), theme::muted());
            for i in 0..3 {
                let a = (0.35 + 0.65 * ((time as f32 * 5.0 - i as f32 * 0.7).sin().max(0.0))).clamp(0.0, 1.0);
                ui.painter().circle_filled(c + vec2(-12.0 + i as f32 * 12.0, 76.0), 3.0, theme::alpha(theme::accent(), a));
            }
        });
        // ekran startowy: 60 FPS zamiast pełnej częstotliwości monitora
        ctx.request_repaint_after(Duration::from_millis(16));
        true
    }

    fn sync_from_background(&mut self, ctx: &egui::Context) {
        theme::GAME_RUNNING.store(self.shared().child.is_some(), std::sync::atomic::Ordering::Relaxed);
        let select = self.shared().select.take();
        if let Some(id) = select {
            self.reload_instances();
            self.select_instance(&id);
        }
        let (new_account, reload, open_console, close) = {
            let mut s = self.shared();
            (
                s.new_account.take(),
                std::mem::take(&mut s.reload),
                std::mem::take(&mut s.open_console),
                std::mem::take(&mut s.close_app),
            )
        };
        if let Some(acc) = new_account {
            self.skins.remove(&acc.id);
            self.accounts.upsert(acc);
            self.save_accounts();
        }
        if reload {
            self.reload_instances();
        }
        if open_console {
            self.go(View::Console);
        }
        if close {
            ctx.send_viewport_cmd(egui::ViewportCommand::Close);
        }
        self.upload_skins();
    }

    fn navbar(&mut self, ctx: &egui::Context) {
        egui::TopBottomPanel::top("navbar")
            .exact_height(68.0)
            .show_separator_line(theme::pixel())
            .frame(Frame::new().fill(if theme::pixel() { theme::bar() } else { Color32::TRANSPARENT }).inner_margin(Margin::symmetric(22, 0)))
            .show(ctx, |ui| {
                let full = ui.max_rect();

                // lewo: logo
                ui.horizontal_centered(|ui| {
                    theme::logo(ui, 30.0);
                    if full.width() < 760.0 {
                        return;
                    }
                    ui.label(RichText::new(t("NYX")).font(theme::bold(20.0)).color(theme::strong()));
                    ui.label(RichText::new(t("client")).font(theme::semibold(14.0)).color(theme::muted()));
                });

                // środek: zakładki
                let tabs: [(&str, View); 4] = [
                    (t("Start"), View::Home),
                    (t("Wersje"), View::Versions),
                    (t("Przeglądaj"), View::Browse),
                    (t("Garderoba"), View::Wardrobe),
                ];
                let font = theme::semibold(14.0);
                let widths: Vec<f32> = tabs
                    .iter()
                    .map(|(l, _)| ui.fonts(|f| f.layout_no_wrap(l.to_string(), font.clone(), Color32::WHITE).size().x) + 34.0)
                    .collect();
                let total: f32 = widths.iter().sum::<f32>() + 6.0 * (tabs.len() as f32 - 1.0) + 8.0;
                let bar = Rect::from_center_size(full.center() - vec2(if full.width() < 760.0 { 42.0 } else { 0.0 }, 0.0), vec2(total, 40.0));
                ui.painter().rect_filled(bar, theme::r(20), theme::card());
                theme::stroke_rect(ui.painter(), bar, 20, egui::Stroke::new(1.0_f32, theme::border()));
                let mut x = bar.left() + 4.0;

                // jedna pigułka przeskakuje na sprężynie między zakładkami
                let active_tab = tabs.iter().position(|(_, v)| *v == self.view || (matches!(self.view, View::Instance(_)) && *v == View::Versions));
                let pill = egui::Id::new("nav_pill");
                let shown = ctx.animate_bool_with_time(pill.with("on"), active_tab.is_some(), 0.18);
                let left = |i: usize| x + widths[..i].iter().sum::<f32>() + 6.0 * i as f32;
                let last: usize = ctx.data_mut(|d| {
                    let slot = d.get_temp_mut_or::<usize>(pill.with("last"), active_tab.unwrap_or(0));
                    *slot = active_tab.unwrap_or(*slot);
                    *slot
                });
                let (px, pw) = (theme::spring(ctx, pill.with("x"), left(last)), theme::spring(ctx, pill.with("w"), widths[last]));
                if shown > 0.0 {
                    let r = Rect::from_min_size(pos2(px, bar.top() + 4.0), vec2(pw.max(20.0), 32.0));
                    ui.painter().rect_filled(r, theme::r(16), theme::alpha(theme::card_hi(), shown));
                    theme::stroke_rect(ui.painter(), r, 16, egui::Stroke::new(1.0_f32, theme::alpha(theme::border(), shown)));
                }
                for ((label, view), w) in tabs.iter().zip(&widths) {
                    let rect = Rect::from_min_size(pos2(x, bar.top() + 4.0), vec2(*w, 32.0));
                    x += w + 6.0;
                    let active = match (&self.view, view) {
                        (View::Instance(_), View::Versions) => true,
                        (a, b) => a == b,
                    };
                    let id = ui.id().with(("tab", *label));
                    let resp = ui.interact(rect, id, Sense::click()).on_hover_cursor(egui::CursorIcon::PointingHand);
                    let t = ctx.animate_bool_with_time(id, active, 0.18);
                    let h = ctx.animate_bool_with_time(id.with("h"), resp.hovered(), 0.1);
                    if h > 0.0 && !active {
                        ui.painter().rect_filled(rect, theme::r(16), theme::hover_fill(h));
                    }
                    let color = theme::lerp(theme::lerp(theme::muted(), theme::text(), h), theme::strong(), t);
                    ui.painter().text(rect.center(), Align2::CENTER_CENTER, *label, font.clone(), color);
                    if resp.clicked() {
                        self.go(view.clone());
                    }
                }

                // prawo: konsola, ustawienia, konto
                let right = Rect::from_min_max(pos2(bar.right() + 10.0, full.top()), full.right_bottom());
                ui.allocate_new_ui(egui::UiBuilder::new().max_rect(right).layout(egui::Layout::right_to_left(egui::Align::Center)), |ui| {
                    // szklana pigułka pod ikonami: rozmiar znamy dopiero po ich ułożeniu
                    let glass = ui.painter().add(egui::Shape::Noop);
                    ui.spacing_mut().item_spacing.x = 4.0;
                    ui.add_space(4.0);
                    self.account_button(ui);
                    let in_settings = matches!(self.view, View::Settings(_));
                    if theme::icon_button(ui, "⚙", in_settings, t("Ustawienia")).clicked() {
                        self.go(View::Settings(SettingsPage::Appearance));
                    }
                    let running = self.shared().child.is_some();
                    if theme::icon_button(ui, "🖥", self.view == View::Console, t("Konsola")).clicked() {
                        self.go(View::Console);
                    }
                    let x0 = ui.cursor().right();
                    let area = Rect::from_center_size(pos2((x0 + right.right()) / 2.0, bar.center().y), vec2(right.right() - x0, 44.0));
                    ui.painter().set(
                        glass,
                        egui::epaint::RectShape::new(area, theme::r(22), theme::card(), egui::Stroke::new(1.0_f32, theme::border()), egui::StrokeKind::Inside),
                    );
                    if running {
                        ui.add_space(8.0);
                        ui.label(RichText::new(t("• w grze")).font(theme::semibold(12.0)).color(theme::OK));
                    }
                });
            });
    }

    fn account_button(&mut self, ui: &mut egui::Ui) {
        let selected = self.accounts.selected().cloned();
        let skin = self.skin_for(selected.as_ref());
        let popup_id = ui.make_persistent_id("account_popup");

        let (rect, resp) = ui.allocate_exact_size(vec2(36.0, 36.0), Sense::click());
        let hover = ui.ctx().animate_bool_with_time(resp.id, resp.hovered(), 0.1);
        ui.painter().rect_filled(rect, theme::r(18), theme::hover_fill(1.6 * hover));
        skin::paint_face(ui.painter(), rect.shrink(6.0), &skin.skin);
        let resp = resp.on_hover_cursor(egui::CursorIcon::PointingHand);
        if resp.clicked() {
            ui.memory_mut(|m| m.toggle_popup(popup_id));
        }

        let accounts = self.accounts.accounts.clone();
        let mut select = None;
        let mut manage = false;
        egui::popup_below_widget(ui, popup_id, &resp, egui::PopupCloseBehavior::CloseOnClickOutside, |ui| {
            ui.set_min_width(240.0);
            ui.add_space(4.0);
            ui.label(RichText::new(t("KONTA")).font(theme::semibold(11.0)).color(theme::dim()));
            for acc in &accounts {
                let active = selected.as_ref().map(|s| &s.id) == Some(&acc.id);
                let skin = self.skin_for(Some(acc));
                let r = ui
                    .horizontal(|ui| {
                        skin::face(ui, &skin.skin, 28.0);
                        ui.vertical(|ui| {
                            ui.label(RichText::new(&acc.name).font(theme::semibold(13.5)));
                            let kind = if acc.kind == AccountKind::Microsoft { "Microsoft" } else { "Offline" };
                            ui.label(RichText::new(kind).size(11.0).color(theme::muted()));
                        });
                        if active {
                            ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                                ui.label(RichText::new(t("✔")).color(theme::accent_text()));
                            });
                        }
                    })
                    .response
                    .interact(Sense::click());
                if r.hovered() {
                    ui.painter().rect_filled(r.rect.expand(3.0), 8.0, theme::hover_fill(1.0));
                }
                if r.clicked() {
                    select = Some(acc.id.clone());
                }
            }
            ui.separator();
            if ui.add(egui::Button::new(t("+  Zarządzaj kontami")).frame(false)).clicked() {
                manage = true;
            }
        });
        if let Some(id) = select {
            self.accounts.selected = Some(id);
            self.save_accounts();
            ui.memory_mut(|m| m.close_popup());
        }
        if manage {
            ui.memory_mut(|m| m.close_popup());
            self.go(View::Settings(SettingsPage::Accounts));
        }
    }

    fn toasts(&mut self, ctx: &egui::Context) {
        let mut s = self.shared();
        s.toasts.retain(|t| t.at.elapsed() < Duration::from_secs(6));
        if s.toasts.is_empty() {
            return;
        }
        let toasts: Vec<(String, bool, f32)> = s.toasts.iter().map(|t| (t.text.clone(), t.error, t.at.elapsed().as_secs_f32())).collect();
        drop(s);
        egui::Area::new(egui::Id::new("toasts"))
            .anchor(Align2::CENTER_TOP, vec2(0.0, 74.0))
            .order(egui::Order::Foreground)
            .interactable(false)
            .show(ctx, |ui| {
                for (text, error, age) in toasts.iter().rev().take(4) {
                    let fade = (age * 6.0).min(1.0).min((6.0 - age) * 2.0).clamp(0.0, 1.0);
                    ui.set_opacity(fade);
                    let color = if *error { theme::DANGER } else { theme::OK };
                    Frame::new()
                        .fill(island_fill())
                        .stroke(egui::Stroke::new(1.0_f32, theme::border()))
                        .corner_radius(theme::r(20))
                        .inner_margin(Margin::symmetric(18, 10))
                        .shadow(egui::Shadow { offset: [0, 6], blur: 20, spread: 0, color: theme::alpha(Color32::BLACK, 0.4) })
                        .show(ui, |ui| {
                            ui.set_max_width(420.0);
                            ui.horizontal(|ui| {
                                ui.label(RichText::new(if *error { "✖" } else { "✔" }).color(color));
                                ui.label(RichText::new(text).size(13.0));
                            });
                        });
                    ui.add_space(6.0);
                }
            });
        ctx.request_repaint_after(Duration::from_millis(100));
    }

    /// Pływający pasek postępu (gdy nie jesteśmy na stronie Start).
    fn floating_task(&mut self, ctx: &egui::Context) {
        if self.view == View::Home {
            return;
        }
        let task = self.shared().task.as_ref().map(|t| (t.title.clone(), t.stage.clone(), t.done, t.total));
        let Some((title, stage, done, total)) = task else { return };
        let time = ctx.input(|i| i.time);
        egui::Area::new(egui::Id::new("task"))
            .anchor(Align2::CENTER_BOTTOM, vec2(0.0, -18.0))
            .order(egui::Order::Foreground)
            .show(ctx, |ui| {
                theme::card_frame().fill(island_fill()).corner_radius(theme::r(22)).show(ui, |ui| {
                    ui.set_width(300.0);
                    ui.horizontal(|ui| {
                        ui.add(egui::Spinner::new().color(theme::accent()));
                        ui.label(RichText::new(&title).font(theme::semibold(13.5)));
                    });
                    ui.label(RichText::new(&stage).size(12.0).color(theme::muted()));
                    let f = (total > 0).then(|| done as f32 / total as f32);
                    theme::progress(ui, f, 300.0, time);
                });
            });
        ctx.request_repaint_after(Duration::from_millis(60));
    }
}

impl eframe::App for NyxApp {
    fn update(&mut self, ctx: &egui::Context, _frame: &mut eframe::Frame) {
        self.sync_from_background(ctx);
        if crate::installer::ui(self, ctx) {
            return;
        }
        if self.splash(ctx) {
            return;
        }

        if !self.settings.onboarded {
            egui::CentralPanel::default().frame(Frame::new().fill(theme::bg())).show(ctx, |ui| self.onboarding_view(ui));
            self.toasts(ctx);
            return;
        }

        // wspólne tło pod całym oknem – pasek i karty są z przezroczystego szkła
        let screen = ctx.screen_rect();
        let scenic = matches!(self.view, View::Home | View::Wardrobe);
        let parallax = if scenic { self.parallax(ctx, screen) } else { egui::Vec2::ZERO };
        let time = ctx.input(|i| i.time);
        theme::backdrop(&ctx.layer_painter(egui::LayerId::background()), screen, time, scenic && self.settings.starfield, parallax);

        self.navbar(ctx);
        let fade = if self.settings.animations {
            (self.view_since.elapsed().as_secs_f32() / 0.2).min(1.0)
        } else {
            1.0
        };
        if fade < 1.0 {
            ctx.request_repaint_after(Duration::from_millis(16));
        }

        egui::CentralPanel::default().frame(Frame::new()).show(ctx, |ui| {
            ui.set_opacity(fade);
            let view = self.view.clone();
            match view {
                View::Home => self.home_view(ui),
                View::Versions => self.versions_view(ui),
                View::Instance(id) => self.instance_view(ui, &id),
                View::Browse => self.browse_view(ui),
                View::Wardrobe => self.wardrobe_view(ui),
                View::Settings(page) => self.settings_view(ui, page),
                View::Console => self.console_view(ui),
            }
        });
        self.copy_modal(ctx);
        self.floating_task(ctx);
        self.news_modal(ctx);
        self.update_banner(ctx);
        self.toasts(ctx);
    }
}

/// Tło kapsułek nad treścią (powiadomienia, postęp): prawie kryjące, żeby tekst był czytelny.
fn island_fill() -> Color32 {
    theme::alpha(theme::surface(), if theme::pixel() { 1.0 } else { 0.95 })
}

/// Strona, która cała się przewija – w małym oknie nic nie jest ucięte. `salt`: osobne położenie dla każdej strony.
pub fn scroll_page<R>(ui: &mut egui::Ui, salt: impl std::hash::Hash, add: impl FnOnce(&mut egui::Ui) -> R) -> R {
    egui::ScrollArea::vertical().id_salt(salt).auto_shrink([false; 2]).show(ui, |ui| page(ui, add)).inner
}

/// Treść okienka: gdy nie mieści się w oknie launchera, przewija się.
pub fn modal_body<R>(ui: &mut egui::Ui, width: f32, add: impl FnOnce(&mut egui::Ui) -> R) -> R {
    let screen = ui.ctx().screen_rect();
    ui.set_width(width.min(screen.width() - 90.0));
    let h = (screen.height() - 90.0).max(200.0);
    egui::ScrollArea::vertical().auto_shrink([false, true]).max_height(h).min_scrolled_height(h).show(ui, add).inner
}

/// Wspólny margines stron.
pub fn page<R>(ui: &mut egui::Ui, add: impl FnOnce(&mut egui::Ui) -> R) -> R {
    Frame::new().inner_margin(Margin::symmetric(34, 26)).show(ui, add).inner
}
