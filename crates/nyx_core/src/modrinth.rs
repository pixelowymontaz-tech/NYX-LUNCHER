//! Wyszukiwarka i instalator modów z Modrinth (z zależnościami).

use crate::instance::Instance;
use crate::net::{self, Download};
use crate::paths::{read_json, write_json};
use crate::{Event, Sink};
use anyhow::{anyhow, Result};
use reqwest::blocking::Client;
use serde::Deserialize;
use std::collections::{HashMap, HashSet};

const API: &str = "https://api.modrinth.com/v2";

/// Lekki zestaw modów na FPS – instalowany jednym kliknięciem.
pub const NYX_PACK: &[&str] = &["sodium", "lithium", "ferrite-core", "entityculling", "immediatelyfast", "modmenu"];

/// Pakiety do wyboru przy pierwszym uruchomieniu: (nazwa, opis, projekty Modrinth).
pub const BUNDLES: &[(&str, &str, &[&str])] = &[
    ("Wydajność", "Sodium, Lithium, FerriteCore i inne – więcej FPS.", &["sodium", "lithium", "ferrite-core", "entityculling", "immediatelyfast"]),
    ("Mapa", "Minimapa i mapa świata od Xaero.", &["xaeros-minimap", "xaeros-world-map"]),
    ("Zoom", "Przybliżanie jak lunetą (Zoomify).", &["zoomify"]),
    ("Shadery", "Iris – obsługa shaderów razem z Sodium.", &["iris"]),
    ("Wygoda", "Mod Menu, AppleSkin, Continuity (połączone szyby).", &["modmenu", "appleskin", "continuity"]),
];

#[derive(Debug, Clone, Deserialize)]
pub struct Hit {
    pub project_id: String,
    pub slug: String,
    pub title: String,
    pub description: String,
    pub downloads: u64,
    pub author: String,
    #[serde(default)]
    pub icon_url: Option<String>,
    #[serde(default)]
    pub categories: Vec<String>,
}

#[derive(Deserialize)]
struct SearchResponse {
    hits: Vec<Hit>,
}

#[derive(Deserialize)]
struct Version {
    files: Vec<VersionFile>,
    #[serde(default)]
    dependencies: Vec<Dependency>,
    project_id: String,
    #[serde(default)]
    game_versions: Vec<String>,
}

#[derive(Deserialize)]
struct VersionFile {
    url: String,
    filename: String,
    #[serde(default)]
    primary: bool,
    hashes: HashMap<String, String>,
    size: u64,
}

#[derive(Deserialize)]
struct Dependency {
    project_id: Option<String>,
    dependency_type: String,
}

pub fn search(client: &Client, query: &str, mc: &str, loader: &str) -> Result<Vec<Hit>> {
    search_kind(client, query, mc, Some(loader), "mod")
}

