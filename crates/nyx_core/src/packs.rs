//! Paczki zasobów instancji: lista, włączanie (options.txt), usuwanie i instalacja z Modrinth.

use crate::instance::Instance;
use crate::net::{self, Download};
use crate::paths::{read_json, write_json};
use crate::{Event, Sink};
use anyhow::{anyhow, Result};
use reqwest::blocking::Client;
use serde::Deserialize;
use std::collections::HashMap;
use std::fs;
use std::io::Read;
use std::path::{Path, PathBuf};

const API: &str = "https://api.modrinth.com/v2";

/// Paczka w folderze `resourcepacks` (plik .zip albo folder).
#[derive(Debug, Clone)]
pub struct Pack {
    pub file_name: String,
    pub enabled: bool,
    /// Pozycja na liście aktywnych (0 = najwyżej, czyli najważniejsza).
    pub order: Option<usize>,
}

/// Dane z paczki: opis z pack.mcmeta i ikona pack.png.
#[derive(Debug, Clone, Default)]
pub struct PackMeta {
    pub description: String,
    pub icon: Option<Vec<u8>>,
}

pub fn packs_dir(inst: &Instance) -> PathBuf {
    inst.dir.join("resourcepacks")
}

fn options_path(inst: &Instance) -> PathBuf {
    inst.dir.join("options.txt")
}

/// Aktywne paczki z options.txt (w kolejności gry: ostatnia = najważniejsza).
fn read_enabled(inst: &Instance) -> Vec<String> {
    let text = fs::read_to_string(options_path(inst)).unwrap_or_default();
    text.lines()
        .find_map(|l| l.strip_prefix("resourcePacks:"))
        .and_then(|v| serde_json::from_str::<Vec<String>>(v).ok())
        .unwrap_or_else(|| vec!["vanilla".into()])
}

fn write_enabled(inst: &Instance, list: &[String]) -> Result<()> {
    let path = options_path(inst);
    let text = fs::read_to_string(&path).unwrap_or_default();
    let value = format!("resourcePacks:{}", serde_json::to_string(list)?);
    let mut found = false;
    let mut out: Vec<String> = text
        .lines()
        .map(|l| {
            if l.starts_with("resourcePacks:") {
                found = true;
                value.clone()
            } else {
                l.to_string()
            }
        })
        .collect();
    if !found {
        out.push(value);
    }
    fs::write(path, out.join("\n") + "\n")?;
    Ok(())
}

pub fn list(inst: &Instance) -> Vec<Pack> {
    let enabled = read_enabled(inst);
    let mut packs: Vec<Pack> = fs::read_dir(packs_dir(inst))
        .into_iter()
        .flatten()
        .flatten()
        .filter_map(|e| {
            let name = e.file_name().to_string_lossy().into_owned();
            let path = e.path();
            let ok = (path.is_file() && name.to_lowercase().ends_with(".zip")) || (path.is_dir() && path.join("pack.mcmeta").exists());
            if !ok {
                return None;
            }
            let key = format!("file/{name}");
            let pos = enabled.iter().position(|p| *p == key);
            Some(Pack { file_name: name, enabled: pos.is_some(), order: pos.map(|p| enabled.len() - 1 - p) })
        })
        .collect();
    // aktywne na górze (w kolejności ważności), potem reszta alfabetycznie
    packs.sort_by(|a, b| match (a.order, b.order) {
        (Some(x), Some(y)) => x.cmp(&y),
        (Some(_), None) => std::cmp::Ordering::Less,
        (None, Some(_)) => std::cmp::Ordering::Greater,
        _ => a.file_name.to_lowercase().cmp(&b.file_name.to_lowercase()),
    });
    packs
}

/// Włącz (na samą górę) albo wyłącz paczkę. Zmiana działa przy następnym starcie gry.
pub fn set_enabled(inst: &Instance, file_name: &str, on: bool) -> Result<()> {
    let key = format!("file/{file_name}");
    let mut list = read_enabled(inst);
    list.retain(|p| *p != key);
    if on {
        list.push(key);
    }
    write_enabled(inst, &list)
}

/// Przesuń aktywną paczkę wyżej (`up`) lub niżej na liście ważności.
pub fn move_pack(inst: &Instance, file_name: &str, up: bool) -> Result<()> {
    let key = format!("file/{file_name}");
    let mut list = read_enabled(inst);
    let Some(i) = list.iter().position(|p| *p == key) else { return Ok(()) };
    // w options.txt ważniejsze są dalej, więc „wyżej” = w prawo
    let j = if up { i + 1 } else { i.wrapping_sub(1) };
    if j < list.len() && !list[j].starts_with("vanilla") && list[j] != "fabric" {
        list.swap(i, j);
        write_enabled(inst, &list)?;
    }
    Ok(())
}

