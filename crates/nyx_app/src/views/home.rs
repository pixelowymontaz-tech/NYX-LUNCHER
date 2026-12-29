use crate::app::{NyxApp, View};
use crate::skin;
use crate::i18n::t;
use crate::theme;
use eframe::egui::{self, pos2, vec2, Align2, Color32, Rect, RichText, Sense, UiBuilder};

impl NyxApp {
    /// Przesunięcie tła za kursorem (−1..1).
    pub fn parallax(&self, ctx: &egui::Context, rect: Rect) -> egui::Vec2 {
        if !self.settings.animations {
            return egui::Vec2::ZERO;
        }
        let target = ctx
            .pointer_hover_pos()
            .map(|p| (p - rect.center()) / (rect.size() * 0.5))
            .unwrap_or_default();
        let x = ctx.animate_value_with_time(egui::Id::new("px"), target.x.clamp(-1.0, 1.0), 0.6);
        let y = ctx.animate_value_with_time(egui::Id::new("py"), target.y.clamp(-1.0, 1.0), 0.6);
        vec2(x, y)
    }

    pub fn home_view(&mut self, ui: &mut egui::Ui) {
        // przy niskim oknie strona ma stałą wysokość i się przewija
        let view = ui.max_rect();
        let height = view.height().max(if self.instances.len() > 1 { 520.0 } else { 390.0 });
        self.home_model.wheel = height <= view.height() + 0.5;
        egui::ScrollArea::vertical().id_salt("home").auto_shrink([false; 2]).show(ui, |ui| {
            let (rect, _) = ui.allocate_exact_size(vec2(view.width(), height), Sense::hover());
            ui.allocate_new_ui(UiBuilder::new().max_rect(rect), |ui| self.home_content(ui));
        });
    }

