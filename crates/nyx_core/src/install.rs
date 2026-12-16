//! Przygotowanie gry: wersja, biblioteki, natywne, assety i Java.

use crate::instance::{Instance, Loader};
use crate::manifest::{self, maven_path, rules_allow, VersionJson};
use crate::net::{self, Download};
use crate::paths::Paths;
use crate::{fabric, java, stage, Sink};
use anyhow::{anyhow, Context, Result};
use reqwest::blocking::Client;
use serde::Deserialize;
use std::collections::{HashMap, HashSet};
use std::fs::{self, File};
use std::io;
use std::path::{Path, PathBuf};

const LIBRARIES_URL: &str = "https://libraries.minecraft.net/";
const RESOURCES_URL: &str = "https://resources.download.minecraft.net";

/// Wszystko, czego potrzeba do zbudowania komendy uruchomienia.
#[derive(Debug, Clone)]
pub struct Prepared {
    pub version: VersionJson,
    pub classpath: Vec<PathBuf>,
    pub natives_dir: PathBuf,
    pub java: PathBuf,
    pub assets_root: PathBuf,
    pub libraries_dir: PathBuf,
    pub assets_index: String,
    /// Dla bardzo starych wersji (zasoby „virtual”).
    pub game_assets: PathBuf,
}

pub fn prepare(client: &Client, paths: &Paths, inst: &Instance, java_override: Option<PathBuf>, sink: &Sink) -> Result<Prepared> {
    // 1. JSON wersji bazowej
    stage(sink, format!("Wersja {}", inst.mc_version));
    let base = base_version(client, paths, &inst.mc_version)?;
    let base_id = base.id.clone();

    // 2. Loader
    let version = match &inst.loader {
        Loader::Vanilla => base,
        Loader::Fabric { version } => {
            stage(sink, format!("Fabric {version}"));
            let profile = fabric::profile(client, paths, &inst.mc_version, version)?;
            manifest::merge(profile, base)
        }
    };

    // 3. Biblioteki + jar klienta
    stage(sink, "Biblioteki");
    let natives_dir = paths.versions().join(&version.id).join("natives");
    let mut jobs = Vec::new();
    let mut classpath = Vec::new();
    let mut native_jars = Vec::new();
    let mut seen = HashSet::new();

    for lib in &version.libraries {
        if !rules_allow(&lib.rules) || !seen.insert(lib.dedupe_key()) {
            continue;
        }
        let downloads = lib.downloads.as_ref();

        // główny artefakt
        if let Some(art) = downloads.and_then(|d| d.artifact.as_ref()) {
            let rel = art.path.clone().unwrap_or_else(|| maven_path(&lib.name));
            let path = paths.libraries().join(rel);
            jobs.push(Download::checked(&art.url, path.clone(), art.sha1.clone(), art.size));
            classpath.push(path);
        } else if downloads.is_none() {
            // format Maven (Fabric)
            let rel = maven_path(&lib.name);
            let repo = lib.url.as_deref().unwrap_or(LIBRARIES_URL);
            let repo = if repo.ends_with('/') { repo.to_string() } else { format!("{repo}/") };
            let path = paths.libraries().join(&rel);
            jobs.push(Download::checked(format!("{repo}{rel}"), path.clone(), lib.sha1.clone(), lib.size));
            classpath.push(path);
        }

        // stare natywne (LWJGL 2 itp.)
        if let Some(natives) = &lib.natives {
            if let Some(key) = natives.get(manifest::os_name()) {
                let arch = if cfg!(target_pointer_width = "64") { "64" } else { "32" };
                let key = key.replace("${arch}", arch);
                if let Some(art) = downloads.and_then(|d| d.classifiers.as_ref()).and_then(|c| c.get(&key)) {
                    let rel = art.path.clone().unwrap_or_else(|| maven_path(&format!("{}:{key}", lib.name)));
                    let path = paths.libraries().join(rel);
                    jobs.push(Download::checked(&art.url, path.clone(), art.sha1.clone(), art.size));
                    native_jars.push(path);
                }
            }
        }
    }

    let client_jar = paths.versions().join(&base_id).join(format!("{base_id}.jar"));
    let client_art = version
        .downloads
        .as_ref()
        .and_then(|d| d.client.as_ref())
        .ok_or_else(|| anyhow!("Wersja nie ma pliku klienta"))?;
    jobs.push(Download::checked(&client_art.url, client_jar.clone(), client_art.sha1.clone(), client_art.size));
    classpath.push(client_jar);

    net::fetch_all(client, jobs, sink)?;

    fs::create_dir_all(&natives_dir)?;
    for jar in &native_jars {
        extract_natives(jar, &natives_dir).with_context(|| format!("Rozpakowywanie {}", jar.display()))?;
    }

    // 4. Assety
    stage(sink, "Zasoby gry");
    let (assets_index, game_assets) = download_assets(client, paths, &version, &inst.dir, sink)?;

    // 5. Java
    let java = match java_override {
        Some(path) => path,
        None => {
            let component = version
                .java_version
                .as_ref()
                .map(|j| j.component.clone())
                .unwrap_or_else(|| "jre-legacy".into());
            java::ensure(client, paths, &component, sink)?
        }
    };

    Ok(Prepared {
        version,
        classpath,
        natives_dir,
        java,
        assets_root: paths.assets(),
        libraries_dir: paths.libraries(),
        assets_index,
        game_assets,
    })
}

