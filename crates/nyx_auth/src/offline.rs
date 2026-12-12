use crate::{Account, AccountKind};
use anyhow::{bail, Result};
use md5::{Digest, Md5};

/// Konto offline. UUID liczone tak samo jak w serwerach w trybie offline:
/// MD5("OfflinePlayer:<nick>") z ustawioną wersją 3.
pub fn offline_account(name: &str) -> Result<Account> {
    let name = name.trim();
    let valid = (3..=16).contains(&name.len())
        && name.chars().all(|c| c.is_ascii_alphanumeric() || c == '_');
    if !valid {
        bail!("Nick musi mieć 3–16 znaków: litery, cyfry lub _");
    }
    let mut hash: [u8; 16] = Md5::digest(format!("OfflinePlayer:{name}").as_bytes()).into();
    hash[6] = (hash[6] & 0x0f) | 0x30;
    hash[8] = (hash[8] & 0x3f) | 0x80;
    let id: String = hash.iter().map(|b| format!("{b:02x}")).collect();

    Ok(Account {
        id,
        name: name.to_string(),
        kind: AccountKind::Offline,
        access_token: "0".into(),
        refresh_token: None,
        expires_at: u64::MAX,
        xuid: None,
    })
}
