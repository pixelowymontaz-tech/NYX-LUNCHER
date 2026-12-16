use crate::manifest::VersionJson;
use crate::net;
use crate::paths::Paths;
use anyhow::{Context, Result};
use reqwest::blocking::Client;
use serde::Deserialize;

const META: &str = "https://meta.fabricmc.net/v2";

#[derive(Debug, Clone, Deserialize)]
pub struct LoaderVersion {
    pub version: String,
    #[serde(default)]
    pub stable: bool,
}

/// Wersje loadera Fabric (najnowsze pierwsze).
pub fn loader_versions(client: &Client) -> Result<Vec<LoaderVersion>> {
    net::get_json(client, &format!("{META}/versions/loader"))
}

/// Profil Fabric dla danej wersji MC (z cache przy braku sieci).
pub fn profile(client: &Client, paths: &Paths, mc: &str, loader: &str) -> Result<VersionJson> {
    let id = format!("fabric-loader-{loader}-{mc}");
    let path = paths.versions().join(&id).join(format!("{id}.json"));
    let url = format!("{META}/versions/loader/{mc}/{loader}/profile/json");
    // profil konkretnej wersji loadera się nie zmienia – bez pobierania przy każdym starcie
    if let Some(v) = crate::paths::read_json::<VersionJson>(&path) {
        if !v.libraries.is_empty() {
            return Ok(v);
        }
    }
    net::cached_json(client, &url, &path, None)
        .with_context(|| format!("Fabric {loader} nie wspiera Minecraft {mc}"))
}
