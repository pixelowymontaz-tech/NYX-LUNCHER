use crate::app::{NyxApp, SettingsPage, View};
use crate::i18n::t;
use crate::skin::{self, ModelView};
use crate::theme;
use eframe::egui::{self, pos2, vec2, Rect, RichText, UiBuilder};
use nyx_auth::AccountKind;

impl NyxApp {
    pub fn wardrobe_view(&mut self, ui: &mut egui::Ui) {
        let full = ui.max_rect();
        theme::animate(ui.ctx());

        let account = self.accounts.selected().cloned();
        let skin = self.skin_for(account.as_ref());

        // ── panel boczny ──
        let panel_w = (full.width() * 0.45).clamp(300.0, 360.0);
        let panel = Rect::from_min_max(pos2(full.right() - panel_w - 34.0, full.top() + 28.0), pos2(full.right() - 34.0, full.bottom() - 28.0));
        let stage = Rect::from_min_max(full.min + vec2(34.0, 20.0), pos2(panel.left() - 20.0, full.bottom() - 20.0));

        // ── scena z modelem ──
        let model_h = (stage.height() * 0.92).min(stage.width() * 1.4);
        let model_rect = Rect::from_center_size(stage.center(), vec2(model_h * 0.62, model_h));
        let mut view = self.wardrobe_model;
        ui.allocate_new_ui(UiBuilder::new().max_rect(model_rect), |ui| {
            skin::player_model(ui, model_rect.size(), &skin, &mut view);
        });
        self.wardrobe_model = view;
        ui.painter().text(
            pos2(stage.center().x, stage.bottom() - 6.0),
            egui::Align2::CENTER_BOTTOM,
            t("Przeciągnij, aby obrócić · kółko myszy – przybliżenie"),
            egui::FontId::proportional(12.0),
            theme::dim(),
        );

        ui.allocate_new_ui(UiBuilder::new().max_rect(panel), |ui| {
            egui::Frame::new()
                .fill(if theme::pixel() { theme::surface() } else { theme::card() })
                .stroke(egui::Stroke::new(1.0_f32, theme::border()))
                .corner_radius(theme::r(24))
                .inner_margin(egui::Margin::same(22))
                .show(ui, |ui| {
                    ui.set_width(ui.available_width());
                    ui.set_height(ui.available_height());
                    egui::ScrollArea::vertical().id_salt("wardrobe").auto_shrink([false; 2]).show(ui, |ui| {
                    ui.label(RichText::new(t("Garderoba")).font(theme::bold(26.0)).color(theme::strong()));
                    ui.add_space(6.0);

                    let Some(acc) = account.clone() else {
                        ui.label(RichText::new(t("Dodaj konto, żeby zobaczyć swoją postać.")).color(theme::muted()));
                        ui.add_space(8.0);
                        if theme::primary(ui, t("Dodaj konto"), vec2(160.0, 38.0)).clicked() {
                            self.go(View::Settings(SettingsPage::Accounts));
                        }
                        return;
                    };

                    ui.horizontal(|ui| {
                        skin::face(ui, &skin.skin, 44.0);
                        ui.vertical(|ui| {
                            ui.label(RichText::new(&acc.name).font(theme::semibold(17.0)).color(theme::strong()));
                            let kind = if acc.kind == AccountKind::Microsoft { "Microsoft" } else { "Offline" };
                            ui.label(RichText::new(kind).size(12.0).color(theme::muted()));
                        });
                    });

                    theme::section(ui, t("Skin"));
                    ui.horizontal(|ui| {
                        let mut slim = self.skin_slim_choice;
                        theme::segmented(ui, &mut slim, &[(false, t("Klasyczny")), (true, t("Smukły"))]);
                        self.skin_slim_choice = slim;
                    });
                    ui.add_space(4.0);
                    if theme::primary(ui, t("Zmień skina…"), vec2(ui.available_width(), 40.0)).clicked() {
                        if let Some(path) = rfd::FileDialog::new().add_filter("PNG", &["png"]).set_title(t("Wybierz skin")).pick_file() {
                            self.upload_new_skin(path, self.skin_slim_choice);
                        }
                    }
                    let note = if acc.kind == AccountKind::Microsoft {
                        t("Skin zostanie ustawiony na Twoim koncie Minecraft.")
                    } else {
                        t("Konto offline – skin widzisz tylko Ty.")
                    };
                    ui.label(RichText::new(note).size(12.0).color(theme::muted()));

                    theme::section(ui, t("Podgląd"));
                    let mut v: ModelView = self.wardrobe_model;
                    let rows: [(&str, &mut bool); 3] = [
                        (t("Animacja chodu"), &mut v.walk),
                        (t("Druga warstwa skina"), &mut v.overlay),
                        (t("Peleryna"), &mut v.cape),
                    ];
                    for (label, value) in rows {
                        ui.horizontal(|ui| {
                            ui.label(label);
                            ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                                theme::toggle(ui, value);
                            });
                        });
                    }
                    ui.label(t("Przybliżenie"));
                    ui.spacing_mut().slider_width = ui.available_width();
                    ui.add(egui::Slider::new(&mut v.zoom, 0.6..=2.2).show_value(false));
                    self.wardrobe_model = v;
                    ui.add_space(6.0);
                    if theme::secondary(ui, t("Resetuj widok")).clicked() {
                        self.wardrobe_model = ModelView { yaw: 0.5, ..Default::default() };
                    }
                    if skin.cape.is_none() {
                        ui.add_space(6.0);
                        ui.label(RichText::new(t("To konto nie ma peleryny.")).size(12.0).color(theme::dim()));
                    }
                    });
                });
        });
    }
}
