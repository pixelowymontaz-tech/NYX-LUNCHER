use crate::app::{LoginState, NyxApp, SettingsPage, View};
use crate::i18n::{t, LANGUAGES};
use crate::skin;
use crate::theme;
use eframe::egui::{self, pos2, vec2, Align2, Color32, Rect, RichText, Sense};
use nyx_auth::AccountKind;
use nyx_core::settings::WhilePlaying;

impl NyxApp {
    pub fn settings_view(&mut self, ui: &mut egui::Ui, page: SettingsPage) {
        let before = self.settings.clone();
        let full = ui.max_rect();
        // w wąskim oknie menu to same ikony
        let slim = full.width() < 820.0;
        let nav_w = if slim { 62.0 } else { 220.0 };
        // menu jako osobna tafla szkła z odstępem od krawędzi
        let nav = Rect::from_min_max(full.min + vec2(22.0, 8.0), pos2(full.left() + 22.0 + nav_w, (full.top() + 8.0 + 366.0).min(full.bottom() - 22.0)));
        ui.painter().rect_filled(nav, theme::r(22), theme::card());
        theme::stroke_rect(ui.painter(), nav, 22, egui::Stroke::new(1.0_f32, theme::border()));

        // ── menu ustawień ──
        ui.allocate_new_ui(egui::UiBuilder::new().max_rect(nav.shrink2(vec2(10.0, 16.0))), |ui| {
            egui::ScrollArea::vertical().id_salt("settings_nav").auto_shrink([false; 2]).show(ui, |ui| {
            if !slim {
                ui.horizontal(|ui| {
                    ui.add_space(6.0);
                    ui.label(RichText::new(t("Ustawienia")).font(theme::bold(18.0)).color(theme::strong()));
                });
            }
            ui.add_space(4.0);
            // znacznik strony przesuwa się na sprężynie
            let order = [SettingsPage::Appearance, SettingsPage::Nyx, SettingsPage::Minecraft, SettingsPage::Java, SettingsPage::Launcher, SettingsPage::Accounts, SettingsPage::About];
            let at = order.iter().position(|p| *p == page).unwrap_or(0) as f32;
            let sel = theme::spring(ui.ctx(), egui::Id::new("settings_nav"), at);
            ui.spacing_mut().item_spacing.y = 4.0;
            let start = ui.cursor().min;
            let mark = Rect::from_min_size(start + vec2(0.0, sel * 42.0), vec2(ui.available_width(), 38.0));
            ui.painter().rect_filled(mark, theme::r(19), theme::alpha(theme::accent(), 0.20));
            theme::stroke_rect(ui.painter(), mark, 19, egui::Stroke::new(1.0_f32, theme::alpha(theme::accent(), 0.28)));
            let items = [
                (SettingsPage::Appearance, "🎨", t("Wygląd")),
                (SettingsPage::Nyx, "🌙", t("Mod Nyx")),
                (SettingsPage::Minecraft, "⛏", "Minecraft"),
                (SettingsPage::Java, "☕", "Java"),
                (SettingsPage::Launcher, "🚀", "Launcher"),
                (SettingsPage::Accounts, "👤", t("Konta")),
                (SettingsPage::About, "ℹ", t("O Nyx")),
            ];
            for (p, icon, label) in items {
                let active = p == page;
                let (rect, resp) = ui.allocate_exact_size(vec2(ui.available_width(), 38.0), Sense::click());
                let h = ui.ctx().animate_bool_with_time(resp.id, resp.hovered(), 0.1);
                if !active {
                    ui.painter().rect_filled(rect, theme::r(19), theme::hover_fill(h));
                }
                let color = if active { theme::accent_text() } else { theme::lerp(theme::muted(), theme::strong(), h) };
                ui.painter().text(rect.left_center() + vec2(14.0, 0.0), Align2::LEFT_CENTER, icon, egui::FontId::proportional(15.0), color);
                if !slim {
                    ui.painter().text(rect.left_center() + vec2(42.0, 0.0), Align2::LEFT_CENTER, label, theme::semibold(14.0), color);
                }
                let resp = if slim { resp.on_hover_text(label) } else { resp };
                if resp.on_hover_cursor(egui::CursorIcon::PointingHand).clicked() {
                    self.go(View::Settings(p));
                }
            }
            });
        });

        // ── treść ──
        let content = Rect::from_min_max(pos2(nav.right() - 4.0, full.top()), full.max);
        ui.allocate_new_ui(egui::UiBuilder::new().max_rect(content), |ui| {
            egui::ScrollArea::vertical().id_salt(("settings", page as u8)).auto_shrink([false; 2]).show(ui, |ui| {
                crate::app::page(ui, |ui| {
                    ui.set_max_width(ui.available_width().min(780.0));
                    match page {
                        SettingsPage::Appearance => self.settings_appearance(ui),
                        SettingsPage::Nyx => self.settings_nyx(ui),
                        SettingsPage::Minecraft => self.settings_minecraft(ui),
                        SettingsPage::Java => self.settings_java(ui),
                        SettingsPage::Launcher => self.settings_launcher(ui),
                        SettingsPage::Accounts => self.settings_accounts(ui),
                        SettingsPage::About => self.settings_about(ui),
                    }
                });
            });
        });

        if self.settings != before {
            self.apply_look_if_changed(&before);
            self.save_settings();
        }
    }

