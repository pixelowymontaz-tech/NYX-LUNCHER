//! Składanie jara moda Nyx u gracza. W exe jest tylko kod i małe pliki; nieba, ikony i czcionki launcher bierze
//! z już zainstalowanego moda (z tej albo innej instancji), a z GitHuba pobiera tylko te, których brakuje.
//! Dzięki temu aktualizacja launchera waży kilka razy mniej.

use crate::net::{self, Download};
use crate::{stage, Event, Sink};
use anyhow::{Context, Result};
use reqwest::blocking::Client;
use sha1::{Digest, Sha1};
use std::collections::HashMap;
use std::fs::{self, File};
use std::io::{Cursor, Read, Write};
use std::path::{Path, PathBuf};

pub struct Embedded {
    pub mc: &'static str,
    /// Suma jara i listy – zmienia się z każdą wersją moda.
    pub id: &'static str,
    pub jar: &'static [u8],
    pub list: &'static str,
}

macro_rules! embedded {
    ($mc:literal) => {
        Embedded {
            mc: $mc,
            id: include_str!(concat!(env!("OUT_DIR"), "/nyx-", $mc, ".id")),
            jar: include_bytes!(concat!(env!("OUT_DIR"), "/nyx-", $mc, ".jar")),
            list: include_str!(concat!(env!("OUT_DIR"), "/nyx-", $mc, ".txt")),
        }
    };
}

/// Zbudowany mod dla każdej wersji gry (nyx-mod/ → `gradlew build`, starsze: `gradlew build -Pmc=<wersja>`; patrz build.rs).
pub const JARS: &[Embedded] = &[embedded!("1.21.11"), embedded!("1.21.4")];

/// Plik wyjęty z jara: suma, rozmiar, ścieżka w jarze i w repozytorium.
struct Asset<'a> {
    sha1: &'a str,
    size: u64,
    name: &'a str,
    repo: &'a str,
}

fn assets(list: &str) -> Vec<Asset<'_>> {
    list.lines()
        .filter_map(|l| {
            let mut p = l.split(' ');
            Some(Asset { sha1: p.next()?, size: p.next()?.parse().ok()?, name: p.next()?, repo: p.next()? })
        })
        .collect()
}

/// Obok jara: „<id> <sha1 złożonego pliku>”.
fn marker(jar: &Path) -> PathBuf {
    jar.parent().and_then(Path::parent).unwrap_or(Path::new(".")).join(".nyx-jar")
}

/// Czy jar w instancji jest dokładnie tym, który złożył ten launcher.
pub fn up_to_date(e: &Embedded, jar: &Path) -> bool {
    let Ok(text) = fs::read_to_string(marker(jar)) else { return false };
    let Some((id, sha)) = text.trim().split_once(' ') else { return false };
    id == e.id && net::sha1_file(jar).map(|s| s == sha).unwrap_or(false)
}

/// Złóż jar: `sources` to jary Nyx, z których można wziąć pliki (brakujące i uszkodzone są pomijane).
pub fn install(client: &Client, e: &Embedded, jar: &Path, sources: &[PathBuf], sink: &Sink) -> Result<()> {
    install_with(e, jar, sources, |jobs| {
        stage(sink, "Pobieranie plików moda Nyx");
        let get = |rev: &str| {
            let list = jobs.iter().map(|(a, path)| {
                let url = format!("https://raw.githubusercontent.com/{}/{rev}/{}", crate::update::REPO, a.repo);
                Download::checked(url, path.clone(), Some(a.sha1.to_string()), Some(a.size))
            });
            net::fetch_all(client, list.collect(), sink)
        };
        get(env!("NYX_ASSETS_REV")).or_else(|err| {
            sink(Event::Log(format!("[Nyx] {err:#} – próbuję z gałęzi main")));
            get("main")
        })
    })
}

