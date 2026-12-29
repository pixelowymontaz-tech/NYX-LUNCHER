//! Mod Nyx w grze: wbudowany w launcher, dokładany do instancji Fabric,
//! razem z pakietem modów wydajnościowych przy pierwszym starcie.

use crate::instance::Instance;
use crate::modrinth;
use crate::nyxjar;
use crate::settings::Settings;
use crate::{stage, Event, Sink};
use anyhow::Result;
use reqwest::blocking::Client;
use serde_json::json;
use std::fs;

const NYX_FILE: &str = "nyx-1.0.0.jar";
/// Wersje Minecrafta, dla których mod jest zbudowany.
pub const SUPPORTED: &[&str] = &["1.21.11", "1.21.4"];

/// Mody, z których bierze się większość FPS (jak w OneClient).
pub const PERFORMANCE: &[&str] = &[
    "sodium",
    "lithium",
    "ferrite-core",
    "entityculling",
    "immediatelyfast",
    "modernfix",
    "moreculling",
];

/// Bez tych modów FPS spada kilka razy: jeśli kiedyś się nie pobrały, launcher próbuje przy każdym starcie.
const CORE_FPS: &[(&str, &str)] =
    &[("AANobbMI", "Sodium"), ("gvQqBUqZ", "Lithium"), ("5ZwdcRci", "ImmediatelyFast"), ("NNAgCjsB", "EntityCulling"), ("uXXizFIs", "FerriteCore")];

/// Mody na FPS, które nigdy się nie zainstalowały (usunięte ręcznie zostają w indeksie, więc nie wracają).
fn missing_core(index: &std::collections::HashMap<String, String>) -> Vec<(&'static str, &'static str)> {
    CORE_FPS.iter().filter(|(id, _)| !index.contains_key(*id)).copied().collect()
}

/// Wersja pakietu Wydajność – podbij, gdy dochodzą nowe mody, żeby trafiły też do starszych instancji.
const PERF_REV: &str = "2";

/// Distant Horizons (fake chunki) – usunięty z Nyx: zabierał większość FPS. Launcher kasuje go z instancji.
pub const FAR_CHUNKS: &str = "uCdwusMi";
/// Blur+ – rozmyte tło GUI (ekwipunek, skrzynki); domyślnie zamiast rozmycia z Nyx.
pub const BLUR_PLUS: &str = "NK39zBp2";
/// Gryzą się z naszym zestawem: VulkanMod (zastępuje renderer Sodium) i Voxy (drugi system LOD).
pub const CONFLICTS: &[(&str, &str)] = &[("JYQhtZtO", "VulkanMod"), ("fxxUqruK", "Voxy")];

/// Usuń Distant Horizons z instancji: jar (też wyłączony), wpis w indeksie, konfigurację i zapisane LOD-y.
fn remove_far_chunks(inst: &Instance, mods: &std::path::Path, sink: &Sink) {
    let mut removed = false;
    let mut index = modrinth::installed_index(inst);
    if let Some(file) = index.remove(FAR_CHUNKS) {
        let base = file.trim_end_matches(".disabled").to_string();
        let _ = fs::remove_file(mods.join(&base));
        let _ = fs::remove_file(mods.join(format!("{base}.disabled")));
        let _ = crate::paths::write_json(&mods.join(".nyx-index.json"), &index);
        removed = true;
    }
    for entry in fs::read_dir(mods).into_iter().flatten().flatten() {
        let name = entry.file_name().to_string_lossy().to_lowercase();
        if name.starts_with("distanthorizons") && (name.ends_with(".jar") || name.ends_with(".jar.disabled")) {
            removed |= fs::remove_file(entry.path()).is_ok();
        }
    }
    // zapisane dane: LOD-y z serwerów, LOD-y światów jednoosobowych i konfiguracja
    let data = inst.dir.join("Distant_Horizons_server_data");
    if data.exists() {
        removed |= fs::remove_dir_all(&data).is_ok();
    }
    for entry in fs::read_dir(inst.dir.join("saves")).into_iter().flatten().flatten() {
        for f in fs::read_dir(entry.path().join("data")).into_iter().flatten().flatten() {
            if f.file_name().to_string_lossy().starts_with("DistantHorizons") && f.path().is_file() {
                removed |= fs::remove_file(f.path()).is_ok();
            }
        }
    }
    for cfg in ["DistantHorizons.toml", "distanthorizons.toml"] {
        let _ = fs::remove_file(inst.dir.join("config").join(cfg));
    }
    if removed {
        sink(Event::Log("[Nyx] Usunięto Distant Horizons (fake chunki) i jego zapisane dane".into()));
    }
}

