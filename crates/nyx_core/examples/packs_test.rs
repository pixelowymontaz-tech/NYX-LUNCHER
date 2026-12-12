use nyx_core::{instance, packs, paths::Paths};
fn main() {
    let paths = Paths::new();
    let mut inst = instance::list(&paths).into_iter().next().unwrap();
    inst.dir = std::path::PathBuf::from(std::env::args().nth(1).unwrap());
    std::fs::create_dir_all(&inst.dir).unwrap();
    std::fs::write(inst.dir.join("options.txt"), "lang:pl_pl\nresourcePacks:[\"vanilla\",\"fabric\"]\n").unwrap();
    let client = reqwest::blocking::Client::builder().user_agent("NyxClient-test").build().unwrap();
    let sink: nyx_core::Sink = std::sync::Arc::new(|e| println!("{e:?}"));
    let f = packs::install(&client, &inst, "fresh-animations", &sink).unwrap();
    for p in packs::list(&inst) { println!("{:?}", p); }
    let m = packs::meta(&packs::packs_dir(&inst).join(&f)).unwrap();
    println!("desc={:?} icon={:?}", m.description, m.icon.map(|b| b.len()));
    println!("{}", std::fs::read_to_string(inst.dir.join("options.txt")).unwrap());
    packs::delete(&inst, &f).unwrap();
    println!("after delete: {:?} / {}", packs::list(&inst), std::fs::read_to_string(inst.dir.join("options.txt")).unwrap());
}
