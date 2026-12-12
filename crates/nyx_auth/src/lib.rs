//! Konta graczy NyxClient.
//!
//! * [`msa`]     – logowanie Microsoft kodem urządzenia (microsoft.com/link),
//!                 bez własnej aplikacji w Azure, więc bez karty kredytowej.
//! * [`offline`] – konta offline (do gry na serwerach bez weryfikacji / testów).
//! * [`store`]   – zapis i wybór kont na dysku.

pub mod msa;
pub mod offline;
pub mod skin;
pub mod store;

use serde::{Deserialize, Serialize};
use std::time::{SystemTime, UNIX_EPOCH};

pub use store::AccountStore;

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "lowercase")]
pub enum AccountKind {
    Microsoft,
    Offline,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct Account {
    /// UUID gracza bez myślników.
    pub id: String,
    pub name: String,
    pub kind: AccountKind,
    /// Token Minecraft (Bearer) – dla offline dowolny ciąg.
    pub access_token: String,
    /// Token odświeżania Microsoft.
    #[serde(default)]
    pub refresh_token: Option<String>,
    /// Unix (s), kiedy wygasa `access_token`.
    #[serde(default)]
    pub expires_at: u64,
    #[serde(default)]
    pub xuid: Option<String>,
}

impl Account {
    /// Czy token trzeba odświeżyć (z 5-minutowym zapasem).
    pub fn is_expired(&self) -> bool {
        self.kind == AccountKind::Microsoft && self.expires_at <= now() + 300
    }

    pub fn user_type(&self) -> &'static str {
        match self.kind {
            AccountKind::Microsoft => "msa",
            AccountKind::Offline => "legacy",
        }
    }
}

pub(crate) fn now() -> u64 {
    SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|d| d.as_secs())
        .unwrap_or(0)
}
