use crate::app::{NyxApp, View};
use crate::i18n::t;
use crate::theme;
use eframe::egui::{self, pos2, vec2, Align2, Color32, Rect, RichText, Sense};
use nyx_core::instance::{self, Instance, Loader};

/// Dwie nachodzące na siebie kartki – kopiowanie.
fn copy_icon(p: &egui::Painter, c: egui::Pos2, color: Color32) {
    let s = egui::Stroke::new(1.5_f32, color);
    let front = Rect::from_min_size(c + vec2(-3.0, -3.0), vec2(9.0, 9.0));
    p.rect_stroke(front, theme::r(2), s, egui::StrokeKind::Middle);
    let back = c + vec2(-6.0, -6.0);
    p.line(vec![back + vec2(0.0, 8.0), back, back + vec2(8.0, 0.0)], s);
}

fn file_size(bytes: u64) -> String {
    let mb = bytes as f64 / 1024.0 / 1024.0;
    if mb >= 1024.0 {
        format!("{:.1} GB", mb / 1024.0)
    } else if mb >= 10.0 {
        format!("{mb:.0} MB")
    } else {
        format!("{mb:.1} MB")
    }
}

impl NyxApp {
    pub fn versions_view(&mut self, ui: &mut egui::Ui) {
        crate::app::scroll_page(ui, "versions", |ui| {
            ui.horizontal(|ui| {
                ui.vertical(|ui| theme::page_title(ui, t("Wersje"), t("Twoje instancje – każda z własnymi modami i światami.")));
                ui.with_layout(egui::Layout::right_to_left(egui::Align::TOP), |ui| {
                    if theme::secondary(ui, t("⬇  Importuj")).on_hover_text(t("Z Modrinth App lub oficjalnego launchera")).clicked() {
                        self.ext_profiles = None;
                        self.onb_profile = None;
                        self.show_import = true;
                    }
                    theme::text_field(ui, &mut self.version_filter, t("🔍  Szukaj…"), (ui.available_width() - 20.0).clamp(90.0, 200.0));
                });
            });

            let filter = self.version_filter.to_lowercase();
            let list: Vec<Instance> = self
                .instances
                .iter()
                .filter(|i| filter.is_empty() || i.name.to_lowercase().contains(&filter) || i.mc_version.contains(&filter))
                .cloned()
                .collect();
            let selected = self.selected_instance().map(|i| i.id.clone());
            let busy = self.shared().busy();

            {
                let card = vec2(250.0, 204.0);
                let cols = ((ui.available_width() + 14.0) / (card.x + 14.0)).floor().max(1.0) as usize;
                let width = (ui.available_width() - 14.0 * (cols as f32 - 1.0)) / cols as f32;
                let card = vec2(width, card.y);

                let mut items: Vec<Option<Instance>> = vec![None];
                items.extend(list.into_iter().map(Some));
                for row in items.chunks(cols) {
                    ui.horizontal(|ui| {
                        ui.spacing_mut().item_spacing.x = 14.0;
                        for item in row {
                            match item {
                                None => self.new_card(ui, card),
                                Some(inst) => self.instance_card(ui, inst, card, selected.as_deref() == Some(inst.id.as_str()), busy),
                            }
                        }
                    });
                    ui.add_space(14.0);
                }
            }
        });
        self.new_instance_modal(ui.ctx());
        self.import_modal(ui.ctx());
    }

    fn import_modal(&mut self, ctx: &egui::Context) {
        if !self.show_import {
            return;
        }
        let profiles = self.external_profiles().to_vec();
        let releases: Vec<String> = self.shared().versions.clone().unwrap_or_default().into_iter().filter(|v| v.is_release()).map(|v| v.id).collect();
        if self.onb_version.is_empty() {
            if let Some(v) = releases.first() {
                self.onb_version = v.clone();
            }
        }
        let modal = egui::Modal::new(egui::Id::new("import")).frame(theme::card_frame().fill(theme::surface()).corner_radius(theme::r(24)).inner_margin(egui::Margin::same(26)));
        let response = modal.show(ctx, |ui| crate::app::modal_body(ui, 480.0, |ui| {
            ui.label(RichText::new(t("Importuj instancję")).font(theme::bold(22.0)).color(theme::strong()));
            ui.label(RichText::new(t("Mody zostaną rozpoznane i zainstalowane w wersjach pasujących do wybranej wersji – np. z 1.21.8 na 1.21.11.")).color(theme::muted()));
            ui.add_space(12.0);
            if profiles.is_empty() {
                ui.label(RichText::new(t("Nie znaleziono innych launcherów.")).color(theme::dim()));
            }
            egui::ScrollArea::vertical().max_height(240.0).show(ui, |ui| {
                for (i, prof) in profiles.iter().enumerate() {
                    let on = self.onb_profile == Some(i);
                    let (rect, resp) = ui.allocate_exact_size(vec2(ui.available_width(), 52.0), Sense::click());
                    let h = ui.ctx().animate_bool_with_time(resp.id, resp.hovered(), 0.1);
                    let p = ui.painter();
                    p.rect_filled(rect, theme::r(12), if on { theme::alpha(theme::accent(), 0.12) } else { theme::lerp(theme::card(), theme::card_hi(), h) });
                    theme::stroke_rect(p, rect, 12, egui::Stroke::new(1.0_f32, if on { theme::alpha(theme::accent(), 0.6) } else { theme::border() }));
                    p.text(rect.left_center() + vec2(16.0, -9.0), Align2::LEFT_CENTER, &prof.name, theme::semibold(14.0), theme::strong());
                    p.text(rect.left_center() + vec2(16.0, 10.0), Align2::LEFT_CENTER, format!("{} · {} {}", prof.source, prof.mods, t("modów")), egui::FontId::proportional(11.5), theme::muted());
                    if resp.on_hover_cursor(egui::CursorIcon::PointingHand).clicked() {
                        self.onb_profile = Some(i);
                    }
                    ui.add_space(4.0);
                }
            });
            ui.add_space(8.0);
            ui.horizontal(|ui| {
                ui.label(RichText::new(t("Docelowa wersja")).font(theme::semibold(13.5)));
                egui::ComboBox::from_id_salt("imp_ver").selected_text(self.onb_version.clone()).height(300.0).show_ui(ui, |ui| {
                    for v in &releases {
                        ui.selectable_value(&mut self.onb_version, v.clone(), v);
                    }
                });
            });
            ui.horizontal(|ui| {
                theme::toggle(ui, &mut self.import_worlds);
                ui.label(t("Przenieś też światy"));
            });
            ui.add_space(14.0);
            ui.horizontal(|ui| {
                let ready = self.onb_profile.is_some();
                if ui.add_enabled_ui(ready, |ui| theme::primary(ui, t("Importuj"), vec2(130.0, 40.0))).inner.clicked() {
                    if let Some(profile) = self.onb_profile.and_then(|i| profiles.get(i).cloned()) {
                        let fabric = self.shared().fabric_loaders.first().cloned();
                        self.start_import(profile, self.onb_version.clone(), fabric, self.import_worlds);
                        self.show_import = false;
                    }
                }
                if theme::secondary(ui, t("Anuluj")).clicked() {
                    self.show_import = false;
                }
            });
        }));
        if response.should_close() {
            self.show_import = false;
        }
    }

