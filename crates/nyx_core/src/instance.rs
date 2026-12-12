//! Instancje – osobne foldery gry z własną wersją, loaderem, modami i światami.

use crate::now;
use crate::paths::{read_json, write_json, Paths};
use anyhow::{bail, Result};
use serde::{Deserialize, Serialize};
use std::fs;
use std::path::PathBuf;

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(tag = "type", rename_all = "lowercase")]
pub enum Loader {
    Vanilla,
    Fabric { version: String },
}

impl Loader {
    pub fn label(&self) -> String {
        match self {
            Loader::Vanilla => "Vanilla".into(),
            Loader::Fabric { version } => format!("Fabric {version}"),
        }
    }

    pub fn modrinth_name(&self) -> Option<&'static str> {
        match self {
            Loader::Vanilla => None,
            Loader::Fabric { .. } => Some("fabric"),
        }
    }
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct Instance {
    pub name: String,
    pub mc_version: String,
    pub loader: Loader,
    #[serde(default)]
    pub created: u64,
    #[serde(default)]
    pub last_played: Option<u64>,
    #[serde(default)]
    pub play_time_secs: u64,
    /// Nazwa folderu = identyfikator.
    #[serde(skip)]
    pub id: String,
    #[serde(skip)]
    pub dir: PathBuf,
}

impl Instance {
    pub fn mods_dir(&self) -> PathBuf {
        self.dir.join("mods")
    }

    pub fn save(&self) -> Result<()> {
        write_json(&self.dir.join("instance.json"), self)
    }
}

pub fn list(paths: &Paths) -> Vec<Instance> {
    let mut out: Vec<Instance> = fs::read_dir(paths.instances())
        .into_iter()
        .flatten()
        .flatten()
        .filter_map(|entry| {
            let dir = entry.path();
            let mut inst: Instance = read_json(&dir.join("instance.json"))?;
            inst.id = entry.file_name().to_string_lossy().into_owned();
            inst.dir = dir;
            Some(inst)
        })
        .collect();
    out.sort_by(|a, b| b.last_played.unwrap_or(b.created).cmp(&a.last_played.unwrap_or(a.created)));
    out
}

pub fn create(paths: &Paths, name: &str, mc_version: &str, loader: Loader) -> Result<Instance> {
    let name = name.trim();
    if name.is_empty() {
        bail!("Podaj nazwę instancji");
    }
    let base: String = name
        .chars()
        .map(|c| if c.is_alphanumeric() || " -_.".contains(c) { c } else { '_' })
        .collect::<String>()
        .trim()
        .to_string();
    let base = if base.is_empty() { "instancja".to_string() } else { base };

    let mut id = base.clone();
    let mut n = 2;
    while paths.instances().join(&id).exists() {
        id = format!("{base} ({n})");
        n += 1;
    }

    let dir = paths.instances().join(&id);
    fs::create_dir_all(dir.join("mods"))?;
    let inst = Instance {
        name: name.to_string(),
        mc_version: mc_version.to_string(),
        loader,
        created: now(),
        last_played: None,
        play_time_secs: 0,
        id,
        dir,
    };
    inst.save()?;
    Ok(inst)
}

pub fn delete(inst: &Instance) -> Result<()> {
    fs::remove_dir_all(&inst.dir)?;
    Ok(())
}

/// Plik moda w folderze `mods` (włączony lub wyłączony).
#[derive(Debug, Clone)]
pub struct ModFile {
    pub file_name: String,
    pub enabled: bool,
}

pub fn list_mods(inst: &Instance) -> Vec<ModFile> {
    let mut mods: Vec<ModFile> = fs::read_dir(inst.mods_dir())
        .into_iter()
        .flatten()
        .flatten()
        .filter_map(|e| {
            let file_name = e.file_name().to_string_lossy().into_owned();
            if file_name.ends_with(".jar") {
                Some(ModFile { file_name, enabled: true })
            } else if file_name.ends_with(".jar.disabled") {
                Some(ModFile { file_name, enabled: false })
            } else {
                None
            }
        })
        .collect();
    mods.sort_by_key(|m| m.file_name.to_lowercase());
    mods
}

pub fn toggle_mod(inst: &Instance, m: &ModFile) -> Result<()> {
    let from = inst.mods_dir().join(&m.file_name);
    let to = if m.enabled {
        inst.mods_dir().join(format!("{}.disabled", m.file_name))
    } else {
        inst.mods_dir().join(m.file_name.trim_end_matches(".disabled"))
    };
    fs::rename(from, to)?;
    Ok(())
}

pub fn delete_mod(inst: &Instance, m: &ModFile) -> Result<()> {
    fs::remove_file(inst.mods_dir().join(&m.file_name))?;
    Ok(())
}

/// Dane moda z jego `fabric.mod.json`: nazwa, wersja, opis i ikona (PNG).
#[derive(Debug, Clone, Default)]
pub struct ModMeta {
    pub name: String,
    pub version: String,
    pub description: String,
    pub icon: Option<Vec<u8>>,
}

/// Odczytaj nazwę, wersję i ikonę moda prosto z pliku .jar (bez internetu).
pub fn mod_meta(path: &std::path::Path) -> Option<ModMeta> {
    use std::io::Read;
    let file = fs::File::open(path).ok()?;
    let mut zip = zip::ZipArchive::new(std::io::BufReader::new(file)).ok()?;
    let json: serde_json::Value = {
        let mut entry = zip.by_name("fabric.mod.json").ok()?;
        let mut s = String::new();
        entry.read_to_string(&mut s).ok()?;
        // niektóre mody mają w pliku znaki sterujące – usuwamy je przed parsowaniem
        let s: String = s.chars().filter(|c| !c.is_control() || *c == '\n' || *c == '\t').collect();
        serde_json::from_str(&s).ok()?
    };
    let text = |k: &str| json.get(k).and_then(|v| v.as_str()).unwrap_or("").to_string();
    // ikona: tekst albo mapa rozmiar → ścieżka (bierzemy największą)
    let icon_path = match json.get("icon") {
        Some(serde_json::Value::String(p)) => Some(p.clone()),
        Some(serde_json::Value::Object(m)) => m
            .iter()
            .filter_map(|(k, v)| Some((k.parse::<u32>().unwrap_or(0), v.as_str()?.to_string())))
            .max_by_key(|(k, _)| *k)
            .map(|(_, p)| p),
        _ => None,
    };
    let icon = icon_path.and_then(|p| {
        let mut entry = zip.by_name(p.trim_start_matches('/')).ok()?;
        if entry.size() > 4 * 1024 * 1024 {
            return None;
        }
        let mut bytes = Vec::with_capacity(entry.size() as usize);
        entry.read_to_end(&mut bytes).ok()?;
        Some(bytes)
    });
    Some(ModMeta { name: text("name"), version: text("version"), description: text("description"), icon })
}
