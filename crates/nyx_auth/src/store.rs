use crate::Account;
use anyhow::Result;
use serde::{Deserialize, Serialize};
use std::fs;
use std::path::{Path, PathBuf};

#[derive(Debug, Default, Serialize, Deserialize)]
pub struct AccountStore {
    pub accounts: Vec<Account>,
    pub selected: Option<String>,
    #[serde(skip)]
    path: PathBuf,
}

impl AccountStore {
    pub fn load(path: &Path) -> Self {
        let mut store: AccountStore = fs::read_to_string(path)
            .ok()
            .and_then(|s| serde_json::from_str(&s).ok())
            .unwrap_or_default();
        store.path = path.to_path_buf();
        store
    }

    pub fn save(&self) -> Result<()> {
        if let Some(dir) = self.path.parent() {
            fs::create_dir_all(dir)?;
        }
        fs::write(&self.path, serde_json::to_string_pretty(self)?)?;
        Ok(())
    }

    pub fn selected(&self) -> Option<&Account> {
        let id = self.selected.as_deref()?;
        self.accounts.iter().find(|a| a.id == id)
    }

    /// Dodaj albo zaktualizuj konto i ustaw je jako aktywne.
    pub fn upsert(&mut self, account: Account) {
        self.selected = Some(account.id.clone());
        match self.accounts.iter_mut().find(|a| a.id == account.id) {
            Some(existing) => *existing = account,
            None => self.accounts.push(account),
        }
    }

    pub fn remove(&mut self, id: &str) {
        self.accounts.retain(|a| a.id != id);
        if self.selected.as_deref() == Some(id) {
            self.selected = self.accounts.first().map(|a| a.id.clone());
        }
    }
}
