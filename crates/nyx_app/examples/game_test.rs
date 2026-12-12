//! Test: uruchom wybraną instancję tak jak launcher (z kontem, modem Nyx i optymalizacją).
use nyx_core::{install, instance, launch::{self, LaunchAuth}, net, nyxmod, paths::Paths, settings::Settings, Event, Sink};
use std::sync::Arc;
fn main() -> anyhow::Result<()> {
    let name = std::env::args().nth(1).unwrap_or("1.21.11".into());
    let paths = Paths::new();
    let client = net::client();
    let mut settings = Settings::load(&paths);
    if let Ok(extra) = std::env::var("NYX_JVM") { settings.jvm_args = format!("{} {extra}", settings.jvm_args); }
    if let Ok(extra) = std::env::var("NYX_GAME") { settings.game_args = extra; }
    // testy zawsze w oknie 1280×720 (nie na pełnym ekranie)
    settings.fullscreen = false;
    settings.width = 1280;
    settings.height = 720;
    let inst = instance::list(&paths).into_iter().find(|i| i.name == name).expect("brak instancji");
    let mut store = nyx_auth::AccountStore::load(&paths.accounts_file());
    let mut acc = store.selected().cloned().expect("brak konta");
    if acc.is_expired() { acc = nyx_auth::msa::refresh(&client, &acc)?; store.upsert(acc.clone()); store.save()?; }
    let sink: Sink = Arc::new(|e| match e { Event::Stage(s) => println!("== {s}"), Event::Log(l) => { if l.contains("Nyx") || l.contains("ERROR") || l.contains("Exception") { println!("{l}") } } _ => {} });
    let prep = install::prepare(&client, &paths, &inst, None, &sink)?;
    nyxmod::prepare(&client, &inst, &settings, settings.accent, &sink)?;
    let auth = LaunchAuth { name: acc.name.clone(), uuid: acc.id.clone(), access_token: acc.access_token.clone(), xuid: acc.xuid.clone().unwrap_or("0".into()), user_type: acc.user_type().into() };
    let mut child = launch::spawn(&prep, &inst, &auth, &settings, &sink)?;
    println!("PID {}", child.id());
    let secs: u64 = std::env::var("NYX_SECS").ok().and_then(|s| s.parse().ok()).unwrap_or(70);
    std::thread::sleep(std::time::Duration::from_secs(secs));
    let _ = child.kill();
    println!("done");
    Ok(())
}
