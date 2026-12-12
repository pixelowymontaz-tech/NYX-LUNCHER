//! Skórki i peleryny: pobieranie (bez logowania) i zmiana skina (konto Microsoft).

use anyhow::{bail, Context, Result};
use base64::Engine;
use reqwest::blocking::{multipart, Client};
use serde_json::Value;

#[derive(Debug, Clone, Default)]
pub struct SkinInfo {
    pub skin_url: Option<String>,
    pub slim: bool,
    pub cape_url: Option<String>,
}

/// Tekstury gracza z serwera sesji Mojang (działa dla każdego UUID premium).
pub fn fetch_info(client: &Client, uuid: &str) -> Result<SkinInfo> {
    let url = format!("https://sessionserver.mojang.com/session/minecraft/profile/{uuid}");
    let res = client.get(url).send()?;
    if res.status().as_u16() == 204 || res.status().as_u16() == 404 {
        bail!("Brak profilu premium");
    }
    let v: Value = res.error_for_status()?.json()?;
    let encoded = v["properties"]
        .as_array()
        .and_then(|p| p.iter().find(|p| p["name"] == "textures"))
        .and_then(|p| p["value"].as_str())
        .context("Profil bez tekstur")?;
    let decoded = base64::engine::general_purpose::STANDARD.decode(encoded)?;
    let tex: Value = serde_json::from_slice(&decoded)?;
    let skin = &tex["textures"]["SKIN"];
    Ok(SkinInfo {
        skin_url: skin["url"].as_str().map(String::from),
        slim: skin["metadata"]["model"].as_str() == Some("slim"),
        cape_url: tex["textures"]["CAPE"]["url"].as_str().map(String::from),
    })
}

/// UUID premium dla nicku (używane przy kontach offline, żeby pokazać „prawdziwy” skin).
pub fn uuid_for_name(client: &Client, name: &str) -> Result<String> {
    let v: Value = client
        .get(format!("https://api.mojang.com/users/profiles/minecraft/{name}"))
        .send()?
        .error_for_status()?
        .json()?;
    v["id"].as_str().map(String::from).context("Nie ma takiego gracza")
}

pub fn download(client: &Client, url: &str) -> Result<Vec<u8>> {
    // Tekstury Mojang są pod http – wymuszamy https.
    let url = url.replacen("http://", "https://", 1);
    Ok(client.get(url).send()?.error_for_status()?.bytes()?.to_vec())
}

/// Ustaw nowy skin na koncie Microsoft.
pub fn upload(client: &Client, access_token: &str, png: Vec<u8>, slim: bool) -> Result<()> {
    let part = multipart::Part::bytes(png).file_name("skin.png").mime_str("image/png")?;
    let form = multipart::Form::new()
        .text("variant", if slim { "slim" } else { "classic" })
        .part("file", part);
    let res = client
        .post("https://api.minecraftservices.com/minecraft/profile/skins")
        .bearer_auth(access_token)
        .multipart(form)
        .send()?;
    if !res.status().is_success() {
        bail!("Mojang odrzucił skin ({}): {}", res.status(), res.text().unwrap_or_default());
    }
    Ok(())
}