    fn new_card(&mut self, ui: &mut egui::Ui, size: egui::Vec2) {
        let (rect, resp) = ui.allocate_exact_size(size, Sense::click());
        let hover = ui.ctx().animate_bool_with_time(resp.id, resp.hovered(), 0.12);
        let p = ui.painter();
        p.rect_filled(rect, theme::r(20), theme::hover_fill(hover));
        let stroke = egui::Stroke::new(1.5_f32, theme::lerp(theme::alpha(theme::muted(), 0.45), theme::accent(), hover));
        // przerywana ramka z zaokrąglonymi rogami
        let r = rect.shrink(1.0);
        let rad = theme::r(20).nw as f32;
        let mut path = Vec::with_capacity(41);
        for (i, c) in [
            pos2(r.right() - rad, r.top() + rad),
            pos2(r.right() - rad, r.bottom() - rad),
            pos2(r.left() + rad, r.bottom() - rad),
            pos2(r.left() + rad, r.top() + rad),
        ]
        .into_iter()
        .enumerate()
        {
            for k in 0..=9 {
                let a = (i as f32 - 1.0 + k as f32 / 9.0) * std::f32::consts::FRAC_PI_2;
                path.push(c + vec2(a.cos(), a.sin()) * rad);
            }
        }
        path.push(path[0]);
        p.extend(egui::Shape::dashed_line(&path, stroke, 6.0, 5.0));
        p.circle_filled(rect.center() - vec2(0.0, 14.0), 20.0, theme::alpha(theme::accent(), 0.15 + 0.2 * hover));
        p.text(rect.center() - vec2(0.0, 14.0), Align2::CENTER_CENTER, "+", theme::bold(20.0), theme::accent_text());
        p.text(rect.center() + vec2(0.0, 24.0), Align2::CENTER_CENTER, t("Nowa instancja"), theme::semibold(14.0), theme::strong());
        if resp.on_hover_cursor(egui::CursorIcon::PointingHand).clicked() {
            self.show_new_instance = true;
        }
    }