    fn home_content(&mut self, ui: &mut egui::Ui) {
        let full = ui.max_rect();
        let time = ui.input(|i| i.time);
        let strip_h = if self.instances.len() > 1 { 150.0 } else { 0.0 };
        let hero = Rect::from_min_max(full.min, pos2(full.right(), full.bottom() - strip_h));

        let parallax = self.parallax(ui.ctx(), ui.ctx().screen_rect());
        if self.settings.starfield || self.settings.animations {
            crate::theme::animate(ui.ctx());
        }

        // ── postać 3D ──
        let account = self.accounts.selected().cloned();
        let skin = self.skin_for(account.as_ref());
        let model_h = (hero.height() * 0.84).min(540.0);
        let model_rect = Rect::from_center_size(
            pos2(hero.right() - hero.width() * 0.24, hero.center().y + hero.height() * 0.04) - parallax * 4.0,
            vec2(model_h * 0.62, model_h),
        );
        let mut view = self.home_model;
        ui.allocate_new_ui(UiBuilder::new().max_rect(model_rect), |ui| {
            skin::player_model(ui, model_rect.size(), &skin, &mut view);
        });
        self.home_model = view;
        if let Some(acc) = &account {
            let font = theme::semibold(13.5);
            let galley = ui.fonts(|f| f.layout_no_wrap(acc.name.clone(), font, Color32::WHITE));
            let tag = Rect::from_center_size(pos2(model_rect.center().x, model_rect.top() + 2.0), galley.size() + vec2(24.0, 10.0));
            ui.painter().rect_filled(tag, theme::r(20), theme::alpha(Color32::BLACK, 0.5));
            theme::stroke_rect(ui.painter(), tag, 20, egui::Stroke::new(1.0_f32, theme::alpha(Color32::WHITE, 0.1)));
            ui.painter().galley(tag.center() - galley.size() / 2.0, galley, Color32::WHITE);
        }

        // ── informacje ──
        let info = Rect::from_min_max(pos2(hero.left() + 48.0, hero.top() + 30.0), pos2(model_rect.left() - 20.0, hero.bottom() - 36.0));
        let selected = self.selected_instance().cloned();
        let sel_id = selected.as_ref().map(|i| i.id.clone());
        let task = self.shared().task.as_ref().filter(|t| t.instance.is_none() || t.instance == sel_id).map(|t| (t.stage.clone(), t.done, t.total));
        let running = self.shared().child.is_some();

        ui.allocate_new_ui(UiBuilder::new().max_rect(info).layout(egui::Layout::bottom_up(egui::Align::Min)), |ui| match &selected {
            None => {
                if theme::primary(ui, t("+  Utwórz instancję"), vec2(230.0, 50.0)).clicked() {
                    self.show_new_instance = true;
                    self.go(View::Versions);
                }
                ui.add_space(10.0);
                ui.label(RichText::new(t("Wybierz wersję Minecrafta – Nyx pobierze grę, Javę i biblioteki.")).size(15.0).color(theme::muted()));
                ui.label(RichText::new(t("Zacznijmy grać")).font(theme::bold(46.0)).color(theme::strong()));
                ui.label(RichText::new(t("Witaj w Nyx")).font(theme::semibold(14.0)).color(theme::accent_text()));
            }
            Some(inst) => {
                ui.horizontal(|ui| {
                    match &task {
                        Some((stage, done, total)) => {
                            ui.vertical(|ui| {
                                ui.set_width(320.0);
                                ui.horizontal(|ui| {
                                    ui.add(egui::Spinner::new().color(theme::accent()).size(16.0));
                                    ui.label(RichText::new(stage).font(theme::semibold(14.0)).color(theme::strong()));
                                    if *total > 0 {
                                        ui.label(RichText::new(format!("{}%", done * 100 / total)).color(theme::muted()));
                                    }
                                });
                                let f = (*total > 0).then(|| *done as f32 / *total as f32);
                                theme::progress(ui, f, 320.0, time);
                            });
                        }
                        None if running => {
                            if theme::primary(ui, t("■   Zatrzymaj"), vec2(220.0, 52.0)).clicked() {
                                self.kill_game();
                            }
                        }
                        None => {
                            if theme::primary(ui, t("▶   GRAJ"), vec2(220.0, 52.0)).clicked() {
                                self.launch(&inst.id);
                            }
                        }
                    }
                    ui.add_space(4.0);
                    self.second_button(ui, &inst.id);
                    if theme::icon_button(ui, "📁", false, t("Otwórz folder")).clicked() {
                        let _ = open::that(&inst.dir);
                    }
                    if theme::icon_button(ui, "ℹ", false, t("Szczegóły instancji")).clicked() {
                        self.go(View::Instance(inst.id.clone()));
                    }
                });
                ui.add_space(14.0);
                ui.horizontal(|ui| {
                    theme::chip(ui, &inst.mc_version, theme::hash_color(&inst.mc_version));
                    theme::chip(ui, &inst.loader.label(), theme::accent());
                    theme::chip(ui, &format!("⏱ {}", super::play_time(inst.play_time_secs)), theme::muted());
                });
                ui.add_space(2.0);
                let size = if info.width() < 480.0 { 34.0 } else { 46.0 };
                ui.add(egui::Label::new(RichText::new(&inst.name).font(theme::bold(size)).color(theme::strong())).truncate());
                let label = if inst.last_played.is_some() { t("Ostatnio grane") } else { t("Gotowe do gry") };
                ui.label(RichText::new(label).font(theme::semibold(14.0)).color(theme::accent_text()));
            }
        });

        // ── pasek instancji ──
        if strip_h > 0.0 {
            let strip = Rect::from_min_max(pos2(full.left() + 48.0, hero.bottom() + 6.0), pos2(full.right() - 48.0, full.bottom() - 16.0));
            let selected_id = selected.as_ref().map(|s| s.id.clone());
            let list: Vec<_> = self.instances.iter().take(8).cloned().collect();
            ui.allocate_new_ui(UiBuilder::new().max_rect(strip), |ui| {
                ui.horizontal(|ui| {
                    ui.label(RichText::new(t("Twoje instancje")).font(theme::semibold(14.5)).color(theme::strong()));
                    ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                        if ui.add(egui::Button::new(RichText::new(t("Wszystkie")).color(theme::muted())).frame(false)).clicked() {
                            self.go(View::Versions);
                        }
                    });
                });
                egui::ScrollArea::horizontal().show(ui, |ui| {
                    ui.horizontal(|ui| {
                        for inst in list {
                            let active = Some(&inst.id) == selected_id.as_ref();
                            let (rect, resp) = ui.allocate_exact_size(vec2(248.0, 88.0), Sense::click());
                            let hover = ui.ctx().animate_bool_with_time(resp.id, resp.hovered(), 0.12);
                            let lift = theme::spring(ui.ctx(), resp.id.with("lift"), if resp.hovered() { 1.0 } else { 0.0 });
                            let rect = rect.translate(vec2(0.0, 3.0 - 3.0 * lift));
                            let p = ui.painter();
                            p.rect_filled(rect, theme::r(18), theme::lerp(theme::card(), theme::card_hi(), hover));
                            let stroke = if active { egui::Stroke::new(1.5_f32, theme::accent()) } else { egui::Stroke::new(1.0_f32, theme::border()) };
                            theme::stroke_rect(p, rect, 18, stroke);
                            let thumb = Rect::from_min_size(rect.min + vec2(10.0, 10.0), vec2(68.0, rect.height() - 20.0));
                            crate::scenes::paint(ui.ctx(), p, thumb, theme::r(12), &inst.id, Color32::WHITE);
                            // tekst nie wychodzi poza kafelek
                            let p = &p.with_clip_rect(p.clip_rect().intersect(rect.shrink(8.0)));
                            p.text(rect.min + vec2(90.0, 22.0), Align2::LEFT_CENTER, &inst.name, theme::semibold(14.0), theme::strong());
                            p.text(rect.min + vec2(90.0, 44.0), Align2::LEFT_CENTER, format!("{}  ·  {}", inst.mc_version, inst.loader.label()), egui::FontId::proportional(12.0), theme::muted());
                            p.text(rect.min + vec2(90.0, 63.0), Align2::LEFT_CENTER, super::ago(inst.last_played), egui::FontId::proportional(11.0), theme::dim());
                            if hover > 0.01 {
                                let c = pos2(rect.right() - 26.0, rect.center().y);
                                p.circle_filled(c, 15.0, theme::alpha(theme::accent(), hover));
                                p.text(c + vec2(1.0, 0.0), Align2::CENTER_CENTER, "▶", egui::FontId::proportional(12.0), theme::alpha(theme::on(theme::accent()), hover));
                            }
                            let resp = resp.on_hover_cursor(egui::CursorIcon::PointingHand).on_hover_text(t("Kliknij – wybierz, dwuklik – graj"));
                            if resp.double_clicked() {
                                self.launch(&inst.id);
                            } else if resp.clicked() {
                                self.select_instance(&inst.id);
                            }
                            ui.add_space(4.0);
                        }
                    });
                });
            });
        }
    }

    /// Przycisk „drugi Minecraft” (konto offline) z okienkiem na nick.
    fn second_button(&mut self, ui: &mut egui::Ui, inst_id: &str) {
        let (running, starting) = {
            let s = self.shared();
            (s.second.is_some(), s.second_starting)
        };
        let popup = ui.make_persistent_id("second_mc");
        let resp = theme::icon_button(ui, "👥", running, t("Drugi Minecraft (non-premium)"));
        if resp.clicked() {
            ui.memory_mut(|m| m.toggle_popup(popup));
        }
        let mut go = false;
        let mut stop = false;
        egui::popup_below_widget(ui, popup, &resp, egui::PopupCloseBehavior::CloseOnClickOutside, |ui| {
            ui.set_min_width(260.0);
            ui.add_space(4.0);
            ui.label(RichText::new(t("DRUGI MINECRAFT")).font(theme::semibold(11.0)).color(theme::dim()));
            ui.label(RichText::new(t("Uruchamia drugą grę na koncie offline – obok tej, w którą grasz.")).size(12.0).color(theme::muted()));
            ui.add_space(6.0);
            if running {
                ui.label(RichText::new(format!("{} {}", t("Gra jako"), self.settings.second_nick)).font(theme::semibold(13.0)).color(theme::OK));
                ui.add_space(4.0);
                if ui.button(t("■  Zamknij drugą grę")).clicked() {
                    stop = true;
                }
            } else if starting {
                ui.horizontal(|ui| {
                    ui.add(egui::Spinner::new().color(theme::accent()));
                    ui.label(t("Uruchamianie…"));
                });
            } else {
                theme::text_field(ui, &mut self.settings.second_nick, t("Nick"), 240.0);
                ui.add_space(6.0);
                if ui.button(t("▶  Uruchom drugą grę")).clicked() {
                    go = true;
                }
                ui.add_space(4.0);
                ui.label(RichText::new(t("Działa w singlu, na LAN i serwerach bez weryfikacji (non-premium). Każda gra zajmuje osobno RAM.")).size(11.0).color(theme::dim()));
            }
            ui.add_space(4.0);
        });
        if go {
            ui.memory_mut(|m| m.close_popup());
            self.launch_second(inst_id);
        }
        if stop {
            self.kill_second();
        }
    }
}
