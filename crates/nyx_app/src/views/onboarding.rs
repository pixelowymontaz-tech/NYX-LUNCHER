//! Kreator pierwszego uruchomienia: Witaj → Język → Konto → Wygląd → Pierwsza gra → Mody → Gotowe.

use crate::app::NyxApp;
use crate::i18n::t;
use crate::skin;
use crate::theme;
use eframe::egui::{self, pos2, vec2, Align2, Color32, Rect, RichText, Sense, UiBuilder};
use nyx_core::bundles::BUNDLES;

const STEPS: usize = 7;

impl NyxApp {
    pub fn onboarding_view(&mut self, ui: &mut egui::Ui) {
        let full = ui.max_rect();
        let time = ui.input(|i| i.time);
        let parallax = self.parallax(ui.ctx(), full);
        theme::backdrop(ui.painter(), full, time, self.settings.starfield, parallax);
        crate::theme::animate(ui.ctx());

        let account = self.accounts.selected().cloned();
        let skin = self.skin_for(account.as_ref());

        // ── wielka rozmyta postać w tle ──
        let ghost_h = full.height() * 1.55;
        let ghost = Rect::from_center_size(pos2(full.left() + full.width() * 0.3, full.center().y + full.height() * 0.28) - parallax * 18.0, vec2(ghost_h * 0.62, ghost_h));
        let mut gv = self.onboard_model;
        gv.yaw = 0.55 + (time as f32 * 0.15).sin() * 0.1;
        skin::paint_blurred(&ui.painter_at(full), ghost, &skin, &gv, time as f32, if theme::palette().light { 0.22 } else { 0.30 }, 9.0);
        // przyciemnienie, żeby karta była czytelna
        ui.painter().rect_filled(full, 0.0, theme::alpha(theme::bg(), 0.35));

        // ── wyraźna postać ──
        let card_w = (full.width() * 0.46).clamp(460.0, 600.0);
        let card_rect = Rect::from_min_max(pos2(full.right() - card_w - full.width() * 0.07, full.top() + 70.0), pos2(full.right() - full.width() * 0.07, full.bottom() - 50.0));
        let model_space = Rect::from_min_max(full.min, pos2(card_rect.left(), full.bottom()));
        let model_h = (full.height() * 0.62).min(520.0);
        let model_rect = Rect::from_center_size(model_space.center() + vec2(0.0, 20.0) - parallax * 6.0, vec2(model_h * 0.62, model_h));
        let mut mv = self.onboard_model;
        mv.draggable = true;
        ui.allocate_new_ui(UiBuilder::new().max_rect(model_rect), |ui| {
            skin::player_model(ui, model_rect.size(), &skin, &mut mv);
        });
        self.onboard_model = mv;
        let name = account.as_ref().map(|a| a.name.clone()).unwrap_or_else(|| t("Ty").to_string());
        let galley = ui.fonts(|f| f.layout_no_wrap(name, theme::semibold(14.0), Color32::WHITE));
        let tag = Rect::from_center_size(pos2(model_rect.center().x, model_rect.top()), galley.size() + vec2(18.0, 8.0));
        ui.painter().rect_filled(tag, theme::r(20), theme::alpha(Color32::BLACK, 0.45));
        ui.painter().galley(tag.center() - galley.size() / 2.0, galley, Color32::WHITE);

        // ── logo w rogu ──
        ui.painter().text(full.left_top() + vec2(64.0, 34.0), Align2::LEFT_CENTER, "NYX", theme::bold(20.0), theme::strong());
        theme::paint_logo(ui.painter(), full.left_top() + vec2(42.0, 34.0), 28.0);

        // ── pasek kroków ──
        let step = self.onboard_step as usize;
        let seg_w = (card_rect.width() - 6.0 * (STEPS as f32 - 1.0)) / STEPS as f32;
        for i in 0..STEPS {
            let r = Rect::from_min_size(pos2(card_rect.left() + i as f32 * (seg_w + 6.0), card_rect.top() - 26.0), vec2(seg_w, 5.0));
            let fill = if i <= step { theme::accent() } else { theme::alpha(theme::strong(), 0.12) };
            ui.painter().rect_filled(r, theme::r(3), fill);
        }

        // ── karta ──
        ui.allocate_new_ui(UiBuilder::new().max_rect(card_rect), |ui| {
            egui::Frame::new()
                .fill(theme::alpha(theme::surface(), if theme::pixel() { 0.95 } else { 0.66 }))
                .stroke(egui::Stroke::new(1.0_f32, theme::border()))
                .corner_radius(theme::r(28))
                .inner_margin(egui::Margin::same(30))
                .shadow(egui::Shadow { offset: [0, 18], blur: 50, spread: 0, color: theme::alpha(Color32::BLACK, 0.35) })
                .show(ui, |ui| {
                    ui.set_width(ui.available_width());
                    ui.set_height(ui.available_height());
                    let body_h = ui.available_height() - 56.0;
                    ui.allocate_ui(vec2(ui.available_width(), body_h), |ui| {
                        egui::ScrollArea::vertical().auto_shrink([false; 2]).show(ui, |ui| match step {
                            0 => self.onb_welcome(ui),
                            1 => self.onb_language(ui),
                            2 => self.onb_account(ui),
                            3 => self.onb_look(ui),
                            4 => self.onb_first_game(ui),
                            5 => self.onb_mods(ui),
                            _ => self.onb_summary(ui),
                        });
                    });
                    ui.add_space(8.0);
                    ui.horizontal(|ui| {
                        if step > 0 && theme::secondary(ui, t("Wstecz")).clicked() {
                            self.onboard_step -= 1;
                        }
                        ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                            let last = step == STEPS - 1;
                            let label = match step {
                                0 => t("Zaczynamy"),
                                _ if last => t("Zakończ"),
                                2 if self.accounts.accounts.is_empty() => t("Pomiń"),
                                _ => t("Dalej"),
                            };
                            if theme::primary(ui, label, vec2(150.0, 42.0)).clicked() {
                                if last {
                                    self.finish_onboarding();
                                } else {
                                    self.onboard_step += 1;
                                }
                            }
                            ui.label(RichText::new(format!("{} / {}", step + 1, STEPS)).color(theme::dim()));
                        });
                    });
                });
        });
    }

    fn heading(ui: &mut egui::Ui, title: &str, subtitle: &str) {
        ui.label(RichText::new(title).font(theme::bold(30.0)).color(theme::strong()));
        ui.label(RichText::new(subtitle).size(14.5).color(theme::muted()));
        ui.add_space(18.0);
    }

    fn onb_welcome(&mut self, ui: &mut egui::Ui) {
        ui.add_space(20.0);
        theme::logo(ui, 72.0);
        ui.add_space(10.0);
        Self::heading(ui, t("Witaj w Nyx Launcher"), t("Szybki, lekki launcher Minecrafta. Skonfigurujmy go w minutę."));
        for (icon, title, desc) in [
            ("⚡", t("Gotowy do gry"), t("Java, biblioteki i wersje pobierają się same.")),
            ("📦", t("Mody jednym kliknięciem"), t("Modrinth wbudowany – z zależnościami i dopasowaniem wersji.")),
            ("👕", t("Twoja postać w 3D"), t("Podgląd i zmiana skina prosto z launchera.")),
        ] {
            ui.horizontal(|ui| {
                let (r, _) = ui.allocate_exact_size(vec2(40.0, 40.0), Sense::hover());
                ui.painter().rect_filled(r, theme::r(12), theme::alpha(theme::accent(), 0.16));
                ui.painter().text(r.center(), Align2::CENTER_CENTER, icon, egui::FontId::proportional(18.0), theme::accent_text());
                ui.vertical(|ui| {
                    ui.label(RichText::new(title).font(theme::semibold(14.5)).color(theme::strong()));
                    ui.label(RichText::new(desc).size(12.5).color(theme::muted()));
                });
            });
            ui.add_space(8.0);
        }
    }

    fn onb_language(&mut self, ui: &mut egui::Ui) {
        Self::heading(ui, t("Język"), t("Wybierz język launchera. Zmienisz go w każdej chwili w ustawieniach."));
        let before = self.settings.clone();
        self.language_picker(ui);
        self.apply_look_if_changed(&before);
    }

    fn onb_account(&mut self, ui: &mut egui::Ui) {
        Self::heading(ui, t("Konto"), t("Zaloguj się kontem Microsoft z kupionym Minecraft: Java Edition."));
        if let Some(acc) = self.accounts.selected().cloned() {
            let skin = self.skin_for(Some(&acc));
            egui::Frame::new()
                .fill(theme::alpha(theme::OK, 0.1))
                .stroke(egui::Stroke::new(1.0_f32, theme::alpha(theme::OK, 0.4)))
                .corner_radius(theme::r(14))
                .inner_margin(egui::Margin::same(14))
                .show(ui, |ui| {
                    ui.set_width(ui.available_width());
                    ui.horizontal(|ui| {
                        skin::face(ui, &skin.skin, 40.0);
                        ui.vertical(|ui| {
                            ui.label(RichText::new(&acc.name).font(theme::semibold(16.0)).color(theme::strong()));
                            ui.label(RichText::new(t("Zalogowano ✔")).color(theme::OK));
                        });
                    });
                });
            ui.add_space(10.0);
            ui.label(RichText::new(t("Możesz dodać kolejne konto:")).color(theme::muted()));
        }
        self.login_card(ui);
    }

    fn onb_look(&mut self, ui: &mut egui::Ui) {
        Self::heading(ui, t("Wygląd"), t("Wybierz styl, który Ci pasuje. Możesz go zmienić w ustawieniach."));
        let before = self.settings.clone();
        self.theme_picker(ui);
        ui.add_space(10.0);
        ui.label(RichText::new(t("Kolor akcentu")).font(theme::semibold(14.0)).color(theme::strong()));
        self.accent_picker(ui);
        ui.add_space(10.0);
        for (title, desc, value) in [
            (t("Animacje"), t("Płynne przejścia i ruch tła za kursorem."), &mut self.settings.animations),
            (t("Gwiaździste niebo"), t("Migoczące gwiazdy w tle."), &mut self.settings.starfield),
        ] {
            ui.horizontal(|ui| {
                ui.vertical(|ui| {
                    ui.label(RichText::new(title).font(theme::semibold(14.0)).color(theme::strong()));
                    ui.label(RichText::new(desc).size(12.0).color(theme::muted()));
                });
                ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                    theme::toggle(ui, value);
                });
            });
            ui.add_space(4.0);
        }
        self.apply_look_if_changed(&before);
    }

    fn onb_first_game(&mut self, ui: &mut egui::Ui) {
        Self::heading(ui, t("Pierwsza gra"), t("Utwórz instancję z modami albo przenieś ją z innego launchera."));
        let profiles = self.external_profiles().to_vec();
        let mut mode = self.onb_mode;
        let mut opts = vec![(0u8, t("Nowa instancja")), (2u8, t("Pomiń"))];
        if !profiles.is_empty() {
            opts.insert(1, (1u8, t("Importuj")));
        }
        theme::segmented(ui, &mut mode, &opts);
        self.onb_mode = mode;
        ui.add_space(12.0);

        let versions = self.shared().versions.clone().unwrap_or_default();
        let releases: Vec<String> = versions.iter().filter(|v| v.is_release()).map(|v| v.id.clone()).collect();
        if self.onb_version.is_empty() {
            if let Some(v) = releases.first() {
                self.onb_version = v.clone();
            }
        }
        let version_row = |ui: &mut egui::Ui, value: &mut String| {
            ui.horizontal(|ui| {
                ui.label(RichText::new(t("Wersja Minecrafta")).font(theme::semibold(14.0)).color(theme::strong()));
                ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                    egui::ComboBox::from_id_salt("onb_ver").selected_text(value.as_str()).width(140.0).height(300.0).show_ui(ui, |ui| {
                        for v in &releases {
                            ui.selectable_value(value, v.clone(), v);
                        }
                    });
                });
            });
        };

        match mode {
            0 => {
                let mut v = std::mem::take(&mut self.onb_version);
                version_row(ui, &mut v);
                self.onb_version = v;
                ui.horizontal(|ui| {
                    ui.label(RichText::new("Fabric").font(theme::semibold(14.0)).color(theme::strong()));
                    ui.label(RichText::new(t("(potrzebny do modów)")).size(12.0).color(theme::muted()));
                    ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                        theme::toggle(ui, &mut self.onb_fabric);
                    });
                });
            }
            1 => {
                ui.label(RichText::new(t("Znalezione instalacje")).font(theme::semibold(14.0)).color(theme::strong()));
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
                ui.add_space(8.0);
                let mut v = std::mem::take(&mut self.onb_version);
                version_row(ui, &mut v);
                self.onb_version = v;
                ui.label(RichText::new(t("Mody zostaną rozpoznane i zainstalowane w wersjach pasujących do wybranej wersji – np. z 1.21.8 na 1.21.11.")).size(12.0).color(theme::muted()));
                ui.add_space(6.0);
                ui.horizontal(|ui| {
                    ui.label(RichText::new(t("Przenieś też światy")).font(theme::semibold(14.0)).color(theme::strong()));
                    ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                        theme::toggle(ui, &mut self.import_worlds);
                    });
                });
            }
            _ => {
                ui.label(RichText::new(t("Instancję utworzysz później na stronie Wersje.")).color(theme::muted()));
            }
        }
    }

    /// Wybór modów – te same pakiety co w OneClient, każdy mod osobno.
    fn onb_mods(&mut self, ui: &mut egui::Ui) {
        Self::heading(ui, t("Mody"), t("Wybierz, co ma być w grze. Wszystko z Modrinth – zawsze w wersji pasującej do Minecrafta."));
        self.request_catalog();
        let catalog = self.shared().catalog.clone();

        // zakładki pakietów
        let mut tab = self.onb_tab.min(BUNDLES.len() - 1);
        let labels: Vec<(usize, String)> = BUNDLES
            .iter()
            .enumerate()
            .map(|(i, b)| {
                let picked = b.mods.iter().filter(|m| self.settings.picked_mods.iter().any(|p| p == m.0)).count();
                (i, format!("{} {}/{}", if self.settings.language == "en" { b.name_en } else { b.name_pl }, picked, b.mods.len()))
            })
            .collect();
        let opts: Vec<(usize, &str)> = labels.iter().map(|(i, l)| (*i, l.as_str())).collect();
        theme::segmented(ui, &mut tab, &opts);
        self.onb_tab = tab;
        let bundle = &BUNDLES[tab];

        ui.horizontal(|ui| {
            if theme::secondary(ui, t("Zaznacz wszystkie")).clicked() {
                for m in bundle.mods {
                    if !self.settings.picked_mods.iter().any(|p| p == m.0) {
                        self.settings.picked_mods.push(m.0.to_string());
                    }
                }
                self.save_settings();
            }
            if theme::secondary(ui, t("Odznacz")).clicked() {
                self.settings.picked_mods.retain(|p| !bundle.mods.iter().any(|m| m.0 == p));
                self.save_settings();
            }
            if catalog.is_none() {
                ui.add(egui::Spinner::new().color(theme::accent()));
            }
        });
        ui.add_space(6.0);

        let mut toggle: Option<String> = None;
        for (id, fallback) in bundle.mods {
            let info = catalog.as_ref().and_then(|c| c.get(*id));
            let on = self.settings.picked_mods.iter().any(|p| p == id);
            let (rect, resp) = ui.allocate_exact_size(vec2(ui.available_width(), 66.0), Sense::click());
            let h = ui.ctx().animate_bool_with_time(resp.id, resp.hovered(), 0.1);
            let p = ui.painter();
            let fill = if on { theme::lerp(theme::card(), theme::accent(), 0.10) } else { theme::lerp(theme::card(), theme::card_hi(), h) };
            p.rect_filled(rect, theme::r(12), fill);
            theme::stroke_rect(p, rect, 12, egui::Stroke::new(1.0_f32, if on { theme::alpha(theme::accent(), 0.7) } else { theme::border() }));
            // ikona
            let icon = Rect::from_min_size(rect.min + vec2(12.0, 11.0), vec2(44.0, 44.0));
            match info.and_then(|i| i.icon_url.clone()) {
                Some(url) => {
                    egui::Image::new(url).corner_radius(theme::r(8)).paint_at(ui, icon);
                }
                None => {
                    ui.painter().rect_filled(icon, theme::r(8), theme::card_hi());
                }
            }
            let p = ui.painter();
            let title = info.map(|i| i.title.clone()).unwrap_or_else(|| fallback.to_string());
            p.text(icon.right_top() + vec2(12.0, 4.0), Align2::LEFT_TOP, &title, theme::semibold(14.0), theme::strong());
            let meta = match info {
                Some(i) => format!("Modrinth · ⬇ {}", short(i.downloads)),
                None => "Modrinth".to_string(),
            };
            p.text(icon.right_top() + vec2(12.0, 22.0), Align2::LEFT_TOP, meta, egui::FontId::proportional(11.0), theme::dim());
            if let Some(i) = info {
                let max = rect.right() - icon.right() - 60.0;
                let desc = clip(ui, &i.description, max, 11.5);
                ui.painter().text(icon.right_top() + vec2(12.0, 37.0), Align2::LEFT_TOP, desc, egui::FontId::proportional(11.5), theme::muted());
            }
            // pole wyboru
            let check = Rect::from_center_size(pos2(rect.right() - 26.0, rect.center().y), vec2(22.0, 22.0));
            ui.painter().rect_filled(check, theme::r(6), if on { theme::accent() } else { theme::card_hi() });
            theme::stroke_rect(ui.painter(), check, 6, egui::Stroke::new(1.0_f32, theme::border()));
            if on {
                ui.painter().text(check.center(), Align2::CENTER_CENTER, "✔", egui::FontId::proportional(13.0), theme::on(theme::accent()));
            }
            if resp.on_hover_cursor(egui::CursorIcon::PointingHand).clicked() {
                toggle = Some(id.to_string());
            }
            ui.add_space(5.0);
        }
        if let Some(id) = toggle {
            if let Some(i) = self.settings.picked_mods.iter().position(|p| *p == id) {
                self.settings.picked_mods.remove(i);
            } else {
                self.settings.picked_mods.push(id);
            }
            self.save_settings();
        }
    }

    fn onb_summary(&mut self, ui: &mut egui::Ui) {
        Self::heading(ui, t("Wszystko gotowe"), t("Sprawdź ustawienia i zaczynamy."));
        let account = self.accounts.selected().map(|a| a.name.clone()).unwrap_or_else(|| t("Nie zalogowano").to_string());
        let theme_name = t(theme::find(&self.settings.theme).name).to_string();
        let lang = crate::i18n::LANGUAGES.iter().find(|l| l.0 == self.settings.language).map(|l| l.2).unwrap_or("Polski");
        let game = match self.onb_mode {
            0 => {
                let mods = if self.onb_fabric { self.settings.picked_mods.len() } else { 0 };
                format!("{} {}{}", t("Nowa instancja"), self.onb_version, if self.onb_fabric { format!(" · Fabric · {mods} {}", t("modów")) } else { String::new() })
            }
            1 => {
                let name = self.onb_profile.and_then(|i| self.external_profiles().get(i).map(|p| p.name.clone())).unwrap_or_default();
                format!("{} „{name}” → {}", t("Import"), self.onb_version)
            }
            _ => t("Bez instancji").to_string(),
        };
        for (label, value) in [(t("Konto"), account), (t("Język"), lang.to_string()), (t("Motyw"), theme_name), (t("Pierwsza gra"), game)] {
            egui::Frame::new()
                .fill(theme::card())
                .stroke(egui::Stroke::new(1.0_f32, theme::border()))
                .corner_radius(theme::r(12))
                .inner_margin(egui::Margin::symmetric(16, 12))
                .show(ui, |ui| {
                    ui.set_width(ui.available_width());
                    ui.horizontal(|ui| {
                        ui.label(RichText::new(label).color(theme::muted()));
                        ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                            ui.label(RichText::new(value).font(theme::semibold(14.0)).color(theme::strong()));
                        });
                    });
                });
            ui.add_space(4.0);
        }
        ui.add_space(6.0);
        ui.label(RichText::new(t("Gra i mody pobiorą się w tle – możesz od razu kliknąć Graj.")).size(12.5).color(theme::muted()));
    }

    fn finish_onboarding(&mut self) {
        self.settings.onboarded = true;
        self.save_settings();
        self.view_since = std::time::Instant::now();
        match self.onb_mode {
            0 if !self.onb_version.is_empty() => {
                let loader = if self.onb_fabric {
                    let v = self.shared().fabric_loaders.first().cloned();
                    v.map(|version| nyx_core::instance::Loader::Fabric { version })
                } else {
                    None
                };
                let loader = loader.unwrap_or(nyx_core::instance::Loader::Vanilla);
                let fabric = matches!(loader, nyx_core::instance::Loader::Fabric { .. });
                match nyx_core::instance::create(&self.paths, &self.onb_version.clone(), &self.onb_version.clone(), loader) {
                    Ok(inst) => {
                        self.select_instance(&inst.id);
                        self.reload_instances();
                        let projects: Vec<String> = if fabric { self.settings.picked_mods.clone() } else { Vec::new() };
                        // instancja dostała już mody – nie instaluj ich drugi raz przy pierwszym starcie
                        let _ = std::fs::write(inst.dir.join(".nyx-optimized"), "1");
                        if !projects.is_empty() {
                            self.install_mods(&inst, projects);
                        }
                    }
                    Err(e) => self.notify(format!("{e:#}"), true),
                }
            }
            1 => {
                if let Some(profile) = self.onb_profile.and_then(|i| self.external_profiles().get(i).cloned()) {
                    let fabric = self.shared().fabric_loaders.first().cloned();
                    self.start_import(profile, self.onb_version.clone(), fabric, self.import_worlds);
                }
            }
            _ => {}
        }
    }
}

fn short(n: u64) -> String {
    match n {
        0..=999 => n.to_string(),
        1_000..=999_999 => format!("{:.1}k", n as f64 / 1e3),
        _ => format!("{:.1}M", n as f64 / 1e6),
    }
}

/// Przytnij tekst do szerokości (z „…”).
fn clip(ui: &egui::Ui, text: &str, max: f32, size: f32) -> String {
    let width = |s: &str| ui.fonts(|f| f.layout_no_wrap(s.to_string(), egui::FontId::proportional(size), Color32::WHITE).size().x);
    if width(text) <= max {
        return text.to_string();
    }
    let mut chars: Vec<char> = text.chars().collect();
    while !chars.is_empty() && width(&(chars.iter().collect::<String>() + "…")) > max {
        chars.pop();
    }
    chars.into_iter().collect::<String>() + "…"
}