    fn instance_card(&mut self, ui: &mut egui::Ui, inst: &Instance, size: egui::Vec2, selected: bool, busy: bool) {
        let (rect, resp) = ui.allocate_exact_size(size, Sense::click());
        let hover = ui.ctx().animate_bool_with_time(resp.id, resp.hovered(), 0.12);
        let rect = rect.translate(vec2(0.0, -4.0 * theme::spring(ui.ctx(), resp.id.with("lift"), if resp.hovered() { 1.0 } else { 0.0 })));
        let p = ui.painter();

        p.rect_filled(rect, theme::r(20), theme::lerp(theme::card(), theme::card_hi(), hover));
        // okładka: krajobraz tej instancji
        let head = Rect::from_min_size(rect.min, vec2(rect.width(), 112.0));
        let rad = theme::r(20).nw;
        let top_only = egui::CornerRadius { nw: rad, ne: rad, sw: 0, se: 0 };
        let dim = 0.86 + 0.14 * hover;
        crate::scenes::paint(ui.ctx(), p, head, top_only, &inst.id, theme::lerp(Color32::BLACK, Color32::WHITE, dim));
        // przyciemnienie pod napisem
        let shade = Rect::from_min_max(pos2(head.left(), head.bottom() - 62.0), head.max);
        let mut mesh = egui::Mesh::default();
        for (pos, a) in [(shade.left_top(), 0.0), (shade.right_top(), 0.0), (shade.right_bottom(), 0.62), (shade.left_bottom(), 0.62)] {
            mesh.colored_vertex(pos, theme::alpha(Color32::BLACK, a));
        }
        mesh.add_triangle(0, 1, 2);
        mesh.add_triangle(0, 2, 3);
        p.add(egui::Shape::mesh(mesh));
        p.text(head.left_bottom() + vec2(16.0, -10.0), Align2::LEFT_BOTTOM, &inst.mc_version, theme::bold(28.0), Color32::WHITE);
        if selected {
            let font = theme::semibold(11.0);
            let galley = p.layout_no_wrap(format!("★  {}", t("Wybrana")), font, Color32::WHITE);
            let pill = Rect::from_min_size(head.min + vec2(12.0, 12.0), galley.size() + vec2(18.0, 8.0));
            p.rect_filled(pill, theme::r(99), theme::alpha(Color32::BLACK, 0.5));
            p.galley(pill.center() - galley.size() / 2.0, galley, Color32::WHITE);
        }

        // napisy nie wchodzą pod przycisk graj
        let texts = p.with_clip_rect(p.clip_rect().intersect(Rect::from_min_max(rect.min, pos2(rect.right() - 62.0, rect.bottom()))));
        texts.text(rect.min + vec2(16.0, 133.0), Align2::LEFT_CENTER, &inst.name, theme::semibold(15.0), theme::strong());
        texts.text(rect.min + vec2(16.0, 157.0), Align2::LEFT_CENTER, inst.loader.label(), egui::FontId::proportional(12.5), theme::muted());
        texts.text(
            rect.min + vec2(16.0, 178.0),
            Align2::LEFT_CENTER,
            format!("{}  ·  {}", super::ago(inst.last_played), super::play_time(inst.play_time_secs)),
            egui::FontId::proportional(11.5),
            theme::dim(),
        );
        let stroke = if selected { egui::Stroke::new(1.5_f32, theme::accent()) } else { egui::Stroke::new(1.0_f32, theme::lerp(theme::border(), theme::accent(), hover * 0.6)) };
        theme::stroke_rect(p, rect, 20, stroke);

        // przyciski: graj, kopiuj, więcej
        let play = Rect::from_center_size(pos2(rect.right() - 36.0, rect.top() + 158.0), vec2(42.0, 42.0));
        let play_resp = ui.interact(play, resp.id.with("play"), Sense::click()).on_hover_text(t("Graj")).on_hover_cursor(egui::CursorIcon::PointingHand);
        let ph = ui.ctx().animate_bool_with_time(play_resp.id, play_resp.hovered(), 0.1);
        let fill = if busy { theme::alpha(theme::muted(), 0.12) } else { theme::lerp(theme::alpha(theme::accent(), 0.16), theme::lerp(theme::accent(), Color32::WHITE, 0.12 * ph), hover) };
        p.rect_filled(play, theme::r(21), fill);
        let icon = if busy { theme::dim() } else { theme::lerp(theme::accent_text(), theme::on(theme::accent()), hover) };
        let c = play.center() + vec2(1.5, 0.0);
        p.add(egui::Shape::convex_polygon(vec![c + vec2(-5.0, -7.0), c + vec2(7.0, 0.0), c + vec2(-5.0, 7.0)], icon, egui::Stroke::NONE));

        let glass = |n: f32, id: &str, tip: &str, draw: &dyn Fn(&egui::Painter, egui::Pos2, Color32)| {
            let r = Rect::from_center_size(pos2(rect.right() - 27.0 - 36.0 * n, rect.top() + 27.0), vec2(30.0, 30.0));
            let b = ui.interact(r, resp.id.with(id), Sense::click()).on_hover_text(tip).on_hover_cursor(egui::CursorIcon::PointingHand);
            let h = ui.ctx().animate_bool_with_time(b.id, b.hovered(), 0.1);
            p.rect_filled(r, theme::r(15), theme::alpha(Color32::BLACK, 0.4 + 0.3 * h));
            draw(p, r.center(), theme::alpha(Color32::WHITE, 0.75 + 0.25 * h));
            b
        };
        let more = glass(0.0, "more", t("Więcej"), &|p, c, col| {
            for x in [-5.0, 0.0, 5.0] {
                p.circle_filled(c + vec2(x, 0.0), 1.7, col);
            }
        });
        let copy = glass(1.0, "copy", t("Kopiuj instancję"), &copy_icon);
        let open_menu = more.clicked() || resp.secondary_clicked();

        let popup = resp.id.with("menu");
        if open_menu {
            ui.memory_mut(|m| m.toggle_popup(popup));
        }
        let mut open_details = None;
        egui::popup_below_widget(ui, popup, &more, egui::PopupCloseBehavior::CloseOnClick, |ui| {
            ui.set_min_width(190.0);
            let mut item = |label: &str, enabled: bool| {
                let b = egui::Button::new(RichText::new(label).size(13.5)).frame(false).min_size(vec2(180.0, 28.0));
                ui.add_enabled(enabled, b).on_hover_cursor(egui::CursorIcon::PointingHand).clicked()
            };
            if item(t("Graj"), !busy) {
                self.launch(&inst.id);
            }
            if item(t("Wybierz"), !selected) {
                self.select_instance(&inst.id);
            }
            if item(t("Kopiuj instancję"), !busy) {
                self.ask_copy(inst);
            }
            if item(t("Otwórz folder"), true) {
                let _ = open::that(&inst.dir);
            }
            if item(t("Zarządzaj"), true) {
                open_details = Some(1);
            }
        });
        if copy.clicked() {
            self.ask_copy(inst);
        } else if play_resp.clicked() {
            if !busy {
                self.launch(&inst.id);
            }
        } else if resp.on_hover_cursor(egui::CursorIcon::PointingHand).clicked() {
            open_details = Some(0);
        }
        if let Some(tab) = open_details {
            self.rename = inst.name.clone();
            self.instance_tab = tab;
            self.go(View::Instance(inst.id.clone()));
        }
    }

