//! Autoaktualizacja launchera z GitHub Releases.
//!
//! Przy starcie launcher pyta GitHuba o najnowsze wydanie. Jeśli jego tag (np. `v1.0.1`) jest nowszy
//! niż wersja tego pliku exe, pobiera załączony `.exe` i podmienia się: działający plik dostaje nazwę `.old`
//! (Windows pozwala zmienić nazwę uruchomionego programu), a nowy trafia na jego miejsce.
//! Mod Nyx jest wbudowany w exe, więc aktualizuje się razem z launcherem.

use anyhow::{bail, Context, Result};
use reqwest::blocking::Client;
use serde::Deserialize;
use std::io::{Read, Write};
use std::path::PathBuf;

/// Repozytorium z wydaniami.
pub const REPO: &str = "pixelowymontaz-tech/NYX-LUNCHER";
/// Wersja tego launchera.
pub const VERSION: &str = env!("CARGO_PKG_VERSION");

#[derive(Debug, Clone)]
pub struct Release {
    pub version: String,
    pub url: String,
    pub size: u64,
    pub notes: String,
}

#[derive(Deserialize)]
struct GhRelease {
    tag_name: String,
    #[serde(default)]
    body: Option<String>,
    #[serde(default)]
    draft: bool,
    #[serde(default)]
    prerelease: bool,
    assets: Vec<GhAsset>,
}

#[derive(Deserialize)]
struct GhAsset {
    name: String,
    browser_download_url: String,
    size: u64,
}

fn parse(v: &str) -> Vec<u64> {
    v.trim().trim_start_matches(['v', 'V']).split(['.', '-', '+']).map(|p| p.parse().unwrap_or(0)).take(3).collect()
}

/// Czy `a` jest nowsza niż `b` (porównanie numerów wersji).
pub fn newer(a: &str, b: &str) -> bool {
    let (mut x, mut y) = (parse(a), parse(b));
    x.resize(3, 0);
    y.resize(3, 0);
    x > y
}

/// Najnowsze wydanie, jeśli jest nowsze niż ten launcher i ma plik `.exe`.
pub fn check(client: &Client) -> Result<Option<Release>> {
    let url = format!("https://api.github.com/repos/{REPO}/releases/latest");
    let res = client.get(&url).header("Accept", "application/vnd.github+json").send().context("GitHub")?;
    if res.status().as_u16() == 404 {
        return Ok(None); // brak wydań
    }
    let rel: GhRelease = res.error_for_status()?.json()?;
    if rel.draft || rel.prerelease || !newer(&rel.tag_name, VERSION) {
        return Ok(None);
    }
    let Some(asset) = rel.assets.iter().find(|a| a.name.to_lowercase().ends_with(".exe")) else { return Ok(None) };
    Ok(Some(Release {
        version: rel.tag_name.trim_start_matches(['v', 'V']).to_string(),
        url: asset.browser_download_url.clone(),
        size: asset.size,
        notes: rel.body.unwrap_or_default(),
    }))
}

fn exe() -> Result<PathBuf> {
    std::env::current_exe().context("ścieżka launchera")
}

/// Pobierz nowe exe obok obecnego (`.new`) i podmień. `progress` dostaje 0..1.
pub fn install(client: &Client, rel: &Release, progress: impl Fn(f32)) -> Result<()> {
    let cur = exe()?;
    let new = cur.with_extension("exe.new");
    let old = cur.with_extension("exe.old");
    let mut res = client.get(&rel.url).send()?.error_for_status()?;
    let total = res.content_length().unwrap_or(rel.size).max(1);
    {
        let mut out = std::fs::File::create(&new).context("zapis aktualizacji")?;
        let mut buf = vec![0u8; 1 << 16];
        let mut got = 0u64;
        loop {
            let n = res.read(&mut buf)?;
            if n == 0 {
                break;
            }
            out.write_all(&buf[..n])?;
            got += n as u64;
            progress((got as f32 / total as f32).min(0.99));
        }
        out.flush()?;
    }
    let len = std::fs::metadata(&new)?.len();
    if len < 1_000_000 || (rel.size > 0 && len != rel.size) {
        let _ = std::fs::remove_file(&new);
        bail!("pobrany plik aktualizacji jest niepełny");
    }
    let _ = std::fs::remove_file(&old);
    std::fs::rename(&cur, &old).context("podmiana launchera")?;
    if let Err(e) = std::fs::rename(&new, &cur) {
        let _ = std::fs::rename(&old, &cur); // przywróć starą wersję
        return Err(e).context("podmiana launchera");
    }
    progress(1.0);
    Ok(())
}

/// Uruchom nową wersję (po `install`).
pub fn restart() -> Result<()> {
    std::process::Command::new(exe()?).spawn().context("uruchomienie nowej wersji")?;
    Ok(())
}

/// Po aktualizacji: usuń stary plik `.old` (przy starcie nowej wersji).
pub fn cleanup() {
    if let Ok(cur) = exe() {
        let _ = std::fs::remove_file(cur.with_extension("exe.old"));
        let _ = std::fs::remove_file(cur.with_extension("exe.new"));
    }
}
