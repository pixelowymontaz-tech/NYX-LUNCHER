use serde::{de::DeserializeOwned, Serialize};
use std::fs;
use std::path::{Path, PathBuf};

/// Układ katalogu danych (%APPDATA%\NyxClient na Windows).
#[derive(Debug, Clone)]
pub struct Paths {
    pub root: PathBuf,
}

impl Paths {
    pub fn new() -> Self {
        // tylko do testów: inny katalog danych niż prawdziwy
        #[cfg(debug_assertions)]
        if let Some(root) = std::env::var_os("NYX_DATA").map(PathBuf::from) {
            let _ = fs::create_dir_all(&root);
            return Self { root };
        }
        let root = dirs::data_dir()
            .unwrap_or_else(|| PathBuf::from("."))
            .join("NyxClient");
        let _ = fs::create_dir_all(&root);
        Self { root }
    }

    pub fn versions(&self) -> PathBuf {
        self.root.join("versions")
    }
    pub fn libraries(&self) -> PathBuf {
        self.root.join("libraries")
    }
    pub fn assets(&self) -> PathBuf {
        self.root.join("assets")
    }
    pub fn runtimes(&self) -> PathBuf {
        self.root.join("runtimes")
    }
    pub fn instances(&self) -> PathBuf {
        self.root.join("instances")
    }
    pub fn accounts_file(&self) -> PathBuf {
        self.root.join("accounts.json")
    }
    pub fn settings_file(&self) -> PathBuf {
        self.root.join("settings.json")
    }
}

impl Default for Paths {
    fn default() -> Self {
        Self::new()
    }
}

pub fn read_json<T: DeserializeOwned>(path: &Path) -> Option<T> {
    fs::read_to_string(path).ok().and_then(|s| serde_json::from_str(&s).ok())
}

pub fn write_json<T: Serialize>(path: &Path, value: &T) -> anyhow::Result<()> {
    if let Some(dir) = path.parent() {
        fs::create_dir_all(dir)?;
    }
    fs::write(path, serde_json::to_string_pretty(value)?)?;
    Ok(())
}
