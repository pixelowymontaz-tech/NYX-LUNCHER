//! Rdzeń NyxClient: wszystko, co dzieje się między kliknięciem „Graj” a oknem gry.

pub mod bundles;
pub mod fabric;
pub mod import;
pub mod install;
pub mod instance;
pub mod java;
pub mod launch;
pub mod manifest;
pub mod modrinth;
pub mod net;
mod nyxjar;
pub mod nyxmod;
pub mod options_import;
pub mod packs;
pub mod paths;
pub mod settings;
pub mod update;

use std::sync::Arc;

/// Zdarzenia raportowane do interfejsu w trakcie długich operacji.
#[derive(Debug, Clone)]
pub enum Event {
    Stage(String),
    Progress { done: usize, total: usize },
    Log(String),
}

/// Odbiorca zdarzeń – UI podpina tu swój stan.
pub type Sink = Arc<dyn Fn(Event) + Send + Sync>;

pub(crate) fn stage(sink: &Sink, s: impl Into<String>) {
    let s = s.into();
    sink(Event::Log(format!("[Nyx] {s}")));
    sink(Event::Stage(s));
}

pub fn now() -> u64 {
    std::time::SystemTime::now()
        .duration_since(std::time::UNIX_EPOCH)
        .map(|d| d.as_secs())
        .unwrap_or(0)
}