    pub fn apply_look_if_changed(&mut self, before: &nyx_core::settings::Settings) {
        if self.settings.theme != before.theme || self.settings.accent != before.accent {
            theme::apply(&self.ctx, &self.settings.theme, self.settings.accent);
            self.default_skin = crate::skin::SkinTex { skin: skin::default_skin(&self.ctx), slim: false, cape: None };
        }
        if self.settings.language != before.language {
            crate::i18n::set_language(&self.settings.language);
        }
    }

    // ───────────── Wygląd ─────────────

    pub fn theme_picker(&mut self, ui: &mut egui::Ui) {
        let w = ((ui.available_width() - 12.0 * 3.0) / 4.0).clamp(92.0, 180.0);
        ui.horizontal_wrapped(|ui| {
            ui.spacing_mut().item_spacing = vec2(12.0, 12.0);
            for p in theme::THEMES {
                let selected = self.settings.theme == p.id;
                let (rect, resp) = ui.allocate_exact_size(vec2(w, w * 0.78), Sense::click());
                let h = ui.ctx().animate_bool_with_time(resp.id, resp.hovered(), 0.12);
                let painter = ui.painter();
                let rr = |n: u8| egui::CornerRadius::same(if p.pixel { 0 } else { n });
                // miniatura motywu
                let preview = Rect::from_min_size(rect.min, vec2(rect.width(), rect.height() - 26.0));
                painter.rect_filled(preview, rr(12), p.bg);
                let bar = Rect::from_min_size(preview.min, vec2(preview.width(), 14.0));
                painter.rect_filled(bar, egui::CornerRadius { nw: rr(12).nw, ne: rr(12).ne, sw: 0, se: 0 }, p.bar);
                painter.rect_filled(Rect::from_center_size(bar.center(), vec2(40.0, 6.0)), rr(3), theme::accent());
                let card = Rect::from_min_size(preview.min + vec2(10.0, 24.0), vec2(preview.width() * 0.55, preview.height() - 34.0));
                painter.rect_filled(card, rr(6), p.card);
                for i in 0..3 {
                    let line = Rect::from_min_size(card.min + vec2(8.0, 8.0 + i as f32 * 10.0), vec2(card.width() * (0.8 - i as f32 * 0.2), 4.0));
                    painter.rect_filled(line, rr(2), theme::alpha(p.text, 0.5));
                }
                let btn = Rect::from_min_size(pos2(card.right() + 8.0, card.bottom() - 16.0), vec2(preview.right() - card.right() - 18.0, 16.0));
                painter.rect_filled(btn, rr(5), theme::accent());
                let stroke = if selected {
                    egui::Stroke::new(2.0_f32, theme::accent())
                } else {
                    egui::Stroke::new(1.0_f32, theme::lerp(theme::border(), theme::accent(), h * 0.7))
                };
                painter.rect_stroke(preview, rr(12), stroke, egui::StrokeKind::Inside);
                let label_color = if selected { theme::accent_text() } else { theme::text() };
                let font = if p.pixel { egui::FontId::monospace(12.5) } else { theme::semibold(13.0) };
                painter.text(pos2(rect.left() + 2.0, rect.bottom() - 10.0), Align2::LEFT_CENTER, t(p.name), font, label_color);
                if selected {
                    painter.text(pos2(rect.right() - 4.0, rect.bottom() - 10.0), Align2::RIGHT_CENTER, "✔", egui::FontId::proportional(13.0), theme::accent_text());
                }
                if resp.on_hover_cursor(egui::CursorIcon::PointingHand).clicked() {
                    self.settings.theme = p.id.to_string();
                }
            }
        });
    }

