//! Okno „Co nowego”: po aktualizacji pokazuje raz, co doszło od ostatnio widzianej wersji.
//!
//! Lista zmian jest wbudowana (`assets/changelog/{pl,en}.md`), więc działa też bez internetu.
//! Przy każdym wydaniu trzeba dopisać na górze obu plików sekcję `## X.Y.Z Tytuł`.

use crate::app::NyxApp;
use crate::i18n::t;
use crate::theme;
use eframe::egui::{self, vec2, Margin, RichText, ScrollArea};
use nyx_core::update::{newer, VERSION};

struct Entry {
    version: &'static str,
    title: &'static str,
    items: Vec<&'static str>,
}

fn parse(src: &'static str) -> Vec<Entry> {
    let mut out: Vec<Entry> = Vec::new();
    for line in src.lines().map(str::trim) {
        if let Some(head) = line.strip_prefix("## ") {
            let (version, title) = head.split_once(' ').unwrap_or((head, ""));
            out.push(Entry { version, title, items: Vec::new() });
        } else if let (Some(item), Some(e)) = (line.strip_prefix("- "), out.last_mut()) {
            e.items.push(item);
        }
    }
    out
}

fn entries() -> Vec<Entry> {
    parse(if crate::i18n::english() { include_str!("../assets/changelog/en.md") } else { include_str!("../assets/changelog/pl.md") })
}

/// Wersje do pokazania: nowsze niż `seen` (najwyżej ta launchera). Puste `seen` = tylko bieżąca.
fn unseen(all: Vec<Entry>, seen: &str) -> Vec<Entry> {
    all.into_iter().filter(|e| !newer(e.version, VERSION) && if seen.is_empty() { e.version == VERSION } else { newer(e.version, seen) }).collect()
}

impl NyxApp {
    /// Przy starcie: po aktualizacji przygotuj okno i zapamiętaj wersję, żeby pokazało się tylko raz.
    pub fn init_news(&mut self) {
        if self.settings.seen_version == VERSION {
            return;
        }
        // nowy użytkownik nie potrzebuje listy zmian
        if self.settings.onboarded {
            let seen = self.settings.seen_version.clone();
            if !unseen(entries(), &seen).is_empty() {
                self.news = Some(seen);
            }
        }
        self.settings.seen_version = VERSION.into();
        self.save_settings();
    }

    /// Otwórz całą historię zmian (O Nyx).
    pub fn show_all_news(&mut self) {
        self.news = Some("0".into());
    }

    pub fn news_modal(&mut self, ctx: &egui::Context) {
        let Some(seen) = self.news.clone() else { return };
        let list = unseen(entries(), &seen);
        let mut close = false;
        let modal = egui::Modal::new(egui::Id::new("news"))
            .frame(theme::card_frame().fill(theme::surface()).corner_radius(theme::r(24)).inner_margin(Margin::same(26)));
        let resp = modal.show(ctx, |ui| {
            ui.set_width(460.0);
            ui.label(RichText::new(t("Co nowego")).font(theme::bold(24.0)).color(theme::strong()));
            ui.add_space(8.0);
            ScrollArea::vertical().max_height((ctx.screen_rect().height() - 230.0).clamp(160.0, 420.0)).show(ui, |ui| {
                ui.set_width(ui.available_width());
                for (i, e) in list.iter().enumerate() {
                    if i > 0 {
                        ui.add_space(14.0);
                    }
                    ui.label(RichText::new(format!("v{}", e.version)).font(theme::semibold(12.5)).color(theme::accent_text()));
                    ui.label(RichText::new(e.title).font(theme::semibold(16.0)).color(theme::strong()));
                    ui.add_space(4.0);
                    for item in &e.items {
                        ui.horizontal_top(|ui| {
                            let (dot, _) = ui.allocate_exact_size(vec2(12.0, 20.0), egui::Sense::hover());
                            ui.painter().circle_filled(dot.center() - vec2(2.0, 0.0), 2.5, theme::accent());
                            ui.add(egui::Label::new(RichText::new(*item).size(13.5).color(theme::text())).wrap());
                        });
                    }
                }
            });
            ui.add_space(16.0);
            ui.vertical_centered(|ui| {
                close = theme::primary(ui, t("Super"), vec2(160.0, 42.0)).clicked();
            });
        });
        if close || resp.should_close() {
            self.news = None;
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn both_languages_match_and_cover_this_version() {
        let (pl, en) = (parse(include_str!("../assets/changelog/pl.md")), parse(include_str!("../assets/changelog/en.md")));
        assert_eq!(pl.first().unwrap().version, VERSION, "dopisz zmiany do assets/changelog");
        assert_eq!(pl.len(), en.len());
        for (a, b) in pl.iter().zip(&en) {
            assert_eq!(a.version, b.version);
            assert_eq!(a.items.len(), b.items.len(), "{}", a.version);
        }
    }

    #[test]
    fn shows_only_what_was_not_seen() {
        let src = || vec![Entry { version: VERSION, title: "", items: vec![] }, Entry { version: "0.0.2", title: "", items: vec![] }, Entry { version: "0.0.1", title: "", items: vec![] }];
        assert_eq!(unseen(src(), "").len(), 1);
        assert_eq!(unseen(src(), "0.0.1").len(), 2);
        assert_eq!(unseen(src(), VERSION).len(), 0);
        assert_eq!(unseen(vec![Entry { version: "999.0.0", title: "", items: vec![] }], "0.0.1").len(), 0);
    }
}