pub fn delete(inst: &Instance, file_name: &str) -> Result<()> {
    let path = packs_dir(inst).join(file_name);
    if path.is_dir() {
        fs::remove_dir_all(&path)?;
    } else {
        fs::remove_file(&path)?;
    }
    let _ = set_enabled(inst, file_name, false);
    let mut index = installed_index(inst);
    index.retain(|_, f| f != file_name);
    let _ = write_json(&packs_dir(inst).join(".nyx-index.json"), &index);
    Ok(())
}

/// Opis i ikona paczki (zip lub folder).
pub fn meta(path: &Path) -> Option<PackMeta> {
    let (mcmeta, icon) = if path.is_dir() {
        (fs::read_to_string(path.join("pack.mcmeta")).ok()?, fs::read(path.join("pack.png")).ok())
    } else {
        let mut zip = zip::ZipArchive::new(std::io::BufReader::new(fs::File::open(path).ok()?)).ok()?;
        let mut s = String::new();
        zip.by_name("pack.mcmeta").ok()?.read_to_string(&mut s).ok()?;
        let icon = zip.by_name("pack.png").ok().and_then(|mut e| {
            if e.size() > 4 * 1024 * 1024 {
                return None;
            }
            let mut b = Vec::new();
            e.read_to_end(&mut b).ok()?;
            Some(b)
        });
        (s, icon)
    };
    let s: String = mcmeta.trim_start_matches('\u{feff}').chars().filter(|c| !c.is_control() || *c == '\n').collect();
    let json: serde_json::Value = serde_json::from_str(&s).unwrap_or_default();
    Some(PackMeta { description: text_component(&json["pack"]["description"]), icon })
}

/// Opis bywa tekstem albo komponentem JSON – zbierz sam tekst, bez kodów kolorów „§x”.
fn text_component(v: &serde_json::Value) -> String {
    let raw = match v {
        serde_json::Value::String(s) => s.clone(),
        serde_json::Value::Array(a) => a.iter().map(text_component).collect(),
        serde_json::Value::Object(o) => {
            let mut s = o.get("text").and_then(|t| t.as_str()).unwrap_or("").to_string();
            if let Some(extra) = o.get("extra") {
                s += &text_component(extra);
            }
            s
        }
        _ => String::new(),
    };
    let mut out = String::new();
    let mut skip = false;
    for c in raw.chars() {
        if skip {
            skip = false;
        } else if c == '§' {
            skip = true;
        } else {
            out.push(c);
        }
    }
    out
}

/// Mapa project_id → plik, dla paczek zainstalowanych z Modrinth.
pub fn installed_index(inst: &Instance) -> HashMap<String, String> {
    read_json(&packs_dir(inst).join(".nyx-index.json")).unwrap_or_default()
}

#[derive(Deserialize)]
struct Version {
    files: Vec<VersionFile>,
    project_id: String,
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

/// Pobierz paczkę z Modrinth (wersja pod MC instancji, a gdy jej brak – najnowsza) i od razu ją włącz.
pub fn install(client: &Client, inst: &Instance, project: &str, sink: &Sink) -> Result<String> {
    let versions = format!(r#"["{}"]"#, inst.mc_version);
    let mut list: Vec<Version> = client
        .get(format!("{API}/project/{project}/version"))
        .query(&[("game_versions", &versions)])
        .send()?
        .error_for_status()?
        .json()?;
    if list.is_empty() {
        // paczki zwykle działają też na nowszych wersjach – bierzemy najnowszą
        list = client.get(format!("{API}/project/{project}/version")).send()?.error_for_status()?.json()?;
    }
    let version = list.into_iter().next().ok_or_else(|| anyhow!("{project}: brak plików"))?;
    let file = version.files.iter().find(|f| f.primary).or(version.files.first()).ok_or_else(|| anyhow!("{project}: brak pliku"))?;
    let dir = packs_dir(inst);
    fs::create_dir_all(&dir)?;
    let mut index = installed_index(inst);
    if let Some(old) = index.get(&version.project_id).cloned() {
        if old != file.filename {
            let _ = fs::remove_file(dir.join(&old));
            let _ = set_enabled(inst, &old, false);
        }
    }
    sink(Event::Log(format!("[Nyx] Instaluję paczkę {}", file.filename)));
    net::fetch(client, &Download::checked(&file.url, dir.join(&file.filename), file.hashes.get("sha1").cloned(), Some(file.size)))?;
    index.insert(version.project_id.clone(), file.filename.clone());
    write_json(&dir.join(".nyx-index.json"), &index)?;
    set_enabled(inst, &file.filename, true)?;
    Ok(file.filename.clone())
}
