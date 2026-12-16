use crate::{Event, Sink};
use anyhow::{bail, Context, Result};
use reqwest::blocking::Client;
use serde::de::DeserializeOwned;
use sha1::{Digest, Sha1};
use std::fs::{self, File};
use std::io;
use std::path::{Path, PathBuf};
use std::sync::atomic::{AtomicUsize, Ordering};
use std::sync::Mutex;
use std::time::Duration;

const WORKERS: usize = 16;

pub fn client() -> Client {
    Client::builder()
        .user_agent(concat!("NyxClient/", env!("CARGO_PKG_VERSION")))
        .connect_timeout(Duration::from_secs(15))
        .timeout(Duration::from_secs(300))
        .build()
        .expect("nie udało się utworzyć klienta HTTP")
}

pub fn get_json<T: DeserializeOwned>(client: &Client, url: &str) -> Result<T> {
    let res = client.get(url).send().with_context(|| format!("GET {url}"))?;
    let res = res.error_for_status()?;
    Ok(res.json()?)
}

pub fn sha1_file(path: &Path) -> Result<String> {
    let mut file = File::open(path)?;
    let mut hasher = Sha1::new();
    io::copy(&mut file, &mut hasher)?;
    Ok(hex::encode(hasher.finalize()))
}

#[derive(Debug, Clone)]
pub struct Download {
    pub url: String,
    pub path: PathBuf,
    pub sha1: Option<String>,
    pub size: Option<u64>,
}

impl Download {
    pub fn new(url: impl Into<String>, path: PathBuf) -> Self {
        Self { url: url.into(), path, sha1: None, size: None }
    }

    pub fn checked(url: impl Into<String>, path: PathBuf, sha1: Option<String>, size: Option<u64>) -> Self {
        Self { url: url.into(), path, sha1, size }
    }

    /// Szybkie sprawdzenie: istnieje i ma dobry rozmiar → pomijamy.
    fn needed(&self) -> bool {
        match fs::metadata(&self.path) {
            Ok(meta) => match self.size {
                Some(size) => meta.len() != size,
                None => meta.len() == 0,
            },
            Err(_) => true,
        }
    }
}

/// Pobierz jeden plik (z 3 próbami i weryfikacją SHA-1).
pub fn fetch(client: &Client, d: &Download) -> Result<()> {
    if let Some(dir) = d.path.parent() {
        fs::create_dir_all(dir)?;
    }
    let mut last_err = None;
    for attempt in 0..3 {
        if attempt > 0 {
            std::thread::sleep(Duration::from_millis(500 * attempt));
        }
        match try_fetch(client, d) {
            Ok(()) => return Ok(()),
            Err(e) => last_err = Some(e),
        }
    }
    Err(last_err.unwrap()).with_context(|| format!("Nie udało się pobrać {}", d.url))
}

fn try_fetch(client: &Client, d: &Download) -> Result<()> {
    let bytes = client.get(&d.url).send()?.error_for_status()?.bytes()?;
    if let Some(expected) = &d.sha1 {
        let got = hex::encode(Sha1::digest(&bytes));
        if !got.eq_ignore_ascii_case(expected) {
            bail!("zła suma SHA-1 ({got} ≠ {expected})");
        }
    }
    let tmp = d.path.with_extension("nyxpart");
    fs::write(&tmp, &bytes)?;
    fs::rename(&tmp, &d.path)?;
    Ok(())
}

/// Które pliki trzeba pobrać – sprawdzanie tysięcy plików (assety) równolegle na kilku wątkach.
fn missing(jobs: Vec<Download>) -> Vec<Download> {
    if jobs.len() < 256 {
        return jobs.into_iter().filter(Download::needed).collect();
    }
    let threads = std::thread::available_parallelism().map(|n| n.get()).unwrap_or(4).clamp(2, 8);
    let chunk = jobs.len().div_ceil(threads);
    let flags: Vec<bool> = std::thread::scope(|s| {
        let parts: Vec<_> = jobs.chunks(chunk).map(|c| s.spawn(move || c.iter().map(Download::needed).collect::<Vec<_>>())).collect();
        parts.into_iter().flat_map(|h| h.join().unwrap_or_default()).collect()
    });
    jobs.into_iter().zip(flags).filter_map(|(j, need)| need.then_some(j)).collect()
}

/// Pobierz wiele plików równolegle, raportując postęp.
pub fn fetch_all(client: &Client, jobs: Vec<Download>, sink: &Sink) -> Result<()> {
    let jobs = missing(jobs);
    let total = jobs.len();
    if total == 0 {
        return Ok(());
    }
    sink(Event::Progress { done: 0, total });

    let next = AtomicUsize::new(0);
    let done = AtomicUsize::new(0);
    let error: Mutex<Option<anyhow::Error>> = Mutex::new(None);

    std::thread::scope(|scope| {
        for _ in 0..WORKERS.min(total) {
            scope.spawn(|| loop {
                if error.lock().unwrap().is_some() {
                    return;
                }
                let i = next.fetch_add(1, Ordering::Relaxed);
                let Some(job) = jobs.get(i) else { return };
                if let Err(e) = fetch(client, job) {
                    error.lock().unwrap().get_or_insert(e);
                    return;
                }
                let n = done.fetch_add(1, Ordering::Relaxed) + 1;
                if n % 8 == 0 || n == total {
                    sink(Event::Progress { done: n, total });
                }
            });
        }
    });

    match error.into_inner().unwrap() {
        Some(e) => Err(e),
        None => Ok(()),
    }
}

/// Pobierz JSON do pliku cache; przy braku sieci użyj ostatniej kopii.
pub fn cached_json<T: DeserializeOwned>(client: &Client, url: &str, path: &Path, sha1: Option<&str>) -> Result<T> {
    let fresh = match (sha1, path.exists()) {
        (Some(hash), true) => sha1_file(path).map(|h| h.eq_ignore_ascii_case(hash)).unwrap_or(false),
        _ => false,
    };
    if !fresh {
        let dl = Download::checked(url, path.to_path_buf(), sha1.map(String::from), None);
        if let Err(e) = fetch(client, &dl) {
            if !path.exists() {
                return Err(e);
            }
        }
    }
    let text = fs::read_to_string(path)?;
    serde_json::from_str(&text).with_context(|| format!("Uszkodzony plik {}", path.display()))
}
