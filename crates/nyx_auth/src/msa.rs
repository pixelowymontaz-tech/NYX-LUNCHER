//! Logowanie Microsoft → Xbox Live → XSTS → Minecraft.
//!
//! Używamy publicznego klienta Microsoft (ten sam, którego używa oficjalny
//! launcher Minecraft) i przepływu „device code” na login.live.com. Dzięki temu
//! nie trzeba zakładać aplikacji w Azure (która wymaga karty) ani czekać na
//! akceptację Mojang. Gracz wpisuje krótki kod na microsoft.com/link i gotowe.

use crate::{now, Account, AccountKind};
use anyhow::{anyhow, bail, Context, Result};
use reqwest::blocking::Client;
use serde::Deserialize;
use serde_json::{json, Value};
use std::sync::atomic::{AtomicBool, Ordering};
use std::thread::sleep;
use std::time::{Duration, Instant};

pub const CLIENT_ID: &str = "00000000402b5328";
const SCOPE: &str = "service::user.auth.xboxlive.com::MBI_SSL";
const DEVICE_URL: &str = "https://login.live.com/oauth20_connect.srf";
const TOKEN_URL: &str = "https://login.live.com/oauth20_token.srf";
const XBL_URL: &str = "https://user.auth.xboxlive.com/user/authenticate";
const XSTS_URL: &str = "https://xsts.auth.xboxlive.com/xsts/authorize";
const MC_LOGIN_URL: &str = "https://api.minecraftservices.com/authentication/login_with_xbox";
const MC_PROFILE_URL: &str = "https://api.minecraftservices.com/minecraft/profile";

/// Kod do wpisania przez gracza.
#[derive(Debug, Clone, Deserialize)]
pub struct DeviceCode {
    pub user_code: String,
    pub device_code: String,
    pub verification_uri: String,
    pub expires_in: u64,
    pub interval: u64,
}

#[derive(Deserialize)]
struct MsaToken {
    access_token: String,
    refresh_token: Option<String>,
}

/// Krok 1: poproś Microsoft o kod.
pub fn begin_device_login(client: &Client) -> Result<DeviceCode> {
    let res = client
        .post(DEVICE_URL)
        .form(&[
            ("client_id", CLIENT_ID),
            ("scope", SCOPE),
            ("response_type", "device_code"),
        ])
        .send()
        .context("Brak połączenia z login.live.com")?;
    let status = res.status();
    let text = res.text()?;
    if !status.is_success() {
        bail!("Microsoft odrzucił prośbę o kod ({status}): {text}");
    }
    Ok(serde_json::from_str(&text)?)
}

/// Krok 2: czekaj aż gracz wpisze kod, potem zaloguj do Minecrafta.
pub fn finish_device_login(
    client: &Client,
    code: &DeviceCode,
    cancel: &AtomicBool,
    on_stage: impl Fn(&str),
) -> Result<Account> {
    let deadline = Instant::now() + Duration::from_secs(code.expires_in.max(60));
    let mut interval = code.interval.max(1);

    loop {
        for _ in 0..interval * 10 {
            if cancel.load(Ordering::Relaxed) {
                bail!("Logowanie anulowane");
            }
            sleep(Duration::from_millis(100));
        }
        if Instant::now() > deadline {
            bail!("Kod wygasł – spróbuj jeszcze raz");
        }

        let v: Value = client
            .post(TOKEN_URL)
            .form(&[
                ("client_id", CLIENT_ID),
                ("grant_type", "urn:ietf:params:oauth:grant-type:device_code"),
                ("device_code", code.device_code.as_str()),
            ])
            .send()?
            .json()?;

        if let Some(err) = v.get("error").and_then(Value::as_str) {
            match err {
                "authorization_pending" => continue,
                "slow_down" => {
                    interval += 5;
                    continue;
                }
                "expired_token" => bail!("Kod wygasł – spróbuj jeszcze raz"),
                "authorization_declined" | "access_denied" => bail!("Odmówiono dostępu"),
                other => {
                    let desc = v.get("error_description").and_then(Value::as_str).unwrap_or("");
                    if other == "invalid_grant" {
                        bail!("Microsoft nie przyjął logowania kodem dla tego konta. Użyj „Zaloguj przez przeglądarkę”.");
                    }
                    bail!("Błąd Microsoft: {other} {desc}");
                }
            }
        }

        let tok: MsaToken = serde_json::from_value(v)?;
        return account_from_msa(client, &tok.access_token, tok.refresh_token, &on_stage);
    }
}