    pub fn accent_picker(&mut self, ui: &mut egui::Ui) {
        ui.horizontal_wrapped(|ui| {
            for c in theme::ACCENTS {
                let (rect, resp) = ui.allocate_exact_size(vec2(30.0, 30.0), Sense::click());
                let selected = self.settings.accent == c;
                let color = Color32::from_rgb(c[0], c[1], c[2]);
                let h = ui.ctx().animate_bool_with_time(resp.id, resp.hovered(), 0.1);
                if theme::pixel() {
                    ui.painter().rect_filled(rect.shrink(3.0 - 2.0 * h), 0.0, color);
                } else {
                    ui.painter().circle_filled(rect.center(), 12.0 + 2.0 * h, color);
                }
                if selected {
                    ui.painter().circle_stroke(rect.center(), 15.0, egui::Stroke::new(2.0_f32, theme::strong()));
                }
                if resp.on_hover_cursor(egui::CursorIcon::PointingHand).clicked() {
                    self.settings.accent = c;
                }
            }
            ui.add_space(6.0);
            let mut rgb = self.settings.accent;
            if egui::color_picker::color_edit_button_srgb(ui, &mut rgb).changed() {
                self.settings.accent = rgb;
            }
        });
    }

    pub fn language_picker(&mut self, ui: &mut egui::Ui) {
        ui.horizontal(|ui| {
            for (code, name, native) in LANGUAGES {
                let selected = self.settings.language == *code;
                let (rect, resp) = ui.allocate_exact_size(vec2(180.0, 62.0), Sense::click());
                let h = ui.ctx().animate_bool_with_time(resp.id, resp.hovered(), 0.1);
                let p = ui.painter();
                p.rect_filled(rect, theme::r(18), if selected { theme::alpha(theme::accent(), 0.14) } else { theme::lerp(theme::card(), theme::card_hi(), h) });
                let stroke = if selected { egui::Stroke::new(1.5_f32, theme::accent()) } else { egui::Stroke::new(1.0_f32, theme::border()) };
                theme::stroke_rect(p, rect, 18, stroke);
                let badge = Rect::from_center_size(rect.left_center() + vec2(28.0, 0.0), vec2(30.0, 22.0));
                p.rect_filled(badge, theme::r(5), theme::alpha(theme::accent(), 0.25));
                p.text(badge.center(), Align2::CENTER_CENTER, code.to_uppercase(), theme::semibold(11.0), theme::accent_text());
                p.text(rect.left_center() + vec2(54.0, -9.0), Align2::LEFT_CENTER, *native, theme::semibold(14.0), theme::strong());
                p.text(rect.left_center() + vec2(54.0, 10.0), Align2::LEFT_CENTER, *name, egui::FontId::proportional(11.5), theme::muted());
                if resp.on_hover_cursor(egui::CursorIcon::PointingHand).clicked() {
                    self.settings.language = code.to_string();
                }
            }
        });
    }

