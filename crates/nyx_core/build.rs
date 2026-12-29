//! Odchudza wbudowane jary moda Nyx: duże pliki (nieba, ikony, czcionki), które są już w publicznym repozytorium,
//! nie trafiają do exe. Zostaje po nich lista (SHA-1, rozmiar, ścieżka), a launcher składa z niej pełny jar u gracza.
//! Plik, którego jeszcze nie ma na GitHubie, zawsze zostaje w środku – bez gita jar jest po prostu pełny.

use sha1::{Digest, Sha1};
use std::collections::HashMap;
use std::io::{Cursor, Read};
use std::path::{Path, PathBuf};
use std::process::Command;

const JARS: &[(&str, &str)] = &[("1.21.11", "build"), ("1.21.4", "build-1.21.4")];
/// Mniejszych plików (po kompresji) nie warto wyjmować.
const MIN: u64 = 20_000;

fn git(root: &Path, args: &[&str]) -> Option<Vec<u8>> {
    let out = Command::new("git").arg("-C").arg(root).args(args).output().ok()?;
    out.status.success().then_some(out.stdout)
}

/// Commit na GitHubie i pliki moda w nim: SHA-1 obiektu gita → ścieżka w repozytorium.
fn published(root: &Path) -> Option<(String, HashMap<String, String>)> {
    let rev = String::from_utf8(git(root, &["rev-parse", "origin/main"])?).ok()?.trim().to_string();
    let list = git(root, &["ls-tree", "-r", "-z", &rev, "--", "nyx-mod/src"])?;
    let mut files = HashMap::new();
    for line in String::from_utf8_lossy(&list).split('\0') {
        // "100644 blob <sha>\t<ścieżka>"
        if let Some((meta, path)) = line.split_once('\t') {
            let plain = path.bytes().all(|b| b.is_ascii_alphanumeric() || b"/._-".contains(&b));
            if let (Some(sha), true) = (meta.split(' ').nth(2), plain) {
                files.insert(sha.to_string(), path.to_string());
            }
        }
    }
    Some((rev, files))
}

fn main() {
    let root = PathBuf::from(std::env::var("CARGO_MANIFEST_DIR").unwrap()).join("../..");
    let out = PathBuf::from(std::env::var("OUT_DIR").unwrap());
    println!("cargo:rerun-if-changed=build.rs");
    for watch in [".git/refs/remotes/origin/main", ".git/packed-refs"] {
        if root.join(watch).exists() {
            println!("cargo:rerun-if-changed={}", root.join(watch).display());
        }
    }
    let (rev, files) = published(&root).unwrap_or_default();
    println!("cargo:rustc-env=NYX_ASSETS_REV={rev}");

    for (mc, dir) in JARS {
        let path = root.join("nyx-mod").join(dir).join("libs/nyx-1.0.0.jar");
        println!("cargo:rerun-if-changed={}", path.display());
        let bytes = std::fs::read(&path).unwrap_or_else(|e| panic!("najpierw zbuduj mod ({}): {e}", path.display()));
        let mut jar = zip::ZipArchive::new(Cursor::new(&bytes)).expect("jar moda");
        let mut slim = zip::ZipWriter::new(Cursor::new(Vec::new()));
        let mut list = String::new();
        for i in 0..jar.len() {
            let mut entry = jar.by_index(i).unwrap();
            if entry.compressed_size() >= MIN {
                let mut data = Vec::new();
                entry.read_to_end(&mut data).unwrap();
                let blob = Sha1::new().chain_update(format!("blob {}\0", data.len())).chain_update(&data).finalize();
                if let Some(repo) = files.get(&hex::encode(blob)) {
                    list += &format!("{} {} {} {repo}\n", hex::encode(Sha1::digest(&data)), data.len(), entry.name());
                    continue;
                }
            }
            drop(entry);
            slim.raw_copy_file(jar.by_index_raw(i).unwrap()).unwrap();
        }
        let slim = slim.finish().unwrap().into_inner();
        let id = hex::encode(Sha1::new().chain_update(&slim).chain_update(&list).finalize());
        std::fs::write(out.join(format!("nyx-{mc}.jar")), slim).unwrap();
        std::fs::write(out.join(format!("nyx-{mc}.txt")), list).unwrap();
        std::fs::write(out.join(format!("nyx-{mc}.id")), id).unwrap();
    }
}
