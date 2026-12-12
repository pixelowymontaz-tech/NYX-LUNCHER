//! Automatyczna Java: pobieramy dokładnie ten runtime, którego chce dana wersja
//! (java-runtime-delta, jre-legacy…) z serwerów Mojang. Gracz nic nie instaluje.

use crate::net::{self, Download};
use crate::paths::Paths;
use crate::{stage, Sink};
use anyhow::{anyhow, Result};
use reqwest::blocking::Client;
use serde::Deserialize;
use serde_json::Value;
use std::collections::HashMap;
use std::fs;
use std::path::PathBuf;

const ALL_URL: &str =
    "https://launchermeta.mojang.com/v1/products/java-runtime/2ec0cc96c44e5a76b9c8b7c39df7210883d12871/all.json";

fn platform() -> &'static str {
    match (std::env::consts::OS, std::env::consts::ARCH) {
        ("windows", "x86_64") => "windows-x64",
        ("windows", "aarch64") => "windows-arm64",
        ("windows", _) => "windows-x86",
        ("macos", "aarch64") => "mac-os-arm64",
        ("macos", _) => "mac-os",
        ("linux", "x86") => "linux-i386",
        _ => "linux",
    }
}

fn java_binary(dir: &PathBuf) -> PathBuf {
    if cfg!(windows) {
        dir.join("bin").join("java.exe")
    } else if cfg!(target_os = "macos") {
        dir.join("jre.bundle/Contents/Home/bin/java")
    } else {
        dir.join("bin/java")
    }
}

#[derive(Deserialize)]
struct RuntimeEntry {
    manifest: ManifestRef,
}

#[derive(Deserialize)]
struct ManifestRef {
    url: String,
    sha1: String,
}

#[derive(Deserialize)]
struct RuntimeManifest {
    files: HashMap<String, Value>,
}

/// Zwraca ścieżkę do `java` dla komponentu, w razie potrzeby pobierając go.
pub fn ensure(client: &Client, paths: &Paths, component: &str, sink: &Sink) -> Result<PathBuf> {
    let dir = paths.runtimes().join(component);
    let java = java_binary(&dir);
    let marker = dir.join(".nyx-ok");
    if marker.exists() && java.exists() {
        return Ok(java);
    }

    stage(sink, format!("Pobieranie Javy ({component})"));
    let all: HashMap<String, HashMap<String, Vec<RuntimeEntry>>> = net::get_json(client, ALL_URL)?;
    let entry = all
        .get(platform())
        .and_then(|p| p.get(component))
        .and_then(|v| v.first())
        .ok_or_else(|| anyhow!("Mojang nie ma Javy {component} dla {}", platform()))?;

    let manifest: RuntimeManifest = net::get_json(client, &entry.manifest.url)?;
    let mut jobs = Vec::new();
    let mut executables = Vec::new();
    for (rel, file) in &manifest.files {
        let target = dir.join(rel);
        match file.get("type").and_then(Value::as_str) {
            Some("directory") => fs::create_dir_all(&target)?,
            Some("file") => {
                let raw = &file["downloads"]["raw"];
                let Some(url) = raw["url"].as_str() else { continue };
                jobs.push(Download::checked(
                    url,
                    target.clone(),
                    raw["sha1"].as_str().map(String::from),
                    raw["size"].as_u64(),
                ));
                if file["executable"].as_bool() == Some(true) {
                    executables.push(target);
                }
            }
            #[cfg(unix)]
            Some("link") => {
                if let Some(t) = file["target"].as_str() {
                    if let Some(parent) = target.parent() {
                        fs::create_dir_all(parent)?;
                    }
                    let _ = std::os::unix::fs::symlink(t, &target);
                }
            }
            _ => {}
        }
    }
    net::fetch_all(client, jobs, sink)?;

    #[cfg(unix)]
    for exe in executables {
        use std::os::unix::fs::PermissionsExt;
        let _ = fs::set_permissions(&exe, fs::Permissions::from_mode(0o755));
    }
    #[cfg(not(unix))]
    drop(executables);

    fs::write(&marker, &entry.manifest.sha1)?;
    if !java.exists() {
        return Err(anyhow!("Pobrano Javę, ale brak pliku {}", java.display()));
    }
    Ok(java)
}