pub fn supported(mc: &str) -> bool {
    SUPPORTED.contains(&mc)
}

/// Znacznik „bez moda Nyx” w folderze instancji.
const OFF_MARKER: &str = ".nyx-off";

/// Czy to plik moda Nyx (włączony albo wyłączony).
pub fn is_nyx_file(file_name: &str) -> bool {
    file_name.trim_end_matches(".disabled") == NYX_FILE
}

/// Czy użytkownik usunął moda Nyx z tej instancji.
pub fn removed(inst: &Instance) -> bool {
    inst.dir.join(OFF_MARKER).exists()
}

/// Usuń moda Nyx z tej instancji na stałe: launcher nie dołoży go przy starcie. Ustawienia moda zostają.
pub fn remove(inst: &Instance) -> Result<()> {
    fs::write(inst.dir.join(OFF_MARKER), "")?;
    for file in [NYX_FILE.to_string(), format!("{NYX_FILE}.disabled")] {
        let path = inst.mods_dir().join(file);
        if path.exists() {
            fs::remove_file(path)?;
        }
    }
    Ok(())
}

/// Przywróć moda Nyx w tej instancji – plik wraca przy najbliższym starcie gry.
pub fn restore(inst: &Instance) -> Result<()> {
    if removed(inst) {
        fs::remove_file(inst.dir.join(OFF_MARKER))?;
    }
    Ok(())
}

