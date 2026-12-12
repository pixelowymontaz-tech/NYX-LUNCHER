mod browse;
mod console;
mod home;
mod onboarding;
mod settings;
mod versions;
mod wardrobe;

/// "1 h 23 min" z sekund.
pub fn play_time(secs: u64) -> String {
    let (h, m) = (secs / 3600, (secs % 3600) / 60);
    if h > 0 {
        format!("{h} h {m} min")
    } else {
        format!("{m} min")
    }
}

/// "2 dni temu" z czasu unix.
pub fn ago(ts: Option<u64>) -> String {
    let Some(ts) = ts else { return "jeszcze nie grano".into() };
    let d = nyx_core::now().saturating_sub(ts);
    match d {
        0..=59 => "przed chwilą".into(),
        60..=3599 => format!("{} min temu", d / 60),
        3600..=86_399 => format!("{} h temu", d / 3600),
        _ => format!("{} dni temu", d / 86_400),
    }
}