const REDIRECT: &str = "https://login.live.com/oauth20_desktop.srf";

/// Logowanie przez przeglądarkę (dla kont, których nie przyjmuje kod z microsoft.com/link).
/// Po zalogowaniu Microsoft przekierowuje na pustą stronę z `?code=…` w adresie.
pub fn browser_login_url() -> String {
    format!(
        "https://login.live.com/oauth20_authorize.srf?client_id={CLIENT_ID}&response_type=code&scope={}&redirect_uri={}&prompt=select_account",
        SCOPE.replace(':', "%3A"),
        REDIRECT.replace(':', "%3A").replace('/', "%2F")
    )
}

/// Wyciągnij kod z wklejonego adresu (albo samego kodu).
fn code_from_paste(pasted: &str) -> Option<String> {
    let p = pasted.trim();
    let code = match p.find("code=") {
        Some(i) => p[i + 5..].split(['&', '#']).next().unwrap_or(""),
        None if !p.contains('/') && !p.contains(' ') => p,
        None => "",
    };
    let code = code.replace("%24", "$").replace("%2A", "*").replace("%21", "!");
    (!code.is_empty()).then_some(code)
}

/// Dokończ logowanie przez przeglądarkę wklejonym adresem.
pub fn finish_browser_login(client: &Client, pasted: &str, on_stage: impl Fn(&str)) -> Result<Account> {
    if pasted.contains("error=") {
        bail!("Microsoft przerwał logowanie – spróbuj jeszcze raz");
    }
    let code = code_from_paste(pasted).ok_or_else(|| anyhow!("Wklej cały adres strony po zalogowaniu (zawiera „code=”)"))?;
    on_stage("Microsoft");
    let res = client
        .post(TOKEN_URL)
        .form(&[
            ("client_id", CLIENT_ID),
            ("grant_type", "authorization_code"),
            ("code", code.as_str()),
            ("redirect_uri", REDIRECT),
            ("scope", SCOPE),
        ])
        .send()
        .context("Brak połączenia z login.live.com")?;
    let v: Value = res.json()?;
    if let Some(err) = v.get("error").and_then(Value::as_str) {
        let desc = v.get("error_description").and_then(Value::as_str).unwrap_or("");
        bail!("Błąd Microsoft: {err} {desc} – kod jest jednorazowy i ważny kilka minut, zaloguj się jeszcze raz");
    }
    let tok: MsaToken = serde_json::from_value(v)?;
    account_from_msa(client, &tok.access_token, tok.refresh_token, &on_stage)
}

/// Odśwież wygasłą sesję bez ponownego wpisywania kodu.
pub fn refresh(client: &Client, account: &Account) -> Result<Account> {
    let rt = account
        .refresh_token
        .as_deref()
        .ok_or_else(|| anyhow!("Brak tokenu odświeżania – zaloguj się ponownie"))?;
    let res = client
        .post(TOKEN_URL)
        .form(&[
            ("client_id", CLIENT_ID),
            ("grant_type", "refresh_token"),
            ("refresh_token", rt),
            ("scope", SCOPE),
        ])
        .send()?;
    if !res.status().is_success() {
        bail!("Sesja Microsoft wygasła – zaloguj się ponownie ({})", res.status());
    }
    let tok: MsaToken = res.json()?;
    let refresh = tok.refresh_token.or_else(|| Some(rt.to_string()));
    account_from_msa(client, &tok.access_token, refresh, &|_| {})
}

fn account_from_msa(
    client: &Client,
    msa_token: &str,
    refresh_token: Option<String>,
    on_stage: &dyn Fn(&str),
) -> Result<Account> {
    on_stage("Xbox Live…");
    let (xbl, uhs) = xbox_live(client, msa_token)?;
    on_stage("Xbox XSTS…");
    let (xsts, xuid) = xsts(client, &xbl)?;
    on_stage("Minecraft…");
    let (mc_token, expires_in) = minecraft_login(client, &uhs, &xsts)?;
    on_stage("Profil gracza…");
    let (id, name) = profile(client, &mc_token)?;

    Ok(Account {
        id,
        name,
        kind: AccountKind::Microsoft,
        access_token: mc_token,
        refresh_token,
        expires_at: now() + expires_in,
        xuid,
    })
}

