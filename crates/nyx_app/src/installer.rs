//! Instalator i deinstalator wbudowany w NyxLauncher.exe (Windows).
//!
//! * Pobrany plik uruchomiony spoza folderu instalacji pokazuje ekran „Zainstaluj”: kopiuje się do
//!   `%LOCALAPPDATA%\Programs\Nyx Launcher`, tworzy skróty (menu Start, opcjonalnie pulpit) i wpis w
//!   „Aplikacje i funkcje” (rejestr HKCU, bez uprawnień administratora).
//! * `NyxLauncher.exe --uninstall` (z „Aplikacji i funkcji”) pokazuje ekran odinstalowania: usuwa skróty,
//!   wpis w rejestrze, opcjonalnie dane gry, a sam plik usuwa po zamknięciu.
//! * Dane gry zawsze są w `%APPDATA%\NyxClient` – instalacja ich nie rusza.

use crate::i18n::t;
use crate::theme;
use eframe::egui::{self, vec2, Align2, Frame, RichText};
use std::path::{Path, PathBuf};

const APP: &str = "Nyx Launcher";
const EXE: &str = "NyxLauncher.exe";
const UNINSTALL_KEY: &str = r"Software\Microsoft\Windows\CurrentVersion\Uninstall\NyxLauncher";

#[derive(Clone, PartialEq)]
pub enum Mode {
    Install,
    Uninstall,
}

pub struct Setup {
    pub mode: Mode,
    pub desktop: bool,
    pub remove_data: bool,
    pub error: Option<String>,
}

pub fn install_dir() -> Option<PathBuf> {
    std::env::var_os("LOCALAPPDATA").map(|d| PathBuf::from(d).join("Programs").join(APP))
}

fn current_exe() -> Option<PathBuf> {
    std::env::current_exe().ok()
}

fn same_dir(a: &Path, b: &Path) -> bool {
    let norm = |p: &Path| p.to_string_lossy().to_lowercase().trim_end_matches(['\\', '/']).to_string();
    norm(a) == norm(b)
}

/// Czy ten plik działa z folderu instalacji.
pub fn is_installed_copy() -> bool {
    match (current_exe(), install_dir()) {
        (Some(exe), Some(dir)) => exe.parent().map(|p| same_dir(p, &dir)).unwrap_or(false),
        _ => false,
    }
}

/// Co pokazać przy starcie: ekran instalacji, deinstalacji albo nic (zwykły launcher).
pub fn startup() -> Option<Setup> {
    if !cfg!(windows) || cfg!(debug_assertions) {
        return None;
    }
    let setup = |mode| Some(Setup { mode, desktop: true, remove_data: false, error: None });
    if std::env::args().any(|a| a == "--uninstall") {
        return setup(Mode::Uninstall);
    }
    if std::env::args().any(|a| a == "--portable") || std::env::var("NYX_PORTABLE").is_ok() {
        return None;
    }
    if is_installed_copy() {
        refresh_registry(); // po autoaktualizacji: nowa wersja w „Aplikacjach”
        return None;
    }
    setup(Mode::Install)
}

// ── skróty i rejestr ──

fn start_menu() -> Option<PathBuf> {
    std::env::var_os("APPDATA").map(|d| PathBuf::from(d).join(r"Microsoft\Windows\Start Menu\Programs"))
}

fn desktop() -> Option<PathBuf> {
    std::env::var_os("USERPROFILE").map(|d| PathBuf::from(d).join("Desktop"))
}

fn shortcut_paths() -> Vec<PathBuf> {
    let name = format!("{APP}.lnk");
    [start_menu(), desktop()].into_iter().flatten().map(|d| d.join(&name)).collect()
}

#[cfg(windows)]
fn hidden(cmd: &mut std::process::Command) -> &mut std::process::Command {
    use std::os::windows::process::CommandExt;
    cmd.creation_flags(0x0800_0000) // CREATE_NO_WINDOW
}

#[cfg(not(windows))]
fn hidden(cmd: &mut std::process::Command) -> &mut std::process::Command {
    cmd
}

