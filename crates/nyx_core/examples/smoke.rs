//! Test: przygotuj i uruchom instancję, sprawdź że gra wystartowała.
//! cargo run -p nyx_core --example smoke -- 1.21.1 fabric
use nyx_core::{fabric, install, instance::{self, Loader}, launch::{self, LaunchAuth}, paths::Paths, settings::Settings, net, Event, Sink};
use std::sync::{Arc, Mutex};
use std::time::{Duration, Instant};

fn main() -> anyhow::Result<()> {
    let args: Vec<String> = std::env::args().collect();
    let mc = args.get(1).cloned().unwrap_or("1.21.1".into());
    let fabric_on = args.get(2).map(|s| s == "fabric").unwrap_or(false);
    let paths = Paths::new();
    let client = net::client();
    let loader = if fabric_on {
        Loader::Fabric { version: fabric::loader_versions(&client)?.into_iter().find(|l| l.stable).unwrap().version }
    } else { Loader::Vanilla };
    let inst = instance::create(&paths, &format!("smoke-{mc}"), &mc, loader)?;
    let lines = Arc::new(Mutex::new(Vec::<String>::new()));
    let l2 = lines.clone();
    let sink: Sink = Arc::new(move |e| match e {
        Event::Log(s) => { println!("{s}"); l2.lock().unwrap().push(s) }
        Event::Stage(s) => println!("== {s}"),
        Event::Progress { done, total } => if done == total { println!("   {done}/{total}") },
    });
    let t = Instant::now();
    let prep = install::prepare(&client, &paths, &inst, None, &sink)?;
    println!("prepared in {:?}", t.elapsed());
    let acc = nyx_auth_like();
    let mut child = launch::spawn(&prep, &inst, &acc, &Settings::default(), &sink)?;
    let start = Instant::now();
    let ok = loop {
        std::thread::sleep(Duration::from_millis(500));
        if let Some(st) = child.try_wait()? { println!("EXITED EARLY: {st}"); break false; }
        let l = lines.lock().unwrap();
        if l.iter().any(|s| s.contains("Backend library") || s.contains("Sound engine started") || s.contains("Created:") || s.contains("LWJGL Version")) { break true; }
        if start.elapsed() > Duration::from_secs(120) { break false; }
    };
    std::thread::sleep(Duration::from_secs(3));
    let _ = child.kill();
    let _ = instance::delete(&inst);
    println!("RESULT {mc} fabric={fabric_on}: {}", if ok { "GAME STARTED" } else { "FAILED" });
    Ok(())
}
fn nyx_auth_like() -> LaunchAuth {
    LaunchAuth { name: "NyxTest".into(), uuid: "5b6f1e6a2c3d3e4f8a9b0c1d2e3f4a5b".into(), access_token: "0".into(), xuid: "0".into(), user_type: "legacy".into() }
}
