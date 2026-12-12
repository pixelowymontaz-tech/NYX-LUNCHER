use nyx_core::{instance::{self, Loader}, modrinth, net, paths::Paths, Event, Sink};
use std::sync::Arc;
fn main() -> anyhow::Result<()> {
    let paths = Paths::new(); let client = net::client();
    let inst = instance::create(&paths, "mods-test", "1.21.1", Loader::Fabric { version: "0.16.14".into() })?;
    let hits = modrinth::search(&client, "sodium", "1.21.1", "fabric")?;
    println!("search: {} hits, first = {}", hits.len(), hits.first().map(|h| h.title.as_str()).unwrap_or("-"));
    let sink: Sink = Arc::new(|e| if let Event::Log(s) = e { println!("{s}") });
    for p in modrinth::NYX_PACK { if let Err(e) = modrinth::install(&client, &inst, p, &sink) { println!("ERR {p}: {e:#}") } }
    for m in instance::list_mods(&inst) { println!("mod: {}", m.file_name) }
    instance::delete(&inst)?; Ok(())
}
