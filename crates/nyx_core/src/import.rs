//! Import z innych launcherów (Modrinth App, oficjalny .minecraft).
//! Mody są rozpoznawane po hashu i instalowane od nowa w wersji pasującej
//! do wybranej wersji Minecrafta – więc 1.21.8 → 1.21.11 „samo się dobiera”.

use crate::instance::{self, Instance, Loader};
use crate::modrinth;
use crate::paths::Paths;
use crate::{stage, Event, Sink};
use anyhow::Result;
use reqwest::blocking::Client;
use std::fs;
use std::path::{Path, PathBuf};

#[derive(Debug, Clone)]
pub struct ExternalProfile {
    pub source: &'static str,
    pub name: String,
    pub dir: PathBuf,
    pub mods: usize,
}

fn count_mods(dir: &Path) -> usize {
    fs::read_dir(dir.join("mods"))
        .into_iter()
        .flatten()
        .flatten()
        .filter(|e| e.file_name().to_string_lossy().ends_with(".jar"))
        .count()
}

/// Znajdź profile innych launcherów na tym komputerze.
pub fn find_profiles() -> Vec<ExternalProfile> {
    let mut out = Vec::new();
    if let Some(data) = dirs::data_dir() {
        for app in ["ModrinthApp", "com.modrinth.theseus"] {
            for entry in fs::read_dir(data.join(app).join("profiles")).into_iter().flatten().flatten() {
                if entry.path().is_dir() {
                    out.push(ExternalProfile {
                        source: "Modrinth App",
                        name: entry.file_name().to_string_lossy().into_owned(),
                        mods: count_mods(&entry.path()),
                        dir: entry.path(),
                    });
                }
            }
        }
        let mc = data.join(".minecraft");
        if mc.join("options.txt").exists() {
            out.push(ExternalProfile { source: "Minecraft Launcher", name: ".minecraft".into(), mods: count_mods(&mc), dir: mc });
        }
    }
    out
}

/// Pliki konfiguracji grafiki i optymalizacji, których nie przenosimy –
/// w nowej instancji obowiązują ustawienia Nyx (Sodium, Distant Horizons, culling…).
const OUR_CONFIGS: &[&str] = &[
    "sodium-options.json",
    "sodium-extra-options.json",
    "sodium-mixins.properties",
    "distanthorizons.toml",
    "immediatelyfast.json",
    "entityculling.json",
    "moreculling.toml",
    "modernfix-mixins.properties",
    "lithium.properties",
    "ferritecore.mixin.properties",
    "dynamic_fps.json",
    "c2me.toml",
];

fn copy_dir(from: &Path, to: &Path, skip: &dyn Fn(&str) -> bool) -> std::io::Result<()> {
    fs::create_dir_all(to)?;
    for entry in fs::read_dir(from)?.flatten() {
        let name = entry.file_name().to_string_lossy().to_lowercase();
        if skip(&name) {
            continue;
        }
        let target = to.join(entry.file_name());
        if entry.path().is_dir() {
            copy_dir(&entry.path(), &target, skip)?;
        } else if !target.exists() {
            fs::copy(entry.path(), target)?;
        }
    }
    Ok(())
}

/// Nasze ustawienia grafiki w options.txt: mało prawdziwych chunków (resztę robią fake chunki),
/// FPS bez limitu i bez V-Sync. Reszta opcji (klawisze, dźwięk, skórka…) zostaje z importu.
pub fn tune_options(inst: &Instance) {
    let path = inst.dir.join("options.txt");
    let ours = [
        ("renderDistance", "10"),
        ("simulationDistance", "8"),
        ("maxFps", "260"),
        ("enableVsync", "false"),
    ];
    let old = fs::read_to_string(&path).unwrap_or_default();
    let mut out = Vec::new();
    let mut seen = std::collections::HashSet::new();
    for line in old.lines() {
        let key = line.split(':').next().unwrap_or("");
        if let Some((k, v)) = ours.iter().find(|(k, _)| *k == key) {
            out.push(format!("{k}:{v}"));
            seen.insert(*k);
        } else {
            out.push(line.to_string());
        }
    }
    for (k, v) in ours {
        if !seen.contains(k) {
            out.push(format!("{k}:{v}"));
        }
    }
    let _ = fs::write(&path, out.join("\n") + "\n");
}

/// Przenieś ustawienia (options.txt, serwery, paczki zasobów i shaderów; opcjonalnie światy).
pub fn copy_settings(from: &Path, inst: &Instance, worlds: bool) {
    for file in ["options.txt", "servers.dat"] {
        let _ = fs::copy(from.join(file), inst.dir.join(file));
    }
    let mut dirs = vec!["resourcepacks", "shaderpacks", "config"];
    if worlds {
        dirs.push("saves");
    }
    for d in dirs {
        if from.join(d).is_dir() {
            let skip = |name: &str| d == "config" && OUR_CONFIGS.contains(&name);
            let _ = copy_dir(&from.join(d), &inst.dir.join(d), &skip);
        }
    }
    tune_options(inst);
}

/// Utwórz instancję z profilu innego launchera.
pub fn import(
    client: &Client,
    paths: &Paths,
    profile: &ExternalProfile,
    mc_version: &str,
    loader: Loader,
    worlds: bool,
    sink: &Sink,
) -> Result<(Instance, usize, Vec<String>)> {
    let inst = instance::create(paths, &profile.name, mc_version, loader)?;
    stage(sink, format!("Kopiowanie ustawień z {}", profile.source));
    copy_settings(&profile.dir, &inst, worlds);

    let jars: Vec<PathBuf> = fs::read_dir(profile.dir.join("mods"))
        .into_iter()
        .flatten()
        .flatten()
        .map(|e| e.path())
        .filter(|p| p.extension().is_some_and(|e| e == "jar"))
        .collect();
    if jars.is_empty() || inst.loader.modrinth_name().is_none() {
        return Ok((inst, 0, vec![]));
    }
    stage(sink, "Rozpoznawanie modów");
    let found = modrinth::identify(client, &jars)?;
    let unknown = jars.len() - found.len();
    if unknown > 0 {
        sink(Event::Log(format!("[Nyx] {unknown} modów spoza Modrinth – pominięte")));
    }
    // mody gryzące się z naszym zestawem pomijamy; duplikaty pakietu Wydajność instalują się raz
    let mut projects: Vec<String> = Vec::new();
    for f in found {
        if let Some(c) = crate::nyxmod::CONFLICTS.iter().find(|c| c.0 == f.project_id) {
            sink(Event::Log(format!("[Nyx] Pomijam {} – zastępuje go optymalizacja Nyx", c.1)));
        } else if !projects.contains(&f.project_id) {
            projects.push(f.project_id);
        }
    }
    stage(sink, format!("Instalowanie {} modów dla {mc_version}", projects.len()));
    let failed = modrinth::install_all(client, &inst, &projects, sink);
    Ok((inst, projects.len() - failed.len(), failed))
}