fn xbox_live(client: &Client, msa_token: &str) -> Result<(String, String)> {
    // Tokeny z login.live.com bywają przyjmowane z różnym prefiksem – próbujemy po kolei.
    let mut last = String::new();
    for ticket in [format!("t={msa_token}"), format!("d={msa_token}"), msa_token.to_string()] {
        let res = client
            .post(XBL_URL)
            .header("Accept", "application/json")
            .header("x-xbl-contract-version", "1")
            .json(&json!({
                "Properties": {
                    "AuthMethod": "RPS",
                    "SiteName": "user.auth.xboxlive.com",
                    "RpsTicket": ticket,
                },
                "RelyingParty": "http://auth.xboxlive.com",
                "TokenType": "JWT",
            }))
            .send()?;
        if res.status().is_success() {
            let v: Value = res.json()?;
            let token = str_at(&v, "/Token")?;
            let uhs = str_at(&v, "/DisplayClaims/xui/0/uhs")?;
            return Ok((token, uhs));
        }
        last = format!("{} {}", res.status(), res.text().unwrap_or_default());
    }
    bail!("Xbox Live odrzucił logowanie: {last}")
}

fn xsts(client: &Client, xbl: &str) -> Result<(String, Option<String>)> {
    let res = client
        .post(XSTS_URL)
        .header("Accept", "application/json")
        .json(&json!({
            "Properties": { "SandboxId": "RETAIL", "UserTokens": [xbl] },
            "RelyingParty": "rp://api.minecraftservices.com/",
            "TokenType": "JWT",
        }))
        .send()?;
    let status = res.status();
    let v: Value = res.json().unwrap_or(Value::Null);
    if !status.is_success() {
        let msg = match v.get("XErr").and_then(Value::as_u64) {
            Some(2148916233) => "To konto Microsoft nie ma profilu Xbox. Wejdź na xbox.com, załóż profil i spróbuj ponownie.",
            Some(2148916235) => "Xbox Live jest niedostępny w Twoim kraju.",
            Some(2148916236) | Some(2148916237) => "Konto wymaga weryfikacji wieku na xbox.com.",
            Some(2148916238) => "Konto dziecka – rodzic musi dodać je do Rodziny Microsoft.",
            _ => "XSTS odrzucił logowanie.",
        };
        bail!("{msg} ({status})");
    }
    let token = str_at(&v, "/Token")?;
    let xuid = v.pointer("/DisplayClaims/xui/0/xid").and_then(Value::as_str).map(String::from);
    Ok((token, xuid))
}

fn minecraft_login(client: &Client, uhs: &str, xsts: &str) -> Result<(String, u64)> {
    let res = client
        .post(MC_LOGIN_URL)
        .json(&json!({ "identityToken": format!("XBL3.0 x={uhs};{xsts}") }))
        .send()?;
    let status = res.status();
    if !status.is_success() {
        bail!("Minecraft odrzucił logowanie ({status}): {}", res.text().unwrap_or_default());
    }
    let v: Value = res.json()?;
    let token = str_at(&v, "/access_token")?;
    let expires = v.get("expires_in").and_then(Value::as_u64).unwrap_or(86_400);
    Ok((token, expires))
}

fn profile(client: &Client, mc_token: &str) -> Result<(String, String)> {
    let res = client.get(MC_PROFILE_URL).bearer_auth(mc_token).send()?;
    if res.status().as_u16() == 404 {
        bail!("To konto nie ma kupionego Minecraft: Java Edition.");
    }
    if !res.status().is_success() {
        bail!("Nie udało się pobrać profilu ({})", res.status());
    }
    let v: Value = res.json()?;
    Ok((str_at(&v, "/id")?, str_at(&v, "/name")?))
}

fn str_at(v: &Value, ptr: &str) -> Result<String> {
    v.pointer(ptr)
        .and_then(Value::as_str)
        .map(String::from)
        .ok_or_else(|| anyhow!("Nieoczekiwana odpowiedź serwera (brak {ptr})"))
}