fn base_version(client: &Client, paths: &Paths, id: &str) -> Result<VersionJson> {
    let path = paths.versions().join(id).join(format!("{id}.json"));
    // JSON wersji Mojanga nigdy się nie zmienia – kopia z dysku oszczędza 2 zapytania do sieci przy każdym starcie
    if let Some(v) = crate::paths::read_json::<VersionJson>(&path) {
        if v.downloads.is_some() && v.asset_index.is_some() {
            return Ok(v);
        }
    }
    match manifest::fetch_manifest(client, paths) {
        Ok(m) => {
            let entry = m
                .versions
                .iter()
                .find(|v| v.id == id)
                .ok_or_else(|| anyhow!("Nie ma wersji {id}"))?;
            net::cached_json(client, &entry.url, &path, entry.sha1.as_deref())
        }
        // offline – spróbuj z dysku
        Err(e) => crate::paths::read_json(&path).ok_or(e),
    }
}

fn extract_natives(jar: &Path, dir: &Path) -> Result<()> {
    let mut zip = zip::ZipArchive::new(File::open(jar)?)?;
    for i in 0..zip.len() {
        let mut entry = zip.by_index(i)?;
        if entry.is_dir() || entry.name().starts_with("META-INF") {
            continue;
        }
        let Some(rel) = entry.enclosed_name() else { continue };
        let out = dir.join(rel);
        if out.exists() {
            continue;
        }
        if let Some(parent) = out.parent() {
            fs::create_dir_all(parent)?;
        }
        io::copy(&mut entry, &mut File::create(&out)?)?;
    }
    Ok(())
}

#[derive(Deserialize)]
struct AssetIndex {
    objects: HashMap<String, AssetObject>,
    #[serde(default, rename = "virtual")]
    is_virtual: bool,
    #[serde(default)]
    map_to_resources: bool,
}

#[derive(Deserialize)]
struct AssetObject {
    hash: String,
    size: u64,
}

fn download_assets(client: &Client, paths: &Paths, version: &VersionJson, game_dir: &Path, sink: &Sink) -> Result<(String, PathBuf)> {
    let index_ref = version
        .asset_index
        .as_ref()
        .ok_or_else(|| anyhow!("Wersja nie ma indeksu zasobów"))?;
    let root = paths.assets();
    let index_path = root.join("indexes").join(format!("{}.json", index_ref.id));
    let index: AssetIndex = net::cached_json(client, &index_ref.url, &index_path, index_ref.sha1.as_deref())?;

    let object_path = |hash: &str| root.join("objects").join(&hash[..2]).join(hash);
    let jobs = index
        .objects
        .values()
        .map(|o| {
            Download::checked(
                format!("{RESOURCES_URL}/{}/{}", &o.hash[..2], o.hash),
                object_path(&o.hash),
                Some(o.hash.clone()),
                Some(o.size),
            )
        })
        .collect();
    net::fetch_all(client, jobs, sink)?;

    let virtual_dir = root.join("virtual").join(&index_ref.id);
    if index.is_virtual || index.map_to_resources {
        for (name, obj) in &index.objects {
            let src = object_path(&obj.hash);
            let mut targets = vec![virtual_dir.join(name)];
            if index.map_to_resources {
                targets.push(game_dir.join("resources").join(name));
            }
            for dst in targets {
                if !dst.exists() {
                    if let Some(parent) = dst.parent() {
                        fs::create_dir_all(parent)?;
                    }
                    fs::copy(&src, &dst)?;
                }
            }
        }
    }
    Ok((index_ref.id.clone(), virtual_dir))
}
