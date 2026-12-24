//! Tłumaczenia. Kluczem jest polski tekst; brak tłumaczenia = polski.

use std::collections::HashMap;
use std::sync::atomic::{AtomicU8, Ordering};
use std::sync::LazyLock;

/// (kod, nazwa po angielsku, nazwa natywna)
pub const LANGUAGES: &[(&str, &str, &str)] = &[("pl", "Polish", "Polski"), ("en", "English", "English")];

static LANG: AtomicU8 = AtomicU8::new(0);

pub fn set_language(code: &str) {
    LANG.store(if code == "en" { 1 } else { 0 }, Ordering::Relaxed);
}

pub fn english() -> bool {
    LANG.load(Ordering::Relaxed) == 1
}

static EN: LazyLock<HashMap<&'static str, &'static str>> = LazyLock::new(|| include!("i18n_en.in").into_iter().collect());

pub fn t(pl: &str) -> &str {
    if LANG.load(Ordering::Relaxed) == 1 {
        if let Some(en) = EN.get(pl) {
            return en;
        }
    }
    pl
}
