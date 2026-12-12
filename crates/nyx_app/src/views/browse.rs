use crate::app::{NyxApp, View};
use crate::i18n::t;
use crate::theme;
use eframe::egui::{self, vec2, RichText};
use nyx_core::instance::Instance;
use nyx_core::modrinth;

impl NyxApp {
    pub fn browse_view(&mut self, ui: &mut egui::Ui) {
        crate::app::page(ui, |ui| {
            let packs_mode = self.browse_packs;
            theme::page_title(
                ui,
                t("Przeglądaj"),
                if packs_mode { t("Paczki zasobów z Modrinth – po instalacji od razu włączone.") } else { t("Mody z Modrinth – instalowane razem z zależnościami.") },
            );
            let mut kind = packs_mode as u8;
            theme::segmented(ui, &mut kind, &[(0u8, t("Mody")), (1, t("Paczki zasobów"))]);
            if (kind == 1) != packs_mode {
                self.browse_packs = kind == 1;
                self.shared().mod_hits.clear();
                return;
            }
            ui.add_space(10.0);

            // paczki zasobów pasują do każdej instancji, mody tylko do Fabric
            let fabric: Vec<Instance> =
                self.instances.iter().filter(|i| packs_mode || i.loader.modrinth_name().is_some()).cloned().collect();
            if fabric.is_empty() {
                theme::panel(ui, |ui| {
                    ui.set_width(ui.available_width());
                    ui.label(RichText::new(t("Potrzebujesz instancji z Fabric")).font(theme::semibold(16.0)).color(theme::strong()));
                    ui.label(RichText::new(t("Mody instaluje się do konkretnej instancji. Utwórz taką z loaderem Fabric.")).color(theme::muted()));
                    ui.add_space(8.0);
                    if theme::primary(ui, t("+  Nowa instancja"), vec2(180.0, 38.0)).clicked() {
                        self.new_fabric = true;
                        self.show_new_instance = true;
                        self.go(View::Versions);
                    }
                });
                return;
            }

            let current = self
                .mods_instance
                .clone()
                .filter(|id| fabric.iter().any(|i| &i.id == id))
                .or_else(|| self.selected_instance().filter(|i| packs_mode || i.loader.modrinth_name().is_some()).map(|i| i.id.clone()))
                .unwrap_or_else(|| fabric[0].id.clone());
            let inst = fabric.iter().find(|i| i.id == current).cloned().unwrap();
            let (hits, busy) = {
                let s = self.shared();
                (s.mod_hits.clone(), s.mod_busy)
            };

            // pasek wyszukiwania
            ui.horizontal(|ui| {
                let edit = theme::text_field(ui, &mut self.mod_query, if packs_mode { t("🔍  Szukaj paczek zasobów…") } else { t("🔍  Szukaj modów…") }, (ui.available_width() - 330.0).max(200.0));
                let enter = edit.lost_focus() && ui.input(|i| i.key_pressed(egui::Key::Enter));
                let mut chosen = current.clone();
                egui::ComboBox::from_id_salt("browse_inst")
                    .selected_text(format!("{} · {}", inst.name, inst.mc_version))
                    .width(210.0)
                    .show_ui(ui, |ui| {
                        for i in &fabric {
                            ui.selectable_value(&mut chosen, i.id.clone(), format!("{} · {}", i.name, i.mc_version));
                        }
                    });
                if chosen != current {
                    self.mods_instance = Some(chosen);
                    self.shared().mod_hits.clear();
                }
                if (ui.add_enabled_ui(!busy, |ui| theme::primary(ui, t("Szukaj"), vec2(90.0, 36.0))).inner.clicked() || enter) && !busy {
                    self.search_mods(&inst);
                }
            });
            ui.add_space(10.0);

            // pakiety
            if !packs_mode { ui.horizontal_wrapped(|ui| {
                ui.label(RichText::new(t("Pakiety:")).color(theme::muted()));
                for (name, desc, projects) in modrinth::BUNDLES {
                    let resp = ui.add_enabled(!busy, egui::Button::new(RichText::new(*name).font(theme::semibold(12.5))).corner_radius(theme::r(20)));
                    if resp.on_hover_text(*desc).clicked() {
                        self.install_mods(&inst, projects.iter().map(|s| s.to_string()).collect());
                    }
                }
            }); }
            ui.add_space(8.0);

            // pierwsze wejście dla tej instancji – pokaż popularne
            let auto = egui::Id::new(("browse_auto", inst.id.clone(), packs_mode));
            if hits.is_empty() && !busy && !ui.data(|d| d.get_temp::<bool>(auto).unwrap_or(false)) {
                ui.data_mut(|d| d.insert_temp(auto, true));
                self.search_mods(&inst);
            }
            if busy {
                ui.horizontal(|ui| {
                    ui.add(egui::Spinner::new().color(theme::accent()));
                    ui.label(RichText::new(t("Pracuję…")).color(theme::muted()));
                });
            }

            let installed = if packs_mode { nyx_core::packs::installed_index(&inst) } else { modrinth::installed_index(&inst) };
            egui::ScrollArea::vertical().auto_shrink([false; 2]).show(ui, |ui| {
                for hit in &hits {
                    egui::Frame::new()
                        .fill(theme::card())
                        .stroke(egui::Stroke::new(1.0_f32, theme::border()))
                        .corner_radius(theme::r(14))
                        .inner_margin(egui::Margin::same(14))
                        .show(ui, |ui| {
                            ui.set_width(ui.available_width());
                            ui.horizontal(|ui| {
                                match &hit.icon_url {
                                    Some(url) => {
                                        ui.add(egui::Image::new(url.as_str()).fit_to_exact_size(vec2(56.0, 56.0)).corner_radius(theme::r(12)));
                                    }
                                    None => {
                                        let (r, _) = ui.allocate_exact_size(vec2(56.0, 56.0), egui::Sense::hover());
                                        ui.painter().rect_filled(r, theme::r(12), theme::card_hi());
                                    }
                                }
                                ui.add_space(4.0);
                                ui.vertical(|ui| {
                                    ui.set_max_width(ui.available_width() - 140.0);
                                    ui.horizontal(|ui| {
                                        ui.label(RichText::new(&hit.title).font(theme::semibold(15.0)).color(theme::strong()));
                                        ui.label(RichText::new(format!("od {}", hit.author)).size(12.0).color(theme::dim()));
                                    });
                                    ui.label(RichText::new(&hit.description).size(12.5).color(theme::muted()));
                                    ui.horizontal(|ui| {
                                        ui.label(RichText::new(format!("⬇ {}", short_number(hit.downloads))).size(11.5).color(theme::dim()));
                                        for c in hit.categories.iter().filter(|c| *c != "minecraft" && *c != "fabric" && *c != "forge" && *c != "neoforge" && *c != "quilt").take(3) {
                                            theme::chip(ui, c, theme::muted());
                                        }
                                    });
                                });
                                ui.with_layout(egui::Layout::right_to_left(egui::Align::Center), |ui| {
                                    if installed.contains_key(&hit.project_id) {
                                        ui.label(RichText::new(t("✔ Zainstalowany")).font(theme::semibold(13.0)).color(theme::OK));
                                    } else {
                                        let r = ui.add_enabled_ui(!busy, |ui| theme::primary(ui, t("Instaluj"), vec2(100.0, 34.0))).inner;
                                        if r.clicked() {
                                            if packs_mode {
                                                self.install_pack(&inst, hit.project_id.clone(), hit.title.clone());
                                            } else {
                                                self.install_mods(&inst, vec![hit.project_id.clone()]);
                                            }
                                        }
                                    }
                                });
                            });
                        });
                    ui.add_space(6.0);
                }
            });
        });
    }

