#![cfg_attr(not(debug_assertions), windows_subsystem = "windows")]

mod app;
mod i18n;
mod installer;
#[cfg(windows)]
mod login_window;
mod modicons;
mod news;
#[cfg(test)]
mod preview;
mod scenes;
mod skin;
mod theme;
mod views;

use eframe::egui;

fn icon() -> Option<egui::IconData> {
    let img = image::load_from_memory(include_bytes!("../assets/logo/icon.png")).ok()?.into_rgba8();
    let (width, height) = img.dimensions();
    Some(egui::IconData { rgba: img.into_raw(), width, height })
}

fn main() -> eframe::Result<()> {
    #[cfg(windows)]
    if std::env::args().any(|a| a == "--msa-login") {
        login_window::run();
        return Ok(());
    }
    let mut viewport = egui::ViewportBuilder::default().with_title("Nyx Launcher");
    if let Some(i) = icon() {
        viewport = viewport.with_icon(std::sync::Arc::new(i));
    }
    let options = eframe::NativeOptions {
        viewport: viewport
            .with_inner_size([1080.0, 680.0])
            .with_min_inner_size([680.0, 440.0]),
        ..Default::default()
    };
    eframe::run_native("NyxClient", options, Box::new(|cc| Ok(Box::new(app::NyxApp::new(cc)))))
}