    fn settings_appearance(&mut self, ui: &mut egui::Ui) {
        theme::page_title(ui, t("Wygląd"), t("Motyw, kolor i język launchera."));
        theme::section(ui, t("Motyw"));
        self.theme_picker(ui);
        theme::section(ui, t("Kolor akcentu"));
        self.accent_picker(ui);
        theme::section(ui, t("Język"));
        self.language_picker(ui);
        theme::section(ui, t("Efekty"));
        let s = &mut self.settings;
        theme::setting_row(ui, t("Animacje"), t("Płynne przejścia między stronami i ruch tła za kursorem."), |ui| {
            theme::toggle(ui, &mut s.animations);
        });
        theme::setting_row(ui, t("Gwiaździste niebo"), t("Migoczące gwiazdy w tle (tylko ciemne motywy)."), |ui| {
            theme::toggle(ui, &mut s.starfield);
        });
    }

    // ───────────── Mod Nyx ─────────────

    fn settings_nyx(&mut self, ui: &mut egui::Ui) {
        theme::page_title(ui, t("Mod Nyx"), t("Mod dodawany do gry przez launcher. Te same opcje znajdziesz w grze pod przyciskiem „Nyx”."));
        let versions = nyx_core::nyxmod::SUPPORTED.join(", ");
        let s = &mut self.settings;
        theme::section(ui, t("Ogólne"));
        theme::setting_row(ui, t("Mod Nyx"), &format!("{} {versions} (Fabric).", t("Dodawaj mod do instancji. Wersje:")), |ui| {
            theme::toggle(ui, &mut s.nyx_mod);
        });
        theme::setting_row(ui, t("Optymalizacja"), t("Przy pierwszym starcie instancji: mody wybrane w kreatorze (zawsze z pakietem Wydajność) i tryb FPS w opcjach gry."), |ui| {
            theme::toggle(ui, &mut s.optimize);
        });
        theme::setting_row(ui, t("Mocna karta graficzna"), t("Na laptopach z dwiema kartami uruchamiaj grę na tej mocniejszej."), |ui| {
            theme::toggle(ui, &mut s.high_perf_gpu);
        });
        theme::section(ui, t("W grze"));
        theme::setting_row(ui, t("Menu Nyx"), t("Własne menu główne ze szklanymi panelami. Wyłącz, żeby mieć zwykłe menu Minecrafta."), |ui| {
            theme::toggle(ui, &mut s.nyx_menu);
        });
        theme::setting_row(ui, t("Niski ogień"), t("Płomienie na ekranie są niżej i nie zasłaniają widoku."), |ui| {
            theme::toggle(ui, &mut s.low_fire);
        });
        theme::setting_row(ui, t("Bez trzęsienia kamery"), t("Kamera nie buja się, gdy dostajesz obrażenia."), |ui| {
            theme::toggle(ui, &mut s.no_hurt_cam);
        });
        theme::setting_row(ui, t("Licznik FPS"), t("Mały licznik FPS w lewym górnym rogu."), |ui| {
            theme::toggle(ui, &mut s.fps_hud);
        });
    }

    // ───────────── Minecraft ─────────────

