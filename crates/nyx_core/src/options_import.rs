//! Import ustawień Minecrafta z innych launcherów: oficjalnego, Lunar Client (też profil Badlion),
//! Modrinth App, CurseForge, Prism i MultiMC.
//!
//! Przenosi `options.txt` (klawisze, grafika, dźwięk, czułość…), listę serwerów (`servers.dat`)
//! i opcjonalnie paczki zasobów. Nadpisane pliki dostają kopię `.nyx-bak`.

use anyhow::{Context, Result};
use std::path::{Path, PathBuf};

#[derive(Debug, Clone)]
pub struct Source {
    /// Np. „Lunar Client · 1.21”.
    pub label: String,
    pub launcher: &'static str,
    pub dir: PathBuf,
    pub has_servers: bool,
    pub packs: usize,
    /// Wersja zapisu ustawień (pole `version:` w options.txt).
    pub data_version: Option<u32>,
}

#[derive(Debug, Clone, Copy)]
pub struct What {
    pub options: bool,
    pub servers: bool,
    pub packs: bool,
}

fn home() -> Option<PathBuf> {
    dirs::home_dir()
}

fn appdata() -> Option<PathBuf> {
    dirs::config_dir() // %APPDATA% na Windows
}

fn data_version(dir: &Path) -> Option<u32> {
    let s = std::fs::read_to_string(dir.join("options.txt")).ok()?;
    s.lines().find_map(|l| l.strip_prefix("version:")).and_then(|v| v.trim().parse().ok())
}

fn source(label: String, launcher: &'static str, dir: PathBuf) -> Option<Source> {
    if !dir.join("options.txt").is_file() {
        return None;
    }
    let packs = std::fs::read_dir(dir.join("resourcepacks")).map(|r| r.count()).unwrap_or(0);
    Some(Source {
        label,
        launcher,
        has_servers: dir.join("servers.dat").is_file(),
        packs,
        data_version: data_version(&dir),
        dir,
    })
}

fn subdirs(dir: &Path) -> Vec<PathBuf> {
    let mut v: Vec<PathBuf> = std::fs::read_dir(dir).into_iter().flatten().flatten().map(|e| e.path()).filter(|p| p.is_dir()).collect();
    v.sort();
    v
}

fn name(p: &Path) -> String {
    p.file_name().map(|n| n.to_string_lossy().to_string()).unwrap_or_default()
}

/// Znajdź ustawienia Minecrafta z innych launcherów na tym komputerze.
pub fn sources() -> Vec<Source> {
    let mut out = Vec::new();
    if let Some(a) = appdata() {
        out.extend(source("Minecraft Launcher (.minecraft)".into(), "Minecraft", a.join(".minecraft")));
        for p in subdirs(&a.join("ModrinthApp").join("profiles")) {
            out.extend(source(format!("Modrinth App · {}", name(&p)), "Modrinth", p));
        }
        for root in ["PrismLauncher", "MultiMC", "PolyMC"] {
            for p in subdirs(&a.join(root).join("instances")) {
                let mc = if p.join(".minecraft").is_dir() { p.join(".minecraft") } else { p.join("minecraft") };
                out.extend(source(format!("{root} · {}", name(&p)), "Prism", mc));
            }
        }
        out.extend(source("Feather Client".into(), "Feather", a.join(".feather")));
    }
    if let Some(h) = home() {
        for p in subdirs(&h.join(".lunarclient").join("profiles")) {
            let n = name(&p);
            let label = match n.strip_prefix("badlion-") {
                Some(v) => format!("Badlion Client · {v}"),
                None => format!("Lunar Client · {n}"),
            };
            out.extend(source(label, "Lunar", p));
        }
        for p in subdirs(&h.join("curseforge").join("minecraft").join("Instances")) {
            out.extend(source(format!("CurseForge · {}", name(&p)), "CurseForge", p));
        }
    }
    out
}

fn backup(file: &Path) {
    if file.is_file() {
        let _ = std::fs::copy(file, file.with_extension(format!(
            "{}.nyx-bak",
            file.extension().map(|e| e.to_string_lossy().to_string()).unwrap_or_default()
        )));
    }
}

/// Połącz options.txt: wszystkie wpisy ze źródła; wpisy, których źródło nie ma, zostają z instancji.
/// Pole `version:` bierzemy ze źródła – Minecraft sam przerobi stare zapisy klawiszy na nowe.
fn merge_options(src: &Path, dst: &Path) -> Result<usize> {
    let s = std::fs::read_to_string(src).context("odczyt options.txt")?;
    let mut keys: Vec<(String, String)> = Vec::new();
    let put = |k: &str, v: &str, keys: &mut Vec<(String, String)>| match keys.iter_mut().find(|(kk, _)| kk == k) {
        Some(e) => e.1 = v.to_string(),
        None => keys.push((k.to_string(), v.to_string())),
    };
    if let Ok(d) = std::fs::read_to_string(dst) {
        for l in d.lines() {
            if let Some((k, v)) = l.split_once(':') {
                put(k, v, &mut keys);
            }
        }
    }
    let mut n = 0;
    for l in s.lines() {
        if let Some((k, v)) = l.split_once(':') {
            put(k, v, &mut keys);
            n += 1;
        }
    }
    backup(dst);
    let text: String = keys.iter().map(|(k, v)| format!("{k}:{v}\n")).collect();
    std::fs::write(dst, text)?;
    Ok(n)
}

/// Przenieś wybrane ustawienia do folderu instancji. Zwraca krótkie podsumowanie.
pub fn import(src: &Source, inst_dir: &Path, what: What) -> Result<String> {
    std::fs::create_dir_all(inst_dir)?;
    let mut done = Vec::new();
    if what.options {
        let n = merge_options(&src.dir.join("options.txt"), &inst_dir.join("options.txt"))?;
        done.push(format!("{n} ustawień"));
    }
    if what.servers && src.has_servers {
        let dst = inst_dir.join("servers.dat");
        backup(&dst);
        std::fs::copy(src.dir.join("servers.dat"), &dst).context("lista serwerów")?;
        done.push("lista serwerów".into());
    }
    if what.packs {
        let to = inst_dir.join("resourcepacks");
        std::fs::create_dir_all(&to)?;
        let mut n = 0;
        for e in std::fs::read_dir(src.dir.join("resourcepacks")).into_iter().flatten().flatten() {
            let p = e.path();
            let dst = to.join(e.file_name());
            if dst.exists() {
                continue;
            }
            if p.is_file() {
                if std::fs::copy(&p, &dst).is_ok() {
                    n += 1;
                }
            } else if p.is_dir() && copy_dir(&p, &dst).is_ok() {
                n += 1;
            }
        }
        done.push(format!("{n} paczek zasobów"));
    }
    Ok(done.join(", "))
}

fn copy_dir(from: &Path, to: &Path) -> Result<()> {
    std::fs::create_dir_all(to)?;
    for e in std::fs::read_dir(from)?.flatten() {
        let p = e.path();
        let d = to.join(e.file_name());
        if p.is_dir() {
            copy_dir(&p, &d)?;
        } else {
            std::fs::copy(&p, &d)?;
        }
    }
    Ok(())
}
