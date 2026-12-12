#![cfg_attr(not(debug_assertions), windows_subsystem = "windows")]

mod app;
mod i18n;
mod modicons;
mod skin;
mod theme;
mod views;

use eframe::egui;

fn main() -> eframe::Result<()> {
    let options = eframe::NativeOptions {
        viewport: egui::ViewportBuilder::default()
            .with_title("NyxClient")
            .with_inner_size([1080.0, 680.0])
            .with_min_inner_size([880.0, 560.0]),
        ..Default::default()
    };
    eframe::run_native("NyxClient", options, Box::new(|cc| Ok(Box::new(app::NyxApp::new(cc)))))
}