/// Przygotuj instancję przed startem gry.
pub fn prepare(client: &Client, inst: &Instance, settings: &Settings, accent: [u8; 3], sink: &Sink) -> Result<()> {
    if inst.loader.modrinth_name().is_none() {
        return Ok(());
    }
    let mods = inst.mods_dir();
    fs::create_dir_all(&mods)?;
    let jar = mods.join(NYX_FILE);
    let marker = inst.dir.join(".nyx-optimized");
    let first_run = !marker.exists();

    // znane konflikty: MoreCulling vs Cull Fewer Leaves (z pakietu), C2ME na Javie 21, poprawki z innych systemów
    // OneConfig i mody, które go wymagają (z indeksu instalacji)
    let mut index = modrinth::installed_index(inst);
    let before = index.len();
    index.retain(|pid, file| {
        if crate::bundles::ONECONFIG_MODS.contains(&pid.as_str()) {
            let _ = fs::remove_file(mods.join(file.as_str()));
            sink(Event::Log(format!("[Nyx] Usunięto {file} (wymaga OneConfig)")));
            false
        } else if CONFLICTS.iter().any(|c| c.0 == pid.as_str()) {
            let _ = fs::remove_file(mods.join(file.as_str()));
            sink(Event::Log(format!("[Nyx] Usunięto {file} (konflikt z Sodium)")));
            false
        } else {
            true
        }
    });
    if index.len() != before {
        let _ = crate::paths::write_json(&mods.join(".nyx-index.json"), &index);
    }
    // "capes-": stary moduł peleryn z innych klientów – zastąpiony pelerynami Nyx
    for prefix in ["capes-", "moreculling", "c2me-", "macos-input-fixes", "fix-keyboard-on-linux", "dynamic-fps", "oneconfig", "polycompose"] {
        for entry in fs::read_dir(&mods).into_iter().flatten().flatten() {
            let name = entry.file_name().to_string_lossy().to_lowercase();
            if name.starts_with(prefix) && (name.ends_with(".jar") || name.ends_with(".jar.disabled")) {
                let _ = fs::remove_file(entry.path());
                sink(Event::Log(format!("[Nyx] Usunięto konfliktowy mod {name}")));
            }
        }
    }

    // pakiet wydajnościowy – raz, przy pierwszym starcie
    if settings.optimize && first_run {
        stage(sink, "Optymalizacja: mody wydajnościowe");
        // mody wybrane w kreatorze (zawsze z pakietem Wydajność)
        let mut projects = settings.picked_mods.clone();
        for p in crate::bundles::performance() {
            if !projects.contains(&p) {
                projects.push(p);
            }
        }
        let failed = modrinth::install_all(client, inst, &projects, sink);
        if !failed.is_empty() {
            sink(Event::Log(format!("[Nyx] Brak wersji dla {}: {}", inst.mc_version, failed.join(", "))));
        }
    }

    // nowe mody wydajnościowe dochodzą też do starszych instancji – raz na wersję pakietu
    let perf_marker = inst.dir.join(".nyx-perf");
    if settings.optimize && !first_run && fs::read_to_string(&perf_marker).map(|v| v.trim() != PERF_REV).unwrap_or(true) {
        let idx = modrinth::installed_index(inst);
        let missing: Vec<String> = crate::bundles::performance().into_iter().filter(|p| !idx.contains_key(p)).collect();
        if !missing.is_empty() {
            stage(sink, "Optymalizacja: nowe mody wydajnościowe");
            let _ = modrinth::install_all(client, inst, &missing, sink);
        }
    }
    if settings.optimize {
        let _ = fs::write(&perf_marker, PERF_REV);
    }

    // coś się wcześniej nie pobrało (np. zerwany internet przy pierwszym starcie) – spróbuj jeszcze raz
    if settings.optimize && !first_run {
        for (pid, name) in missing_core(&modrinth::installed_index(inst)) {
            stage(sink, "Optymalizacja: brakujące mody wydajnościowe");
            if let Err(e) = modrinth::install(client, inst, pid, sink) {
                sink(Event::Log(format!("[Nyx] {name}: {e:#}")));
            }
        }
    }

    // Sodium i jego dodatki muszą iść w parze (Sodium Extra wymaga dokładnej wersji Sodium) – trzymaj je na najnowszych
    if settings.optimize {
        let idx = modrinth::installed_index(inst);
        for pid in ["AANobbMI", "PtjYWJkn"] {
            if idx.contains_key(pid) {
                if let Err(e) = modrinth::install(client, inst, pid, sink) {
                    sink(Event::Log(format!("[Nyx] {pid}: {e:#}")));
                }
            }
        }
    }

    if settings.optimize && !has_jar(&mods, "sodium-fabric") {
        sink(Event::Log("[Nyx] UWAGA: brak Sodium w tej instancji – FPS będą dużo niższe".into()));
    }

    // Blur+ – raz na instancję (jeśli ktoś go potem usunie, nie wraca)
    let blur_marker = inst.dir.join(".nyx-blurplus");
    if !blur_marker.exists() {
        if !modrinth::installed_index(inst).contains_key(BLUR_PLUS) && !has_jar(&mods, "blur-") {
            stage(sink, "Instalowanie Blur+");
            if let Err(e) = modrinth::install(client, inst, BLUR_PLUS, sink) {
                sink(Event::Log(format!("[Nyx] Blur+: {e:#}")));
            }
        }
        if modrinth::installed_index(inst).contains_key(BLUR_PLUS) || has_jar(&mods, "blur-") {
            let _ = fs::write(&blur_marker, "");
        }
    }

    // fake chunki (Distant Horizons) – nie ma ich w Nyx: usuń mod i jego zapisane dane
    remove_far_chunks(inst, &mods, sink);

    // dodatki sterowane z panelu Nyx (peleryny, inspekcja): wyłączone w grze = odłączone przy starcie
    let off = removed(inst);
    if !off {
        sync_addons(inst, &mods, sink);
    }

    // mod Nyx
    let nyx = nyxjar::JARS.iter().find(|e| e.mc == inst.mc_version).filter(|_| settings.nyx_mod && !off);
    if let Some(nyx) = nyx {
        let disabled = mods.join(format!("{NYX_FILE}.disabled"));
        if !nyxjar::up_to_date(nyx, &jar) {
            // duże pliki biorą się z poprzedniej wersji moda, tej albo innej instancji
            let mut sources = vec![jar.clone(), disabled.clone()];
            for other in inst.dir.parent().and_then(|d| fs::read_dir(d).ok()).into_iter().flatten().flatten() {
                sources.push(other.path().join("mods").join(NYX_FILE));
            }
            match nyxjar::install(client, nyx, &jar, &sources, sink) {
                Ok(()) => sink(Event::Log(format!("[Nyx] Mod Nyx dodany do {}", inst.name))),
                // bez internetu gra rusza z poprzednią wersją moda
                Err(e) => sink(Event::Log(format!("[Nyx] UWAGA: nie udało się zaktualizować moda Nyx: {e:#}"))),
            }
        }
        if jar.exists() {
            let _ = fs::remove_file(disabled);
        }
        if !modrinth::installed_index(inst).contains_key("P7dR8mSH") {
            stage(sink, "Fabric API");
            let _ = modrinth::install(client, inst, "fabric-api", sink);
        }
    } else if jar.exists() {
        let _ = fs::remove_file(&jar);
    }

    // ustawienia moda – te same co w launcherze
    let config = json!({
        "customMenu": settings.nyx_menu,
        "theme": settings.theme,
        "liveWorld": false,
        "lowFire": settings.low_fire,
        "fireOffset": 0.3,
        "noHurtCam": settings.no_hurt_cam,
        "fpsHud": settings.fps_hud,
        "applyFpsMode": settings.optimize && first_run,
        "accent": (accent[0] as u32) << 16 | (accent[1] as u32) << 8 | accent[2] as u32,
    });
    // połącz z istniejącym plikiem – mod zapisuje tam też własne rzeczy (np. setupDone, HUD-y)
    let path = inst.dir.join("config").join("nyx.json");
    fs::create_dir_all(inst.dir.join("config"))?;
    let mut merged: serde_json::Value = fs::read_to_string(&path)
        .ok()
        .and_then(|s| serde_json::from_str(s.trim_start_matches('\u{feff}')).ok())
        .unwrap_or_else(|| json!({}));
    if let (Some(dst), Some(src)) = (merged.as_object_mut(), config.as_object()) {
        for (k, v) in src {
            dst.insert(k.clone(), v.clone());
        }
    }
    fs::write(&path, serde_json::to_string_pretty(&merged)?)?;

    if first_run {
        fs::write(&marker, "1")?;
    }
    Ok(())
}