    /// Okienko „Kopiuj instancję”.
    pub fn copy_modal(&mut self, ctx: &egui::Context) {
        let Some(mut d) = self.copy.take() else { return };
        let (playing, busy) = {
            let s = self.shared();
            (s.child.is_some() || s.second.is_some(), s.busy())
        };
        let size = *d.size.lock().unwrap();
        let (mut keep, mut start) = (true, false);
        let modal = egui::Modal::new(egui::Id::new("copy_instance")).frame(theme::card_frame().fill(theme::surface()).corner_radius(theme::r(24)).inner_margin(egui::Margin::same(26)));
        let response = modal.show(ctx, |ui| {
            crate::app::modal_body(ui, 440.0, |ui| {
                ui.label(RichText::new(t("Kopiuj instancję")).font(theme::bold(22.0)).color(theme::strong()));
                ui.label(RichText::new(t("Kopia ma te same mody, paczki i ustawienia. Oryginał zostaje bez zmian.")).color(theme::muted()));
                ui.add_space(12.0);
                ui.label(RichText::new(t("Nazwa kopii")).font(theme::semibold(13.0)));
                theme::text_field(ui, &mut d.name, &d.inst.name, ui.available_width() - 20.0);
                ui.add_space(10.0);
                ui.horizontal(|ui| {
                    theme::toggle(ui, &mut d.worlds);
                    ui.label(t("Skopiuj też światy"));
                    if let Some((_, worlds)) = size {
                        ui.label(RichText::new(file_size(worlds)).color(theme::dim()));
                    }
                });
                ui.add_space(6.0);
                let info = match size {
                    Some((base, worlds)) => format!("{} {}", t("Kopia zajmie:"), file_size(base + if d.worlds { worlds } else { 0 })),
                    None => t("Liczę rozmiar…").to_string(),
                };
                ui.label(RichText::new(info).size(12.5).color(theme::muted()));
                let blocked = d.worlds && playing;
                if blocked {
                    ui.label(RichText::new(t("Gra jest włączona. Zamknij ją albo kopiuj bez światów, żeby świat się nie zepsuł.")).size(12.5).color(theme::WARN));
                }
                ui.add_space(16.0);
                ui.horizontal(|ui| {
                    let ready = !busy && !blocked && !d.name.trim().is_empty();
                    start = ui.add_enabled_ui(ready, |ui| theme::primary(ui, t("Kopiuj"), vec2(130.0, 40.0))).inner.clicked() && ready;
                    if theme::secondary(ui, t("Anuluj")).clicked() {
                        keep = false;
                    }
                });
            })
        });
        if start {
            self.start_copy(d.inst, d.name, d.worlds);
        } else if keep && !response.should_close() {
            self.copy = Some(d);
        }
    }

    pub fn new_instance_modal(&mut self, ctx: &egui::Context) {
        if !self.show_new_instance {
            return;
        }
        let (versions, loaders) = {
            let s = self.shared();
            (s.versions.clone(), s.fabric_loaders.clone())
        };
        let modal = egui::Modal::new(egui::Id::new("new_instance")).frame(theme::card_frame().fill(theme::surface()).corner_radius(theme::r(24)).inner_margin(egui::Margin::same(26)));
        let response = modal.show(ctx, |ui| crate::app::modal_body(ui, 440.0, |ui| {
            ui.label(RichText::new(t("Nowa instancja")).font(theme::bold(22.0)).color(theme::strong()));
            ui.label(RichText::new(t("Wybierz wersję i loader. Pobieranie zacznie się przy pierwszym uruchomieniu.")).color(theme::muted()));
            ui.add_space(12.0);

            let Some(versions) = versions else {
                ui.horizontal(|ui| {
                    ui.spinner();
                    ui.label(t("Pobieranie listy wersji…"));
                });
                return;
            };
            if self.new_version.is_empty() {
                if let Some(v) = versions.iter().find(|v| v.is_release()) {
                    self.new_version = v.id.clone();
                }
            }
            if self.new_fabric_version.is_empty() {
                if let Some(l) = loaders.first() {
                    self.new_fabric_version = l.clone();
                }
            }

            ui.label(RichText::new(t("Nazwa")).font(theme::semibold(13.0)));
            let hint = self.new_version.clone();
            theme::text_field(ui, &mut self.new_name, &hint, ui.available_width() - 20.0);
            ui.add_space(6.0);

            ui.label(RichText::new(t("Wersja Minecrafta")).font(theme::semibold(13.0)));
            ui.horizontal(|ui| {
                egui::ComboBox::from_id_salt("mcver")
                    .selected_text(&self.new_version)
                    .width(200.0)
                    .height(320.0)
                    .show_ui(ui, |ui| {
                        for v in versions.iter().filter(|v| self.show_snapshots || v.is_release()) {
                            ui.selectable_value(&mut self.new_version, v.id.clone(), &v.id);
                        }
                    });
                theme::toggle(ui, &mut self.show_snapshots);
                ui.label(RichText::new(t("snapshoty")).color(theme::muted()));
            });
            ui.add_space(6.0);

            ui.label(RichText::new(t("Loader")).font(theme::semibold(13.0)));
            ui.horizontal(|ui| {
                theme::segmented(ui, &mut self.new_fabric, &[(false, t("Vanilla")), (true, t("Fabric"))]);
                if self.new_fabric {
                    egui::ComboBox::from_id_salt("fabricver").selected_text(&self.new_fabric_version).show_ui(ui, |ui| {
                        for l in &loaders {
                            ui.selectable_value(&mut self.new_fabric_version, l.clone(), l);
                        }
                    });
                }
            });

            ui.add_space(18.0);
            ui.horizontal(|ui| {
                if theme::primary(ui, t("Utwórz"), vec2(130.0, 40.0)).clicked() {
                    let name = if self.new_name.trim().is_empty() { self.new_version.clone() } else { self.new_name.clone() };
                    let loader = if self.new_fabric { Loader::Fabric { version: self.new_fabric_version.clone() } } else { Loader::Vanilla };
                    match instance::create(&self.paths, &name, &self.new_version, loader) {
                        Ok(inst) => {
                            self.select_instance(&inst.id);
                            self.notify(format!("Utworzono {}", inst.name), false);
                            self.new_name.clear();
                            self.show_new_instance = false;
                            self.reload_instances();
                        }
                        Err(e) => self.notify(format!("{e:#}"), true),
                    }
                }
                if theme::secondary(ui, t("Anuluj")).clicked() {
                    self.show_new_instance = false;
                }
            });
        }));
        if response.should_close() {
            self.show_new_instance = false;
        }
    }