fn install_with(e: &Embedded, jar: &Path, sources: &[PathBuf], fetch: impl FnOnce(&[(&Asset, PathBuf)]) -> Result<()>) -> Result<()> {
    let assets = assets(e.list);
    let mut open: Vec<_> = sources.iter().filter_map(|p| zip::ZipArchive::new(File::open(p).ok()?).ok()).collect();
    // gdzie jest który plik: (jar, numer wpisu)
    let mut found: HashMap<&str, (usize, usize)> = HashMap::new();
    for (s, zip) in open.iter_mut().enumerate() {
        for a in &assets {
            if found.contains_key(a.sha1) {
                continue;
            }
            if let Some(i) = zip.index_for_name(a.name) {
                let mut hash = Sha1::new();
                let ok = zip.by_index(i).ok().filter(|f| f.size() == a.size).map(|mut f| std::io::copy(&mut f, &mut hash).is_ok());
                if ok == Some(true) && hex::encode(hash.finalize()) == a.sha1 {
                    found.insert(a.sha1, (s, i));
                }
            }
        }
    }

    // reszta z internetu; pobrane części zostają do następnej próby, gdy zerwie się połączenie
    let parts = marker(jar).with_file_name(".nyx-parts");
    let jobs: Vec<_> = assets.iter().filter(|a| !found.contains_key(a.sha1)).map(|a| (a, parts.join(a.sha1))).collect();
    if !jobs.is_empty() {
        fetch(&jobs)?;
    }

    let tmp = jar.with_extension("nyxpart");
    let mut out = zip::ZipWriter::new(std::io::BufWriter::new(File::create(&tmp).context("zapis moda Nyx")?));
    let mut slim = zip::ZipArchive::new(Cursor::new(e.jar))?;
    for i in 0..slim.len() {
        out.raw_copy_file(slim.by_index_raw(i)?)?;
    }
    for a in &assets {
        match found.get(a.sha1) {
            Some(&(s, i)) => out.raw_copy_file(open[s].by_index_raw(i)?)?,
            None => {
                // obrazki są już skompresowane, czcionki nie
                let how = if a.name.ends_with(".png") { zip::CompressionMethod::Stored } else { zip::CompressionMethod::Deflated };
                out.start_file(a.name, zip::write::SimpleFileOptions::default().compression_method(how))?;
                let mut data = Vec::new();
                File::open(parts.join(a.sha1))?.read_to_end(&mut data)?;
                out.write_all(&data)?;
            }
        }
    }
    out.finish()?.flush()?;
    // Windows nie podmieni otwartego pliku
    drop(open);
    let sha = net::sha1_file(&tmp)?;
    fs::rename(&tmp, jar).context("podmiana moda Nyx")?;
    fs::write(marker(jar), format!("{} {sha}", e.id))?;
    if parts.exists() {
        let _ = fs::remove_dir_all(&parts);
    }
    Ok(())
}

#[cfg(test)]
mod tests {
    use super::*;
    use anyhow::bail;

    fn zip_of(files: &[(&str, &[u8])]) -> Vec<u8> {
        let mut w = zip::ZipWriter::new(Cursor::new(Vec::new()));
        for (n, d) in files {
            w.start_file(*n, zip::write::SimpleFileOptions::default()).unwrap();
            w.write_all(d).unwrap();
        }
        w.finish().unwrap().into_inner()
    }

    fn read(jar: &Path, name: &str) -> Vec<u8> {
        let mut z = zip::ZipArchive::new(File::open(jar).unwrap()).unwrap();
        let mut v = Vec::new();
        z.by_name(name).unwrap().read_to_end(&mut v).unwrap();
        v
    }

