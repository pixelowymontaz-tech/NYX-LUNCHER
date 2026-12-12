// Ikona i opis pliku NyxLauncher.exe (zasób Windows).
fn main() {
    println!("cargo:rerun-if-changed=assets/logo/icon.ico");
    if std::env::var("CARGO_CFG_TARGET_OS").as_deref() == Ok("windows") {
        let mut res = winresource::WindowsResource::new();
        res.set_icon("assets/logo/icon.ico");
        res.set("ProductName", "Nyx Launcher");
        res.set("FileDescription", "Nyx Launcher");
        if let Err(e) = res.compile() {
            println!("cargo:warning=Brak ikony exe: {e}");
        }
    }
}