    // ───────────── szczegóły instancji ─────────────

    pub fn instance_view(&mut self, ui: &mut egui::Ui, id: &str) {
        let Some(inst) = self.instance(id).cloned() else {
            self.go(View::Versions);
            return;
        };
        let busy = self.shared().busy();
        let color = theme::hash_color(&inst.mc_version);
        let tab_now = self.instance_tab;
        egui::ScrollArea::vertical().id_salt(("instance", id, tab_now)).auto_shrink([false; 2]).show(ui, |ui| {
            // baner z krajobrazem instancji, przewija się razem ze stroną
            let banner = Rect::from_min_size(ui.max_rect().min, vec2(ui.max_rect().width(), 230.0));
            crate::scenes::paint_faded(ui.ctx(), ui.painter(), banner, &inst.id, if theme::palette().light { 0.4 } else { 0.6 });
            crate::app::page(ui, |ui| self.instance_page(ui, &inst, color, busy));
        });
    }

    fn instance_page(&mut self, ui: &mut egui::Ui, inst: &Instance, color: Color32, busy: bool) {
        if theme::secondary(ui, t("‹  Wersje")).clicked() {
            self.go(View::Versions);
        }
        ui.add_space(26.0);
        ui.horizontal(|ui| {
            ui.vertical(|ui| {
                ui.set_max_width((ui.available_width() - 270.0).max(180.0));
                ui.add(egui::Label::new(RichText::new(&inst.name).font(theme::bold(34.0)).color(theme::strong())).truncate());
                ui.horizontal(|ui| {
                    theme::chip(ui, &inst.mc_version, color);
                    theme::chip(ui, &inst.loader.label(), theme::accent());
                    theme::chip(ui, &format!("⏱ {}", super::play_time(inst.play_time_secs)), theme::muted());
                });
            });
            ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                ui.add_enabled_ui(!busy, |ui| {
                    if theme::primary(ui, t("▶   GRAJ"), vec2(150.0, 46.0)).clicked() {
                        self.launch(&inst.id);
                    }
                });
                if theme::icon_button(ui, "📁", false, t("Folder")).clicked() {
                    let _ = open::that(&inst.dir);
                }
                let copy = theme::icon_button(ui, "", false, t("Kopiuj instancję"));
                copy_icon(ui.painter(), copy.rect.center(), if copy.hovered() { theme::strong() } else { theme::muted() });
                if copy.clicked() {
                    self.ask_copy(inst);
                }
            });
        });
        ui.add_space(18.0);

        let mut tab = self.instance_tab;
        theme::segmented(ui, &mut tab, &[(0u8, t("Mody")), (2, t("Paczki zasobów")), (1, t("Zarządzaj"))]);
        self.instance_tab = tab;
        ui.add_space(10.0);

        match tab {
            0 => self.instance_mods(ui, inst),
            2 => self.instance_packs(ui, inst),
            _ => self.instance_manage(ui, inst),
        }
    }

    fn instance_mods(&mut self, ui: &mut egui::Ui, inst: &Instance) {
        if inst.loader.modrinth_name().is_none() {
            theme::panel(ui, |ui| {
                ui.set_width(ui.available_width());
                ui.label(RichText::new(t("To jest instancja Vanilla")).font(theme::semibold(15.0)).color(theme::strong()));
                ui.label(RichText::new(t("Mody wymagają Fabric. Utwórz instancję z Fabric na stronie Wersje.")).color(theme::muted()));
            });
            return;
        }
        ui.horizontal(|ui| {
            let count = self.installed_mods(inst).len();
            ui.label(RichText::new(format!("{count} modów")).font(theme::semibold(14.0)).color(theme::strong()));
            ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                if theme::primary(ui, t("+  Dodaj mody"), vec2(140.0, 34.0)).clicked() {
                    self.mods_instance = Some(inst.id.clone());
                    self.go(View::Browse);
                }
                if theme::secondary(ui, t("Folder modów")).clicked() {
                    let _ = std::fs::create_dir_all(inst.mods_dir());
                    let _ = open::that(inst.mods_dir());
                }
            });
        });
        ui.add_space(6.0);

        let mods = self.installed_mods(inst).to_vec();
        let mut changed = false;
        {
            if mods.is_empty() {
                ui.add_space(20.0);
                ui.label(RichText::new(t("Brak modów. Kliknij „Dodaj mody”.")).color(theme::muted()));
            }
            for m in &mods {
                egui::Frame::new()
                    .fill(theme::card())
                    .stroke(egui::Stroke::new(1.0_f32, theme::border()))
                    .corner_radius(theme::r(16))
                    .inner_margin(egui::Margin::symmetric(16, 10))
                    .show(ui, |ui| {
                        ui.set_width(ui.available_width());
                        ui.horizontal(|ui| {
                            let file = m.file_name.trim_end_matches(".disabled").trim_end_matches(".jar");
                            let meta = crate::modicons::get(ui.ctx(), &inst.mods_dir().join(&m.file_name));
                            let info = meta.clone().flatten();
                            let c = if m.enabled { theme::strong() } else { theme::dim() };
                            // ikona moda (z jego pliku .jar) albo litera, gdy jej nie ma
                            let (icon_rect, _) = ui.allocate_exact_size(vec2(38.0, 38.0), Sense::hover());
                            let tint = if m.enabled { Color32::WHITE } else { Color32::from_white_alpha(90) };
                            match info.as_ref().and_then(|i| i.icon.clone()) {
                                Some((uri, bytes)) => {
                                    egui::Image::from_bytes(uri, bytes)
                                        .texture_options(egui::TextureOptions {
                                            magnification: egui::TextureFilter::Nearest,
                                            minification: egui::TextureFilter::Linear,
                                            ..Default::default()
                                        })
                                        .corner_radius(theme::r(9))
                                        .tint(tint)
                                        .paint_at(ui, icon_rect);
                                }
                                None => {
                                    ui.painter().rect_filled(icon_rect, theme::r(9), theme::border());
                                    if meta.is_some() {
                                        let letter = info.as_ref().map(|i| i.name.as_str()).filter(|n| !n.is_empty()).unwrap_or(file);
                                        let letter: String = letter.chars().next().map(|ch| ch.to_uppercase().collect()).unwrap_or_default();
                                        ui.painter().text(icon_rect.center(), Align2::CENTER_CENTER, letter, theme::semibold(16.0), theme::muted());
                                    }
                                }
                            }
                            ui.add_space(6.0);
                            let name = info.as_ref().map(|i| i.name.clone()).filter(|n| !n.is_empty()).unwrap_or_else(|| file.to_string());
                            let sub = match info.as_ref().map(|i| i.version.clone()).filter(|v| !v.is_empty() && !v.contains("${")) {
                                Some(v) => format!("{v}  ·  {file}"),
                                None => file.to_string(),
                            };
                            let resp = ui
                                .vertical(|ui| {
                                    ui.add_space(1.0);
                                    ui.label(RichText::new(name).font(theme::semibold(13.5)).color(c));
                                    ui.add(egui::Label::new(RichText::new(sub).size(11.0).color(theme::dim())).truncate());
                                })
                                .response;
                            if let Some(d) = info.as_ref().map(|i| i.description.clone()).filter(|d| !d.is_empty()) {
                                resp.on_hover_text(d);
                            }
                            ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                                if theme::icon_button(ui, "🗑", false, t("Usuń")).clicked() {
                                    if nyx_core::nyxmod::is_nyx_file(&m.file_name) {
                                        self.set_nyx_mod(inst, false);
                                    } else {
                                        let _ = instance::delete_mod(inst, m);
                                    }
                                    changed = true;
                                }
                                let mut on = m.enabled;
                                if theme::toggle(ui, &mut on).changed() {
                                    if nyx_core::nyxmod::is_nyx_file(&m.file_name) {
                                        self.set_nyx_mod(inst, !m.enabled);
                                    } else {
                                        let _ = instance::toggle_mod(inst, m);
                                    }
                                    changed = true;
                                }
                            });
                        });
                    });
                ui.add_space(4.0);
            }
        }
        if changed {
            self.mods_for = None;
        }
    }

    /// Usuń moda Nyx z tej instancji albo go przywróć (launcher sam dokłada go przy starcie).
    fn set_nyx_mod(&mut self, inst: &Instance, on: bool) {
        use nyx_core::nyxmod;
        let result = if on { nyxmod::restore(inst) } else { nyxmod::remove(inst) };
        match result {
            Ok(()) if on => self.notify(t("Mod Nyx wróci przy następnym uruchomieniu gry"), false),
            Ok(()) => self.notify(t("Usunięto moda Nyx z tej instancji"), false),
            Err(_) if !on && nyxmod::removed(inst) => self.notify(t("Gra jest włączona – mod Nyx zniknie przy następnym uruchomieniu"), false),
            Err(e) => self.notify(format!("Mod Nyx: {e:#}"), true),
        }
        self.mods_for = None;
    }

    fn instance_packs(&mut self, ui: &mut egui::Ui, inst: &Instance) {
        use nyx_core::packs;
        ui.horizontal(|ui| {
            let count = self.installed_packs(inst).len();
            ui.label(RichText::new(format!("{count} paczek")).font(theme::semibold(14.0)).color(theme::strong()));
            ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                if theme::primary(ui, t("+  Dodaj paczki"), vec2(150.0, 34.0)).clicked() {
                    self.mods_instance = Some(inst.id.clone());
                    self.browse_packs = true;
                    self.shared().mod_hits.clear();
                    self.go(View::Browse);
                }
                if theme::secondary(ui, t("Folder paczek")).clicked() {
                    let _ = std::fs::create_dir_all(packs::packs_dir(inst));
                    let _ = open::that(packs::packs_dir(inst));
                }
            });
        });
        ui.label(RichText::new(t("Włączone są na górze – wyższa paczka wygrywa. Zmiany działają przy następnym uruchomieniu gry.")).size(12.0).color(theme::dim()));
        ui.add_space(6.0);

        let list = self.installed_packs(inst).to_vec();
        let active = list.iter().filter(|p| p.enabled).count();
        let mut changed = false;
        {
            if list.is_empty() {
                ui.add_space(20.0);
                ui.label(RichText::new(t("Brak paczek. Kliknij „Dodaj paczki” albo wrzuć .zip do folderu paczek.")).color(theme::muted()));
            }
            for p in &list {
                egui::Frame::new()
                    .fill(theme::card())
                    .stroke(egui::Stroke::new(1.0_f32, if p.enabled { theme::accent().gamma_multiply(0.5) } else { theme::border() }))
                    .corner_radius(theme::r(16))
                    .inner_margin(egui::Margin::symmetric(16, 10))
                    .show(ui, |ui| {
                        ui.set_width(ui.available_width());
                        ui.horizontal(|ui| {
                            let info = crate::modicons::get(ui.ctx(), &packs::packs_dir(inst).join(&p.file_name)).flatten();
                            let (icon_rect, _) = ui.allocate_exact_size(vec2(42.0, 42.0), Sense::hover());
                            let tint = if p.enabled { Color32::WHITE } else { Color32::from_white_alpha(110) };
                            match info.as_ref().and_then(|i| i.icon.clone()) {
                                Some((uri, bytes)) => {
                                    egui::Image::from_bytes(uri, bytes)
                                        .texture_options(egui::TextureOptions {
                                            magnification: egui::TextureFilter::Nearest,
                                            minification: egui::TextureFilter::Linear,
                                            ..Default::default()
                                        })
                                        .corner_radius(theme::r(8))
                                        .tint(tint)
                                        .paint_at(ui, icon_rect);
                                }
                                None => {
                                    ui.painter().rect_filled(icon_rect, theme::r(8), theme::border());
                                    ui.painter().text(icon_rect.center(), Align2::CENTER_CENTER, "🖼", theme::semibold(16.0), theme::muted());
                                }
                            }
                            ui.add_space(6.0);
                            let name = p.file_name.trim_end_matches(".zip").to_string();
                            let desc = info.as_ref().map(|i| i.description.clone()).filter(|d| !d.is_empty()).unwrap_or_default();
                            ui.vertical(|ui| {
                                ui.set_max_width(ui.available_width() - 190.0);
                                ui.add_space(1.0);
                                let c = if p.enabled { theme::strong() } else { theme::dim() };
                                ui.add(egui::Label::new(RichText::new(name).font(theme::semibold(13.5)).color(c)).truncate());
                                if !desc.is_empty() {
                                    ui.add(egui::Label::new(RichText::new(desc.replace('\n', " ")).size(11.0).color(theme::dim())).truncate());
                                }
                            });
                            ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                                if theme::icon_button(ui, "🗑", false, t("Usuń")).clicked() {
                                    let _ = packs::delete(inst, &p.file_name);
                                    changed = true;
                                }
                                let mut on = p.enabled;
                                if theme::toggle(ui, &mut on).changed() {
                                    let _ = packs::set_enabled(inst, &p.file_name, on);
                                    changed = true;
                                }
                                if p.enabled && active > 1 {
                                    let order = p.order.unwrap_or(0);
                                    if ui.add_enabled_ui(order + 1 < active, |ui| theme::icon_button(ui, "⬇", false, t("Niżej"))).inner.clicked() {
                                        let _ = packs::move_pack(inst, &p.file_name, false);
                                        changed = true;
                                    }
                                    if ui.add_enabled_ui(order > 0, |ui| theme::icon_button(ui, "⬆", false, t("Wyżej"))).inner.clicked() {
                                        let _ = packs::move_pack(inst, &p.file_name, true);
                                        changed = true;
                                    }
                                }
                            });
                        });
                    });
                ui.add_space(4.0);
            }
        }
        if changed {
            self.packs_for = None;
        }
    }

    /// Przenieś ustawienia MC (klawisze, grafika, serwery…) z Lunara, oficjalnego launchera itd.
    fn instance_import_options(&mut self, ui: &mut egui::Ui, inst: &Instance) {
        theme::section(ui, t("Ustawienia z innego launchera"));
        let sources = self.opt_sources.get_or_insert_with(nyx_core::options_import::sources).clone();
        if sources.is_empty() {
            ui.label(RichText::new(t("Nie znaleziono ustawień Lunara, Modrintha, CurseForge ani oficjalnego launchera.")).color(theme::muted()));
            return;
        }
        let pick = self.opt_pick.min(sources.len() - 1);
        let mut new_pick = pick;
        theme::setting_row(ui, t("Skąd"), t("Klawisze, grafika, dźwięk, czułość myszy i inne opcje Minecrafta."), |ui| {
            if theme::secondary(ui, "⟳").on_hover_text(t("Szukaj ponownie")).clicked() {
                self.opt_sources = None;
            }
            egui::ComboBox::from_id_salt("opt_src").selected_text(sources[pick].label.clone()).width(260.0).height(320.0).show_ui(ui, |ui| {
                for (i, s) in sources.iter().enumerate() {
                    ui.selectable_value(&mut new_pick, i, &s.label);
                }
            });
        });
        self.opt_pick = new_pick;
        let src = &sources[new_pick];
        let mut what = self.opt_what;
        theme::setting_row(ui, t("Ustawienia gry"), t("options.txt – klawisze, grafika, dźwięk, język"), |ui| {
            theme::toggle(ui, &mut what[0]);
        });
        if src.has_servers {
            theme::setting_row(ui, t("Lista serwerów"), t("Zastąpi listę serwerów w tej instancji"), |ui| {
                theme::toggle(ui, &mut what[1]);
            });
        }
        if src.packs > 0 {
            theme::setting_row(ui, t("Paczki zasobów"), &format!("{} {}", src.packs, t("plików do skopiowania")), |ui| {
                theme::toggle(ui, &mut what[2]);
            });
        }
        self.opt_what = what;
        let running = {
            let s = self.shared();
            s.child.is_some() || s.second.is_some()
        };
        ui.add_space(6.0);
        ui.horizontal(|ui| {
            let can = !running && (what[0] || (what[1] && src.has_servers) || (what[2] && src.packs > 0));
            if ui.add_enabled_ui(can, |ui| theme::primary(ui, t("Importuj"), vec2(120.0, 34.0))).inner.clicked() {
                let w = nyx_core::options_import::What { options: what[0], servers: what[1] && src.has_servers, packs: what[2] && src.packs > 0 };
                match nyx_core::options_import::import(src, &inst.dir, w) {
                    Ok(sum) => self.notify(format!("Zaimportowano z {}: {sum}", src.label), false),
                    Err(e) => self.notify(format!("Import ustawień: {e:#}"), true),
                }
            }
            if running {
                ui.label(RichText::new(t("Zamknij grę przed importem – Minecraft nadpisuje ustawienia przy wyjściu.")).size(12.0).color(theme::dim()));
            } else {
                ui.label(RichText::new(t("Poprzednie pliki zostaną zapisane jako kopia .nyx-bak.")).size(12.0).color(theme::dim()));
            }
        });
        ui.add_space(10.0);
    }

    fn instance_manage(&mut self, ui: &mut egui::Ui, inst: &Instance) {
        self.instance_import_options(ui, inst);
        theme::section(ui, t("Ogólne"));
        let mut rename = std::mem::take(&mut self.rename);
        theme::setting_row(ui, t("Nazwa"), t("Wyświetlana w launcherze."), |ui| {
            if theme::secondary(ui, t("Zapisz")).clicked() && !rename.trim().is_empty() {
                let mut i = inst.clone();
                i.name = rename.trim().to_string();
                let _ = i.save();
                self.shared().reload = true;
            }
            theme::text_field(ui, &mut rename, t("Nazwa"), 220.0);
        });
        self.rename = rename;
        let releases: Vec<String> = self.shared().versions.clone().unwrap_or_default().into_iter().filter(|v| v.is_release()).map(|v| v.id).collect();
        if self.new_mc_version.is_empty() || !releases.contains(&self.new_mc_version) {
            self.new_mc_version = inst.mc_version.clone();
        }
        let mut target = self.new_mc_version.clone();
        let mut apply = false;
        theme::setting_row(ui, t("Wersja Minecrafta"), t("Mody zostaną automatycznie podmienione na wersje pasujące do nowej wersji."), |ui| {
            if ui.add_enabled_ui(target != inst.mc_version, |ui| theme::primary(ui, t("Zmień"), vec2(90.0, 32.0))).inner.clicked() {
                apply = true;
            }
            egui::ComboBox::from_id_salt("chg_ver").selected_text(target.clone()).height(300.0).show_ui(ui, |ui| {
                for v in &releases {
                    ui.selectable_value(&mut target, v.clone(), v);
                }
            });
        });
        self.new_mc_version = target.clone();
        if apply {
            self.change_instance_version(inst, target);
        }
        theme::setting_row(ui, t("Folder gry"), &inst.dir.display().to_string(), |ui| {
            if theme::secondary(ui, t("Otwórz")).clicked() {
                let _ = open::that(&inst.dir);
            }
        });
        theme::setting_row(ui, t("Kopiuj instancję"), t("Druga taka sama instancja: mody, paczki, ustawienia i (jeśli chcesz) światy."), |ui| {
            if theme::secondary(ui, t("Kopiuj…")).clicked() {
                self.ask_copy(inst);
            }
        });
        if inst.loader.modrinth_name().is_some() && nyx_core::nyxmod::supported(&inst.mc_version) {
            let off = nyx_core::nyxmod::removed(inst);
            let desc = if !self.settings.nyx_mod {
                t("Wyłączony dla wszystkich instancji w Ustawieniach.")
            } else if off {
                t("Usunięty z tej instancji. Ustawienia moda są zachowane.")
            } else {
                t("Panel, HUD, kosmetyki i menu Nyx w grze. Możesz go usunąć tylko z tej instancji.")
            };
            let mut set = None;
            theme::setting_row(ui, t("Mod Nyx"), desc, |ui| {
                if off {
                    if theme::secondary(ui, t("Przywróć")).clicked() {
                        set = Some(true);
                    }
                } else if theme::danger(ui, t("Usuń")).clicked() {
                    set = Some(false);
                }
            });
            if let Some(on) = set {
                self.set_nyx_mod(inst, on);
            }
        }
        theme::section(ui, t("Strefa zagrożenia"));
        let confirm = self.confirm_delete.as_deref() == Some(inst.id.as_str());
        theme::setting_row(ui, t("Usuń instancję"), t("Usuwa światy, mody i ustawienia tej instancji. Nie da się tego cofnąć."), |ui| {
            if confirm {
                if theme::danger(ui, t("Na pewno – usuń")).clicked() {
                    match instance::delete(inst) {
                        Ok(()) => self.notify(format!("Usunięto {}", inst.name), false),
                        Err(e) => self.notify(format!("Nie usunięto: {e}"), true),
                    }
                    self.confirm_delete = None;
                    self.shared().reload = true;
                    self.view = View::Versions;
                }
            } else if theme::danger(ui, t("Usuń")).clicked() {
                self.confirm_delete = Some(inst.id.clone());
            }
        });
    }
}
