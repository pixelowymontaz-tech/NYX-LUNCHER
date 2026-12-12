//! Ikony i nazwy modów (z .jar) oraz paczek zasobów (pack.png) – wczytywane w tle, raz na plik.

use eframe::egui;
use std::collections::{HashMap, HashSet};
use std::path::{Path, PathBuf};
use std::sync::atomic::{AtomicBool, Ordering};
use std::sync::{Arc, Mutex, OnceLock};

/// Gotowe do rysowania dane moda.
pub struct ModUi {
    pub name: String,
    pub version: String,
    pub description: String,
    /// (uri, bajty PNG) dla egui::Image
    pub icon: Option<(String, egui::load::Bytes)>,
}

#[derive(Default)]
struct Store {
    done: HashMap<PathBuf, Option<Arc<ModUi>>>,
    queued: HashSet<PathBuf>,
    queue: Vec<PathBuf>,
}

static STORE: OnceLock<Mutex<Store>> = OnceLock::new();
static RUNNING: AtomicBool = AtomicBool::new(false);

fn store() -> &'static Mutex<Store> {
    STORE.get_or_init(|| Mutex::new(Store::default()))
}

/// `None` = jeszcze się wczytuje, `Some(None)` = brak danych (np. mod bez fabric.mod.json).
pub fn get(ctx: &egui::Context, path: &Path) -> Option<Option<Arc<ModUi>>> {
    let mut s = store().lock().unwrap();
    if let Some(v) = s.done.get(path) {
        return Some(v.clone());
    }
    if s.queued.insert(path.to_path_buf()) {
        s.queue.push(path.to_path_buf());
    }
    drop(s);
    if !RUNNING.swap(true, Ordering::SeqCst) {
        let ctx = ctx.clone();
        std::thread::spawn(move || {
            loop {
                let next = store().lock().unwrap().queue.pop();
                let Some(p) = next else { break };
                let is_pack = p.parent().and_then(|d| d.file_name()).is_some_and(|n| n == "resourcepacks");
                let meta = if is_pack {
                    nyx_core::packs::meta(&p).map(|m| nyx_core::instance::ModMeta {
                        name: String::new(),
                        version: String::new(),
                        description: m.description,
                        icon: m.icon,
                    })
                } else {
                    nyx_core::instance::mod_meta(&p)
                };
                let ui = meta.map(|m| {
                    Arc::new(ModUi {
                        name: m.name,
                        version: m.version,
                        description: m.description,
                        icon: m.icon.map(|b| (format!("bytes://nyx-mod-icon/{}", p.display()), egui::load::Bytes::from(b))),
                    })
                });
                let mut s = store().lock().unwrap();
                s.queued.remove(&p);
                s.done.insert(p, ui);
                drop(s);
                ctx.request_repaint();
            }
            RUNNING.store(false, Ordering::SeqCst);
            // coś mogło dojść do kolejki w ostatniej chwili
            if !store().lock().unwrap().queue.is_empty() {
                ctx.request_repaint();
            }
        });
    }
    None
}