    fn search_mods(&self, inst: &Instance) {
        let (query, mc) = (self.mod_query.clone(), inst.mc_version.clone());
        let loader = inst.loader.modrinth_name().unwrap_or("fabric");
        let packs = self.browse_packs;
        self.shared().mod_busy = true;
        self.spawn(move |client, shared, _| {
            let result = if packs {
                modrinth::search_kind(client, &query, &mc, None, "resourcepack")
            } else {
                modrinth::search(client, &query, &mc, loader)
            };
            let mut s = shared.lock().unwrap();
            s.mod_busy = false;
            s.mod_hits = result?;
            Ok(())
        });
    }

    pub fn install_pack(&self, inst: &Instance, project: String, title: String) {
        let inst = inst.clone();
        self.shared().mod_busy = true;
        let shared_log = self.shared.clone();
        let sink: nyx_core::Sink = std::sync::Arc::new(move |event| {
            if let nyx_core::Event::Log(line) = event {
                shared_log.lock().unwrap().log(line);
            }
        });
        self.spawn(move |client, shared, _| {
            let result = nyx_core::packs::install(client, &inst, &project, &sink);
            let mut s = shared.lock().unwrap();
            s.mod_busy = false;
            s.reload = true;
            match result {
                Ok(_) => s.notify(format!("{title} – zainstalowana i włączona"), false),
                Err(e) => s.notify(format!("{title}: {e:#}"), true),
            }
            Ok(())
        });
    }

    pub fn install_mods(&self, inst: &Instance, projects: Vec<String>) {
        let inst = inst.clone();
        self.shared().mod_busy = true;
        let shared_log = self.shared.clone();
        let sink: nyx_core::Sink = std::sync::Arc::new(move |event| {
            if let nyx_core::Event::Log(line) = event {
                shared_log.lock().unwrap().log(line);
            }
        });
        self.spawn(move |client, shared, _| {
            let mut failed = Vec::new();
            for p in &projects {
                if let Err(e) = modrinth::install(client, &inst, p, &sink) {
                    shared.lock().unwrap().log(format!("[Nyx] {p}: {e:#}"));
                    failed.push(p.clone());
                }
            }
            let mut s = shared.lock().unwrap();
            s.mod_busy = false;
            s.reload = true;
            if failed.is_empty() {
                s.notify(t("Mody zainstalowane"), false);
            } else {
                s.notify(format!("Pominięto: {} (brak wersji dla {})", failed.join(", "), inst.mc_version), true);
            }
            Ok(())
        });
    }
}

fn short_number(n: u64) -> String {
    match n {
        0..=999 => n.to_string(),
        1_000..=999_999 => format!("{:.1}k", n as f64 / 1e3),
        _ => format!("{:.1}M", n as f64 / 1e6),
    }
}
