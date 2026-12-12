fn main() {
    let dir = std::path::PathBuf::from(std::env::args().nth(1).unwrap());
    let (mut n, mut ic) = (0, 0);
    for e in std::fs::read_dir(&dir).unwrap().flatten() {
        let p = e.path();
        if !p.to_string_lossy().contains(".jar") { continue }
        n += 1;
        match nyx_core::instance::mod_meta(&p) {
            Some(m) => { if m.icon.is_some() { ic += 1 } println!("{:40} icon={:<6} {}", m.name, m.icon.as_ref().map(|b| b.len()).unwrap_or(0), m.version) }
            None => println!("?? {}", p.display()),
        }
    }
    println!("{ic}/{n} z ikoną");
}