    fn settings_minecraft(&mut self, ui: &mut egui::Ui) {
        theme::page_title(ui, "Minecraft", t("Domyślne ustawienia dla wszystkich instancji."));
        let ram = self.system_ram_mb.max(2048);
        let s = &mut self.settings;

        theme::section(ui, t("Gra"));
        theme::setting_row(ui, t("Rozdzielczość"), t("Rozmiar okna gry przy starcie."), |ui| {
            ui.add(egui::DragValue::new(&mut s.height).range(480..=4320).suffix(" px"));
            ui.label("×");
            ui.add(egui::DragValue::new(&mut s.width).range(640..=7680).suffix(" px"));
        });
        theme::setting_row(ui, t("Pełny ekran"), t("Uruchamiaj grę od razu na pełnym ekranie."), |ui| {
            theme::toggle(ui, &mut s.fullscreen);
        });

        theme::section(ui, t("Pamięć"));
        egui::Frame::new()
            .fill(theme::card())
            .stroke(egui::Stroke::new(1.0_f32, theme::border()))
            .corner_radius(theme::r(18))
            .inner_margin(egui::Margin::symmetric(18, 14))
            .show(ui, |ui| {
                ui.set_width(ui.available_width());
                ui.horizontal(|ui| {
                    ui.label(RichText::new(t("Przydzielona pamięć")).font(theme::semibold(14.5)).color(theme::strong()));
                    ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                        ui.label(RichText::new(format!("{:.1} GB", s.max_ram_mb as f32 / 1024.0)).font(theme::bold(18.0)).color(theme::accent_text()));
                    });
                });
                ui.spacing_mut().slider_width = ui.available_width() - 20.0;
                ui.add(egui::Slider::new(&mut s.max_ram_mb, 1024..=ram).step_by(256.0).show_value(false));
                ui.horizontal(|ui| {
                    ui.label(RichText::new("1 GB").size(11.0).color(theme::dim()));
                    ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                        ui.label(RichText::new(format!("{:.0} GB {}", ram as f32 / 1024.0, t("w systemie"))).size(11.0).color(theme::dim()));
                    });
                });
                let tip = if s.max_ram_mb > ram * 3 / 4 {
                    (t("Za dużo – zostaw trochę pamięci dla systemu."), theme::WARN)
                } else {
                    (t("Vanilla: 2–4 GB · mody: 4–6 GB · duże modpacki: 6–8 GB"), theme::muted())
                };
                ui.label(RichText::new(tip.0).size(12.0).color(tip.1));
            });
        ui.add_space(4.0);
        s.min_ram_mb = s.min_ram_mb.min(s.max_ram_mb);

        theme::section(ui, t("Proces"));
        theme::setting_row(ui, t("Argumenty JVM"), t("Dodatkowe flagi Javy."), |ui| {
            theme::text_field(ui, &mut s.jvm_args, "-XX:+UseG1GC", 300.0);
        });
        theme::setting_row(ui, t("Argumenty gry"), t("Dopisywane na końcu, np. --quickPlayMultiplayer."), |ui| {
            theme::text_field(ui, &mut s.game_args, "", 300.0);
        });
        theme::setting_row(ui, t("Komenda opakowująca"), t("Np. prime-run lub gamemoderun (Linux)."), |ui| {
            theme::text_field(ui, &mut s.wrapper_cmd, "", 300.0);
        });
        theme::setting_row(ui, t("Komenda przed startem"), t("Uruchamiana w folderze instancji przed grą."), |ui| {
            theme::text_field(ui, &mut s.pre_launch_cmd, "", 300.0);
        });
        theme::setting_row(ui, t("Komenda po wyjściu"), t("Uruchamiana po zamknięciu gry."), |ui| {
            theme::text_field(ui, &mut s.post_exit_cmd, "", 300.0);
        });
    }

    // ───────────── Java ─────────────

    fn settings_java(&mut self, ui: &mut egui::Ui) {
        theme::page_title(ui, "Java", t("Nyx sam pobiera właściwą Javę od Mojang dla każdej wersji."));
        let mut auto = self.settings.java_path.trim().is_empty();
        theme::section(ui, t("Środowisko"));
        theme::setting_row(ui, t("Automatyczna Java"), t("Zalecane. Wersja 8, 17 lub 21 – zależnie od wersji Minecrafta."), |ui| {
            if theme::toggle(ui, &mut auto).changed() && auto {
                self.settings.java_path.clear();
            }
        });
        if !auto || !self.settings.java_path.is_empty() {
            let mut path = self.settings.java_path.clone();
            theme::setting_row(ui, t("Własna Java"), t("Ścieżka do java.exe / javaw.exe."), |ui| {
                if theme::secondary(ui, t("Wybierz…")).clicked() {
                    if let Some(p) = rfd::FileDialog::new().set_title("java").pick_file() {
                        path = p.display().to_string();
                    }
                }
                theme::text_field(ui, &mut path, "C:\\Program Files\\Java\\bin\\java.exe", 300.0);
            });
            self.settings.java_path = path;
        }

        theme::section(ui, t("Pobrane środowiska"));
        let runtimes: Vec<String> = std::fs::read_dir(self.paths.runtimes())
            .into_iter()
            .flatten()
            .flatten()
            .map(|e| e.file_name().to_string_lossy().into_owned())
            .collect();
        if runtimes.is_empty() {
            ui.label(RichText::new(t("Jeszcze nic – Java pobierze się przy pierwszym uruchomieniu gry.")).color(theme::muted()));
        }
        for r in runtimes {
            let dir = self.paths.runtimes().join(&r);
            theme::setting_row(ui, &r, &dir.display().to_string(), |ui| {
                if theme::secondary(ui, t("Testuj")).clicked() {
                    let java = if cfg!(windows) { dir.join("bin/java.exe") } else { dir.join("bin/java") };
                    let out = std::process::Command::new(java).arg("-version").output();
                    self.java_test = Some(match out {
                        Ok(o) => String::from_utf8_lossy(&o.stderr).lines().next().unwrap_or("").to_string(),
                        Err(e) => e.to_string(),
                    });
                }
                if theme::secondary(ui, t("Folder")).clicked() {
                    let _ = open::that(&dir);
                }
            });
        }
        if let Some(out) = &self.java_test {
            ui.label(RichText::new(out).monospace().color(theme::accent_text()));
        }
    }

    // ───────────── Launcher ─────────────

    fn settings_launcher(&mut self, ui: &mut egui::Ui) {
        theme::page_title(ui, "Launcher", t("Jak zachowuje się Nyx Launcher."));
        let root = self.paths.root.clone();
        let s = &mut self.settings;
        theme::section(ui, t("Ogólne"));
        theme::setting_row(ui, t("Podczas gry"), t("Co zrobić z launcherem, gdy gra wystartuje."), |ui| {
            theme::segmented(ui, &mut s.while_playing, &[(WhilePlaying::Keep, t("Zostaw")), (WhilePlaying::Minimize, t("Minimalizuj")), (WhilePlaying::Close, t("Zamknij"))]);
        });
        theme::setting_row(ui, t("Pokaż konsolę przy starcie"), t("Przełącz na logi gry po uruchomieniu."), |ui| {
            theme::toggle(ui, &mut s.open_console_on_launch);
        });
        theme::setting_row(ui, t("Startuj zmaksymalizowany"), t("Otwieraj okno launchera na cały ekran."), |ui| {
            theme::toggle(ui, &mut s.start_maximized);
        });
        theme::section(ui, t("Foldery i pliki"));
        theme::setting_row(ui, t("Folder launchera"), &root.display().to_string(), |ui| {
            if theme::secondary(ui, t("Otwórz")).clicked() {
                let _ = open::that(&root);
            }
        });
        theme::section(ui, t("System"));
        let mut rerun = false;
        theme::setting_row(ui, t("Kreator startowy"), t("Przejdź jeszcze raz przez konfigurację pierwszego uruchomienia."), |ui| {
            if theme::secondary(ui, t("Uruchom")).clicked() {
                rerun = true;
            }
        });
        if rerun {
            self.settings.onboarded = false;
            self.onboard_step = 0;
        }
    }

    // ───────────── Konta ─────────────

    fn settings_accounts(&mut self, ui: &mut egui::Ui) {
        theme::page_title(ui, t("Konta"), t("Logowanie Microsoft kodem – bez hasła w launcherze i bez karty."));
        let accounts = self.accounts.accounts.clone();
        let mut select = None;
        let mut remove = None;
        for acc in &accounts {
            let active = self.accounts.selected.as_deref() == Some(acc.id.as_str());
            let skin = self.skin_for(Some(acc));
            egui::Frame::new()
                .fill(if active { theme::alpha(theme::accent(), 0.08) } else { theme::card() })
                .stroke(egui::Stroke::new(1.0_f32, if active { theme::alpha(theme::accent(), 0.6) } else { theme::border() }))
                .corner_radius(theme::r(18))
                .inner_margin(egui::Margin::symmetric(16, 12))
                .show(ui, |ui| {
                    ui.set_width(ui.available_width());
                    ui.horizontal(|ui| {
                        skin::face(ui, &skin.skin, 40.0);
                        ui.vertical(|ui| {
                            ui.label(RichText::new(&acc.name).font(theme::semibold(15.5)).color(theme::strong()));
                            let kind = if acc.kind == AccountKind::Microsoft { "Microsoft" } else { "Offline" };
                            ui.label(RichText::new(kind).size(12.0).color(theme::muted()));
                        });
                        ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                            if theme::icon_button(ui, "🗑", false, t("Usuń konto")).clicked() {
                                remove = Some(acc.id.clone());
                            }
                            if active {
                                theme::chip(ui, t("aktywne"), theme::accent());
                            } else if theme::secondary(ui, t("Użyj")).clicked() {
                                select = Some(acc.id.clone());
                            }
                        });
                    });
                });
            ui.add_space(6.0);
        }
        if let Some(id) = select {
            self.accounts.selected = Some(id);
            self.save_accounts();
        }
        if let Some(id) = remove {
            self.accounts.remove(&id);
            self.save_accounts();
        }
        theme::section(ui, t("Dodaj konto"));
        self.login_card(ui);
    }

    /// Karta logowania – używana też w kreatorze startowym.
    pub fn login_card(&mut self, ui: &mut egui::Ui) {
        let login = self.shared().login_state();
        theme::panel(ui, |ui| {
            ui.set_width(ui.available_width());
            match login {
                LoginState::Idle => {
                    ui.label(RichText::new("Microsoft").font(theme::semibold(16.0)).color(theme::strong()));
                    ui.label(RichText::new(t("Dostaniesz krótki kod do wpisania na microsoft.com/link.")).color(theme::muted()));
                    ui.add_space(8.0);
                    ui.horizontal(|ui| {
                        if theme::primary(ui, t("Zaloguj przez Microsoft"), vec2(240.0, 42.0)).clicked() {
                            self.start_microsoft_login();
                        }
                        if theme::secondary(ui, t("Zaloguj przez przeglądarkę")).clicked() {
                            self.start_browser_login();
                        }
                    });
                }
                LoginState::Requesting => {
                    ui.horizontal(|ui| {
                        ui.add(egui::Spinner::new().color(theme::accent()));
                        ui.label(t("Proszę Microsoft o kod…"));
                    });
                }
                LoginState::Waiting(code) => {
                    ui.label(RichText::new(t("Wpisz ten kod na stronie Microsoft:")).color(theme::muted()));
                    ui.add_space(4.0);
                    ui.horizontal(|ui| {
                        for ch in code.user_code.chars() {
                            let (rect, _) = ui.allocate_exact_size(vec2(34.0, 44.0), Sense::hover());
                            ui.painter().rect_filled(rect, theme::r(8), theme::card_hi());
                            ui.painter().text(rect.center(), Align2::CENTER_CENTER, ch, egui::FontId::monospace(22.0), theme::accent_text());
                        }
                    });
                    ui.add_space(8.0);
                    ui.horizontal(|ui| {
                        if theme::primary(ui, t("Kopiuj kod i otwórz stronę"), vec2(250.0, 40.0)).clicked() {
                            ui.ctx().copy_text(code.user_code.clone());
                            let _ = open::that(&code.verification_uri);
                        }
                        if theme::secondary(ui, t("Anuluj")).clicked() {
                            self.cancel_login();
                        }
                    });
                    ui.horizontal(|ui| {
                        ui.add(egui::Spinner::new().size(14.0).color(theme::accent()));
                        ui.label(RichText::new(t("Czekam na potwierdzenie…")).size(12.5).color(theme::muted()));
                    });
                }
                LoginState::Working(stage) => {
                    ui.horizontal(|ui| {
                        ui.add(egui::Spinner::new().color(theme::accent()));
                        ui.label(format!("{} {stage}", t("Logowanie:")));
                    });
                }
                LoginState::Error(err) => {
                    ui.label(RichText::new(err).color(theme::DANGER));
                    ui.add_space(6.0);
                    ui.horizontal(|ui| {
                        if theme::secondary(ui, t("Spróbuj ponownie")).clicked() {
                            self.start_microsoft_login();
                        }
                        if theme::primary(ui, t("Zaloguj przez przeglądarkę"), vec2(220.0, 34.0)).clicked() {
                            self.start_browser_login();
                        }
                    });
                }
                LoginState::Browser => {
                    ui.horizontal(|ui| {
                        ui.add(egui::Spinner::new().color(theme::accent()));
                        ui.label(RichText::new(t("Zaloguj się w okienku Microsoft…")).font(theme::semibold(14.0)).color(theme::strong()));
                    });
                    ui.label(RichText::new(t("Launcher sam odbierze logowanie – nic nie trzeba kopiować.")).size(12.5).color(theme::muted()));
                    ui.add_space(6.0);
                    if theme::secondary(ui, t("Anuluj")).clicked() {
                        self.cancel_login();
                    }
                }
            }
            ui.add_space(10.0);
            ui.separator();
            ui.add_space(6.0);
            ui.label(RichText::new(t("Konto offline")).font(theme::semibold(14.0)).color(theme::strong()));
            ui.horizontal(|ui| {
                let r = theme::text_field(ui, &mut self.offline_name, t("Nick"), 200.0);
                let enter = r.lost_focus() && ui.input(|i| i.key_pressed(egui::Key::Enter));
                if theme::secondary(ui, t("Dodaj")).clicked() || enter {
                    self.add_offline();
                }
            });
        });
    }

    // ───────────── O Nyx ─────────────

    fn settings_about(&mut self, ui: &mut egui::Ui) {
        ui.horizontal(|ui| {
            theme::logo(ui, 64.0);
            ui.vertical(|ui| {
                ui.label(RichText::new("Nyx Launcher").font(theme::bold(30.0)).color(theme::strong()));
                ui.label(RichText::new(concat!("v", env!("CARGO_PKG_VERSION"))).color(theme::muted()));
            });
        });
        ui.add_space(12.0);
        ui.label(RichText::new(t("Minimalistyczny launcher Minecraft napisany w Rust.")).color(theme::text()));
        ui.add_space(8.0);
        if ui.button(t("Co nowego")).clicked() {
            self.show_all_news();
        }
        ui.add_space(8.0);
        theme::section(ui, t("Podziękowania"));
        ui.label(RichText::new(t("Fonty: Poppins (OFL), Monocraft (OFL). Mody: Modrinth API. Fabric: FabricMC.")).size(12.5).color(theme::muted()));
    }
}

// ułatwienie dla wierszy ustawień z dynamicznym tytułem
#[allow(dead_code)]
fn _unused(_: Color32) {}