fn has_jar(dir: &std::path::Path, prefix: &str) -> bool {
    fs::read_dir(dir).into_iter().flatten().flatten().any(|e| {
        let n = e.file_name().to_string_lossy().to_lowercase();
        n.starts_with(prefix) && n.ends_with(".jar")
    })
}

/// Jary dodatków, którymi steruje mod Nyx (fragmenty nazw plików).
const ADDON_JARS: &[&str] = &["waveycapes", "inspectanimations"];

/// Odłącz (`.jar.disabled`) dodatki wyłączone w panelu Nyx i przywróć te włączone ponownie.
fn sync_addons(inst: &Instance, mods: &std::path::Path, sink: &Sink) {
    let cfg: serde_json::Value = fs::read_to_string(inst.dir.join("config").join("nyx.json"))
        .ok()
        .and_then(|s| serde_json::from_str(s.trim_start_matches('\u{feff}')).ok())
        .unwrap_or_else(|| json!({}));
    let disabled: Vec<String> = cfg
        .get("disabledAddons")
        .and_then(|v| v.as_array())
        .map(|a| a.iter().filter_map(|x| x.as_str().map(str::to_lowercase)).collect())
        .unwrap_or_default();
    for entry in fs::read_dir(mods).into_iter().flatten().flatten() {
        let name = entry.file_name().to_string_lossy().to_string();
        let lower = name.to_lowercase();
        let Some(part) = ADDON_JARS.iter().find(|p| lower.starts_with(*p)) else { continue };
        let off = disabled.iter().any(|d| d == part);
        if off && lower.ends_with(".jar") {
            let _ = fs::rename(entry.path(), mods.join(format!("{name}.disabled")));
            sink(Event::Log(format!("[Nyx] Wyłączono {name}")));
        } else if !off && lower.ends_with(".jar.disabled") {
            let _ = fs::rename(entry.path(), mods.join(&name[..name.len() - ".disabled".len()]));
            sink(Event::Log(format!("[Nyx] Włączono {name}")));
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn retries_only_mods_that_never_installed() {
        let mut index = std::collections::HashMap::new();
        assert_eq!(missing_core(&index).len(), CORE_FPS.len());
        index.insert("AANobbMI".to_string(), "sodium-fabric-x.jar".to_string());
        assert!(missing_core(&index).iter().all(|(_, n)| *n != "Sodium"));
        assert_eq!(missing_core(&index).len(), CORE_FPS.len() - 1);
    }

    #[test]
    fn remove_and_restore() {
        let dir = std::env::temp_dir().join(format!("nyx-off-test-{}", std::process::id()));
        fs::create_dir_all(dir.join("mods")).unwrap();
        let inst = Instance {
            name: "t".into(),
            mc_version: "1.21.11".into(),
            loader: crate::instance::Loader::Fabric { version: "0".into() },
            created: 0,
            last_played: None,
            play_time_secs: 0,
            id: "t".into(),
            dir: dir.clone(),
        };
        let (jar, other) = (dir.join("mods").join(NYX_FILE), dir.join("mods").join("sodium.jar"));
        fs::write(&jar, "x").unwrap();
        fs::write(&other, "x").unwrap();
        assert!(!removed(&inst));
        remove(&inst).unwrap();
        assert!(removed(&inst) && !jar.exists() && other.exists());
        remove(&inst).unwrap();
        restore(&inst).unwrap();
        restore(&inst).unwrap();
        assert!(!removed(&inst));
        assert!(is_nyx_file("nyx-1.0.0.jar.disabled") && !is_nyx_file("sodium.jar"));
        fs::remove_dir_all(&dir).unwrap();
    }
}