    #[test]
    fn builds_from_old_jar_and_downloads_only_the_rest() {
        let dir = std::env::temp_dir().join(format!("nyx-jar-test-{}", std::process::id()));
        fs::create_dir_all(dir.join("mods")).unwrap();
        let jar = dir.join("mods/nyx.jar");
        let sha = |b: &[u8]| hex::encode(Sha1::digest(b));
        let list = format!("{} 3 a.png r/a.png\n{} 3 b.png r/b.png\n", sha(b"aaa"), sha(b"new"));
        let e = Embedded { mc: "x", id: "id1", jar: zip_of(&[("code", b"v2")]).leak(), list: list.leak() };
        // stary mod: a bez zmian, b w starej wersji (ten sam rozmiar)
        fs::write(&jar, zip_of(&[("code", b"v1"), ("a.png", b"aaa"), ("b.png", b"old")])).unwrap();
        let old = fs::read(&jar).unwrap();
        assert!(!up_to_date(&e, &jar));
        // brak internetu: stary jar zostaje nietknięty
        assert!(install_with(&e, &jar, &[jar.clone()], |_| bail!("offline")).is_err());
        assert_eq!(fs::read(&jar).unwrap(), old);

        install_with(&e, &jar, &[dir.join("nie-ma.jar"), jar.clone()], |jobs| {
            assert_eq!(jobs.iter().map(|j| j.0.repo).collect::<Vec<_>>(), ["r/b.png"]);
            fs::create_dir_all(jobs[0].1.parent().unwrap())?;
            Ok(fs::write(&jobs[0].1, b"new")?)
        })
        .unwrap();
        assert_eq!((read(&jar, "code"), read(&jar, "a.png"), read(&jar, "b.png")), (b"v2".to_vec(), b"aaa".to_vec(), b"new".to_vec()));
        assert!(up_to_date(&e, &jar) && !dir.join(".nyx-parts").exists());
        // podmieniony plik jest wykrywany
        fs::write(&jar, "zepsuty").unwrap();
        assert!(!up_to_date(&e, &jar));
        fs::remove_dir_all(&dir).unwrap();
    }

    #[test]
    fn embedded_jars_are_complete() {
        for e in JARS {
            assert_eq!(assets(e.list).len(), e.list.lines().count());
            let mut z = zip::ZipArchive::new(Cursor::new(e.jar)).unwrap();
            assert!(z.by_name("fabric.mod.json").is_ok(), "{}", e.mc);
        }
    }

    /// Przed wydaniem: `cargo test -p nyx_core -- --ignored` – składa prawdziwe jary i pobiera dwa pliki z GitHuba.
    #[test]
    #[ignore]
    fn real_jars_match_the_built_ones() {
        let dir = std::env::temp_dir().join(format!("nyx-jar-real-{}", std::process::id()));
        fs::create_dir_all(dir.join("mods")).unwrap();
        let sink: Sink = std::sync::Arc::new(|e| println!("{e:?}"));
        for (e, build) in JARS.iter().zip(["build", "build-1.21.4"]) {
            let full = PathBuf::from(env!("CARGO_MANIFEST_DIR")).join("../../nyx-mod").join(build).join("libs/nyx-1.0.0.jar");
            // źródło bez dwóch najmniejszych plików – te muszą przyjść z internetu
            let mut list = assets(e.list);
            list.sort_by_key(|a| a.size);
            let skip: Vec<_> = list.iter().take(2).map(|a| a.name).collect();
            let old = dir.join("old.jar");
            let mut from = zip::ZipArchive::new(File::open(&full).unwrap()).unwrap();
            let mut to = zip::ZipWriter::new(File::create(&old).unwrap());
            for i in 0..from.len() {
                let f = from.by_index_raw(i).unwrap();
                if !skip.contains(&f.name()) {
                    to.raw_copy_file(f).unwrap();
                }
            }
            to.finish().unwrap();
            let jar = dir.join("mods/nyx.jar");
            let t = std::time::Instant::now();
            install(&net::client(), e, &jar, &[old], &sink).unwrap();
            println!("{}: złożony w {:?}", e.mc, t.elapsed());
            let t = std::time::Instant::now();
            assert!(up_to_date(e, &jar));
            println!("sprawdzenie przy starcie: {:?}", t.elapsed());
            let mut z = zip::ZipArchive::new(File::open(&jar).unwrap()).unwrap();
            assert_eq!(z.len(), from.len());
            for i in 0..z.len() {
                let (mut a, mut b) = (Vec::new(), Vec::new());
                let mut f = z.by_index(i).unwrap();
                f.read_to_end(&mut a).unwrap();
                from.by_name(f.name()).unwrap().read_to_end(&mut b).unwrap();
                assert!(a == b, "{}", f.name());
            }
            if let Ok(keep) = std::env::var("NYX_KEEP") {
                fs::copy(&jar, PathBuf::from(keep).join(format!("nyx-{}.jar", e.mc))).unwrap();
            }
        }
        fs::remove_dir_all(&dir).unwrap();
    }
}