/// Szukaj projektów danego typu („mod”, „resourcepack”); paczki zasobów nie mają loadera.
pub fn search_kind(client: &Client, query: &str, mc: &str, loader: Option<&str>, kind: &str) -> Result<Vec<Hit>> {
    let facets = match loader {
        Some(loader) => format!(r#"[["categories:{loader}"],["versions:{mc}"],["project_type:{kind}"]]"#),
        None => format!(r#"[["versions:{mc}"],["project_type:{kind}"]]"#),
    };
    let res: SearchResponse = client
        .get(format!("{API}/search"))
        .query(&[("query", query), ("facets", &facets), ("limit", "30")])
        .send()?
        .error_for_status()?
        .json()?;
    Ok(res.hits)
}

/// Mapa project_id → nazwa pliku, żeby wiedzieć co już jest zainstalowane.
pub fn installed_index(inst: &Instance) -> HashMap<String, String> {
    read_json(&inst.mods_dir().join(".nyx-index.json")).unwrap_or_default()
}

/// Zainstaluj projekt (id lub slug) razem z wymaganymi zależnościami.
pub fn install(client: &Client, inst: &Instance, project: &str, sink: &Sink) -> Result<()> {
    let loader = inst
        .loader
        .modrinth_name()
        .ok_or_else(|| anyhow!("Mody wymagają instancji z Fabric"))?;
    let mut index = installed_index(inst);
    let mut visited = HashSet::new();
    let result = install_rec(client, inst, project, loader, &mut index, &mut visited, sink, 0);
    write_json(&inst.mods_dir().join(".nyx-index.json"), &index)?;
    result
}

#[allow(clippy::too_many_arguments)]
fn install_rec(
    client: &Client,
    inst: &Instance,
    project: &str,
    loader: &str,
    index: &mut HashMap<String, String>,
    visited: &mut HashSet<String>,
    sink: &Sink,
    depth: u8,
) -> Result<()> {
    if depth > 6 || !visited.insert(project.to_string()) {
        return Ok(());
    }
    let loaders = format!(r#"["{loader}"]"#);
    let versions = format!(r#"["{}"]"#, inst.mc_version);
    let list: Vec<Version> = client
        .get(format!("{API}/project/{project}/version"))
        .query(&[("loaders", &loaders), ("game_versions", &versions)])
        .send()?
        .error_for_status()?
        .json()?;
    let version = list
        .into_iter()
        .next()
        .ok_or_else(|| anyhow!("{project}: brak wersji dla {} {}", loader, inst.mc_version))?;

    if let Some(old) = index.get(&version.project_id).cloned() {
        let newest = version.files.iter().find(|f| f.primary).or(version.files.first()).map(|f| f.filename.clone());
        if Some(&old) == newest.as_ref() && inst.mods_dir().join(&old).exists() {
            return Ok(()); // już aktualny
        }
        // starsza wersja – usuń przed instalacją nowej
        let _ = std::fs::remove_file(inst.mods_dir().join(&old));
    }

    let file = version
        .files
        .iter()
        .find(|f| f.primary)
        .or(version.files.first())
        .ok_or_else(|| anyhow!("{project}: brak pliku"))?;
    sink(Event::Log(format!("[Nyx] Instaluję {}", file.filename)));
    net::fetch(
        client,
        &Download::checked(
            &file.url,
            inst.mods_dir().join(&file.filename),
            file.hashes.get("sha1").cloned(),
            Some(file.size),
        ),
    )?;
    index.insert(version.project_id.clone(), file.filename.clone());

    for dep in version.dependencies.iter().filter(|d| d.dependency_type == "required") {
        if let Some(id) = &dep.project_id {
            install_rec(client, inst, id, loader, index, visited, sink, depth + 1)?;
        }
    }
    Ok(())
}


/// Rozpoznany plik moda.
#[derive(Debug, Clone)]
pub struct Identified {
    pub file: std::path::PathBuf,
    pub project_id: String,
    pub game_versions: Vec<String>,
}

/// Rozpoznaj pliki .jar po SHA-1 (jedno zapytanie do Modrinth).
pub fn identify(client: &Client, files: &[std::path::PathBuf]) -> Result<Vec<Identified>> {
    let mut by_hash = HashMap::new();
    for f in files {
        if let Ok(h) = net::sha1_file(f) {
            by_hash.insert(h, f.clone());
        }
    }
    if by_hash.is_empty() {
        return Ok(vec![]);
    }
    let hashes: Vec<&String> = by_hash.keys().collect();
    let found: HashMap<String, Version> = client
        .post(format!("{API}/version_files"))
        .json(&serde_json::json!({ "hashes": hashes, "algorithm": "sha1" }))
        .send()?
        .error_for_status()?
        .json()?;
    Ok(found
        .into_iter()
        .filter_map(|(hash, v)| {
            Some(Identified { file: by_hash.get(&hash)?.clone(), project_id: v.project_id, game_versions: v.game_versions })
        })
        .collect())
}

/// Najczęstsza wersja MC wśród rozpoznanych modów (podpowiedź przy imporcie).
pub fn guess_version(found: &[Identified]) -> Option<String> {
    let mut count: HashMap<&str, usize> = HashMap::new();
    for f in found {
        for v in &f.game_versions {
            *count.entry(v.as_str()).or_default() += 1;
        }
    }
    count.into_iter().max_by_key(|(v, c)| (*c, v.len(), v.to_string())).map(|(v, _)| v.to_string())
}

/// Zainstaluj listę projektów; zwraca nazwy tych, których nie ma dla tej wersji.
pub fn install_all(client: &Client, inst: &Instance, projects: &[String], sink: &Sink) -> Vec<String> {
    let mut failed = Vec::new();
    for p in projects {
        if let Err(e) = install(client, inst, p, sink) {
            sink(Event::Log(format!("[Nyx] {p}: {e:#}")));
            failed.push(p.clone());
        }
    }
    failed
}

/// Po zmianie wersji MC: podmień każdy rozpoznany mod na wersję zgodną z nową.
/// Zwraca (zaktualizowane, nieudane).
pub fn migrate(client: &Client, inst: &Instance, sink: &Sink) -> Result<(usize, Vec<String>)> {
    let jars: Vec<std::path::PathBuf> = crate::instance::list_mods(inst)
        .into_iter()
        .filter(|m| m.enabled)
        .map(|m| inst.mods_dir().join(m.file_name))
        .collect();
    crate::stage(sink, "Rozpoznawanie modów");
    let found = identify(client, &jars)?;
    let backup = inst.mods_dir().join(".nyx-old");
    std::fs::create_dir_all(&backup)?;
    let mut projects = Vec::new();
    for f in &found {
        if let Some(name) = f.file.file_name() {
            let _ = std::fs::rename(&f.file, backup.join(name));
        }
        projects.push(f.project_id.clone());
    }
    let _ = std::fs::remove_file(inst.mods_dir().join(".nyx-index.json"));
    crate::stage(sink, format!("Instalowanie modów dla {}", inst.mc_version));
    let failed = install_all(client, inst, &projects, sink);
    Ok((projects.len() - failed.len(), failed))
}

/// Podstawowe dane projektu do kart w kreatorze.
#[derive(Debug, Clone, Deserialize)]
pub struct ProjectInfo {
    pub id: String,
    pub title: String,
    pub description: String,
    #[serde(default)]
    pub icon_url: Option<String>,
    #[serde(default)]
    pub downloads: u64,
}

/// Dane wielu projektów jednym zapytaniem.
pub fn projects(client: &Client, ids: &[String]) -> Result<Vec<ProjectInfo>> {
    let mut out = Vec::new();
    for chunk in ids.chunks(80) {
        let json = serde_json::to_string(chunk)?;
        let mut part: Vec<ProjectInfo> = client
            .get(format!("{API}/projects"))
            .query(&[("ids", json.as_str())])
            .send()?
            .error_for_status()?
            .json()?;
        out.append(&mut part);
    }
    Ok(out)
}