/// Skrót .lnk przez WScript.Shell (bez dodatkowych bibliotek).
fn make_shortcut(lnk: &Path, target: &Path) -> anyhow::Result<()> {
    let q = |p: &Path| p.to_string_lossy().replace('\'', "''");
    let script = format!(
        "$s=(New-Object -ComObject WScript.Shell).CreateShortcut('{}');$s.TargetPath='{}';$s.WorkingDirectory='{}';$s.IconLocation='{},0';$s.Description='{APP}';$s.Save()",
        q(lnk),
        q(target),
        q(target.parent().unwrap_or(Path::new("."))),
        q(target)
    );
    let st = hidden(std::process::Command::new("powershell").args(["-NoProfile", "-NonInteractive", "-Command", &script])).status()?;
    anyhow::ensure!(st.success(), "nie udało się utworzyć skrótu");
    Ok(())
}

#[cfg(windows)]
fn write_registry(exe: &Path, dir: &Path) -> anyhow::Result<()> {
    use winreg::enums::HKEY_CURRENT_USER;
    let (key, _) = winreg::RegKey::predef(HKEY_CURRENT_USER).create_subkey(UNINSTALL_KEY)?;
    let size_kb = std::fs::metadata(exe).map(|m| (m.len() / 1024) as u32).unwrap_or(30_000);
    key.set_value("DisplayName", &APP)?;
    key.set_value("DisplayVersion", &nyx_core::update::VERSION)?;
    key.set_value("Publisher", &"Nyx")?;
    key.set_value("DisplayIcon", &format!("{},0", exe.display()))?;
    key.set_value("InstallLocation", &dir.display().to_string())?;
    key.set_value("UninstallString", &format!("\"{}\" --uninstall", exe.display()))?;
    key.set_value("URLInfoAbout", &format!("https://github.com/{}", nyx_core::update::REPO))?;
    key.set_value("NoModify", &1u32)?;
    key.set_value("NoRepair", &1u32)?;
    key.set_value("EstimatedSize", &size_kb)?;
    Ok(())
}

#[cfg(not(windows))]
fn write_registry(_: &Path, _: &Path) -> anyhow::Result<()> {
    Ok(())
}

fn refresh_registry() {
    if let (Some(exe), Some(dir)) = (current_exe(), install_dir()) {
        let _ = write_registry(&exe, &dir);
    }
}

#[cfg(windows)]
fn remove_registry() {
    use winreg::enums::HKEY_CURRENT_USER;
    let _ = winreg::RegKey::predef(HKEY_CURRENT_USER).delete_subkey_all(UNINSTALL_KEY);
}

#[cfg(not(windows))]
fn remove_registry() {}

// ── instalacja / deinstalacja ──

/// Skopiuj się do folderu instalacji, utwórz skróty i wpis w „Aplikacjach”. Zwraca ścieżkę zainstalowanego exe.
pub fn install(desktop_shortcut: bool) -> anyhow::Result<PathBuf> {
    let src = current_exe().ok_or_else(|| anyhow::anyhow!("brak ścieżki launchera"))?;
    let dir = install_dir().ok_or_else(|| anyhow::anyhow!("brak %LOCALAPPDATA%"))?;
    std::fs::create_dir_all(&dir)?;
    let dst = dir.join(EXE);
    std::fs::copy(&src, &dst).map_err(|e| anyhow::anyhow!("kopiowanie do {}: {e} (zamknij działający Nyx Launcher)", dir.display()))?;
    if let Some(sm) = start_menu() {
        make_shortcut(&sm.join(format!("{APP}.lnk")), &dst)?;
    }
    if desktop_shortcut {
        if let Some(d) = desktop() {
            let _ = make_shortcut(&d.join(format!("{APP}.lnk")), &dst);
        }
    }
    write_registry(&dst, &dir)?;
    Ok(dst)
}

/// Usuń skróty, wpis i (opcjonalnie) dane; folder z exe znika po zamknięciu launchera.
pub fn uninstall(remove_data: bool, data_dir: &Path) -> anyhow::Result<()> {
    for lnk in shortcut_paths() {
        let _ = std::fs::remove_file(lnk);
    }
    remove_registry();
    if remove_data && data_dir.exists() {
        std::fs::remove_dir_all(data_dir)?;
    }
    if let Some(dir) = install_dir() {
        // działający exe nie może usunąć sam siebie – zrobi to cmd po chwili
        let cmd = format!("ping 127.0.0.1 -n 3 > nul & rmdir /s /q \"{}\"", dir.display());
        hidden(std::process::Command::new("cmd").args(["/C", &cmd])).spawn()?;
    }
    Ok(())
}

