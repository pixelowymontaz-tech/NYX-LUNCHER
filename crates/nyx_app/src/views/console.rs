use crate::app::NyxApp;
use crate::i18n::t;
use crate::theme;
use eframe::egui::{self, Color32, RichText};

impl NyxApp {
    pub fn console_view(&mut self, ui: &mut egui::Ui) {
        crate::app::page(ui, |ui| {
            ui.horizontal(|ui| {
                ui.vertical(|ui| theme::page_title(ui, t("Konsola"), t("Logi launchera i gry.")));
                ui.with_layout(egui::Layout::right_to_left(egui::Align::TOP), |ui| {
                    if theme::secondary(ui, t("Wyczyść")).clicked() {
                        self.shared().logs.clear();
                    }
                    if theme::secondary(ui, t("Kopiuj")).clicked() {
                        let text = self.shared().logs.iter().cloned().collect::<Vec<_>>().join("\n");
                        ui.ctx().copy_text(text);
                        self.notify(t("Skopiowano logi"), false);
                    }
                    if self.shared().child.is_some() && theme::danger(ui, t("Zatrzymaj grę")).clicked() {
                        self.kill_game();
                    }
                    theme::text_field(ui, &mut self.console_filter, t("Filtruj…"), 180.0);
                });
            });

            let filter = self.console_filter.to_lowercase();
            let logs: Vec<String> = self
                .shared()
                .logs
                .iter()
                .filter(|l| filter.is_empty() || l.to_lowercase().contains(&filter))
                .cloned()
                .collect();
            egui::Frame::new()
                .fill(theme::lerp(theme::bg(), Color32::BLACK, if theme::palette().light { 0.0 } else { 0.25 }))
                .stroke(egui::Stroke::new(1.0_f32, theme::border()))
                .corner_radius(theme::r(14))
                .inner_margin(egui::Margin::same(14))
                .show(ui, |ui| {
                    ui.set_width(ui.available_width());
                    ui.set_height(ui.available_height());
                    if logs.is_empty() {
                        ui.label(RichText::new(t("Pusto. Uruchom grę, a logi pojawią się tutaj.")).color(theme::dim()));
                    }
                    egui::ScrollArea::vertical().auto_shrink([false; 2]).stick_to_bottom(true).show_rows(ui, 17.0, logs.len(), |ui, range| {
                        for line in &logs[range] {
                            let color = if line.contains("ERROR") || line.contains("Exception") || line.contains("FATAL") {
                                theme::DANGER
                            } else if line.contains("WARN") {
                                theme::WARN
                            } else if line.starts_with("[Nyx]") {
                                theme::accent_text()
                            } else {
                                theme::muted()
                            };
                            ui.label(RichText::new(line).monospace().color(color));
                        }
                    });
                });
        });
    }
}
