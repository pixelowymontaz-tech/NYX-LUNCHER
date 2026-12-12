use nyx_core::{fabric, import, instance::{self, Loader}, net, paths::Paths, Event, Sink};
use std::sync::Arc;
fn main() -> anyhow::Result<()> {
    let target = std::env::args().nth(1).unwrap_or("1.21.11".into());
    let paths = Paths::new(); let client = net::client();
    let profiles = import::find_profiles();
    for p in &profiles { println!("found: {} [{}] mods={}", p.name, p.source, p.mods); }
    let prof = profiles.iter().find(|p| p.source == "Modrinth App" && p.mods > 0).expect("no profile").clone();
    let jars: Vec<_> = std::fs::read_dir(prof.dir.join("mods"))?.flatten().map(|e| e.path()).filter(|p| p.extension().is_some_and(|e| e=="jar")).collect();
    let found = nyx_core::modrinth::identify(&client, &jars)?;
    println!("identified {}/{} ; source version guess = {:?}", found.len(), jars.len(), nyx_core::modrinth::guess_version(&found));
    let sink: Sink = Arc::new(|e| match e { Event::Stage(s) => println!("== {s}"), Event::Log(l) if l.contains("Instaluję") || l.contains(": ") => println!("{l}"), _ => {} });
    let loader = Loader::Fabric { version: fabric::loader_versions(&client)?.into_iter().find(|l| l.stable).unwrap().version };
    let mut p2 = prof.clone(); p2.name = format!("TEST-{}", prof.name);
    let (inst, ok, failed) = import::import(&client, &paths, &p2, &target, loader, false, &sink)?;
    println!("RESULT -> {target}: {ok} ok, failed={:?}", failed);
    println!("mods now: {}", instance::list_mods(&inst).len());
    instance::delete(&inst)?;
    Ok(())
}