// ── ekrany ──

/// Rysuje ekran instalatora; zwraca true, gdy ekran jest aktywny (reszta launchera się nie rysuje).
pub fn ui(app: &mut crate::app::NyxApp, ctx: &egui::Context) -> bool {
    let Some(mut setup) = app.setup.take() else { return false };
    let mut keep = true;
    egui::CentralPanel::default().frame(Frame::new().fill(theme::bg())).show(ctx, |ui| {
        let full = ui.max_rect();
        theme::backdrop(ui.painter(), full, ui.input(|i| i.time), app.settings.starfield, vec2(0.0, 0.0));
        let c = full.center();
        theme::paint_logo(ui.painter(), c - vec2(0.0, 120.0), 96.0);
        ui.painter().text(c - vec2(0.0, 48.0), Align2::CENTER_CENTER, APP, theme::bold(32.0), theme::strong());
        let card = egui::Rect::from_center_size(c + vec2(0.0, 70.0), vec2(420.0, 190.0));
        ui.allocate_new_ui(egui::UiBuilder::new().max_rect(card), |ui| {
            ui.vertical_centered(|ui| match setup.mode {
                Mode::Install => {
                    ui.label(RichText::new(t("Zainstaluj launcher na tym komputerze.")).size(14.0).color(theme::muted()));
                    ui.label(RichText::new(t("Skrót w menu Start, odinstalowanie w Ustawieniach Windows.")).size(12.0).color(theme::dim()));
                    ui.add_space(12.0);
                    ui.horizontal(|ui| {
                        ui.add_space(110.0);
                        theme::toggle(ui, &mut setup.desktop);
                        ui.label(t("Skrót na pulpicie"));
                    });
                    ui.add_space(14.0);
                    if theme::primary(ui, t("Zainstaluj"), vec2(220.0, 46.0)).clicked() {
                        match install(setup.desktop) {
                            Ok(exe) => {
                                let _ = std::process::Command::new(&exe).spawn();
                                ctx.send_viewport_cmd(egui::ViewportCommand::Close);
                            }
                            Err(e) => setup.error = Some(format!("{e:#}")),
                        }
                    }
                    ui.add_space(6.0);
                    if ui.add(egui::Button::new(RichText::new(t("Uruchom bez instalacji")).color(theme::muted())).frame(false)).clicked() {
                        keep = false;
                    }
                }
                Mode::Uninstall => {
                    ui.label(RichText::new(t("Odinstalować Nyx Launcher?")).font(theme::semibold(16.0)).color(theme::strong()));
                    ui.label(RichText::new(t("Usunie program, skróty i wpis w Aplikacjach.")).size(12.5).color(theme::muted()));
                    ui.add_space(12.0);
                    ui.horizontal(|ui| {
                        ui.add_space(70.0);
                        theme::toggle(ui, &mut setup.remove_data);
                        ui.label(t("Usuń też instancje, światy i ustawienia"));
                    });
                    ui.add_space(14.0);
                    ui.horizontal(|ui| {
                        ui.add_space(70.0);
                        if theme::primary(ui, t("Odinstaluj"), vec2(150.0, 44.0)).clicked() {
                            match uninstall(setup.remove_data, &app.paths.root) {
                                Ok(()) => ctx.send_viewport_cmd(egui::ViewportCommand::Close),
                                Err(e) => setup.error = Some(format!("{e:#}")),
                            }
                        }
                        ui.add_space(8.0);
                        if theme::secondary(ui, t("Anuluj")).clicked() {
                            ctx.send_viewport_cmd(egui::ViewportCommand::Close);
                        }
                    });
                }
            });
            if let Some(e) = &setup.error {
                ui.add_space(8.0);
                ui.vertical_centered(|ui| ui.label(RichText::new(e).size(12.0).color(theme::DANGER)));
            }
        });
    });
    if keep {
        app.setup = Some(setup);
    }
    keep
}
