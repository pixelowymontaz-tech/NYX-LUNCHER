//! Budowanie komendy Javy i uruchamianie gry.

use crate::install::Prepared;
use crate::instance::Instance;
use crate::settings::Settings;
use crate::{stage, Event, Sink};
use anyhow::{Context, Result};
use std::collections::HashMap;
use std::io::{BufRead, BufReader, Read};
use std::path::PathBuf;
use std::process::{Child, Command, Stdio};

/// Dane gracza potrzebne grze (niezależne od modułu logowania).
#[derive(Debug, Clone)]
pub struct LaunchAuth {
    pub name: String,
    pub uuid: String,
    pub access_token: String,
    pub xuid: String,
    pub user_type: String,
}

pub fn build_args(prep: &Prepared, inst: &Instance, auth: &LaunchAuth, settings: &Settings) -> Vec<String> {
    let sep = if cfg!(windows) { ";" } else { ":" };
    let classpath = prep
        .classpath
        .iter()
        .map(|p| p.to_string_lossy().into_owned())
        .collect::<Vec<_>>()
        .join(sep);
    let s = |p: &PathBuf| p.to_string_lossy().into_owned();

    let vars: HashMap<&str, String> = HashMap::from([
        ("auth_player_name", auth.name.clone()),
        ("version_name", prep.version.id.clone()),
        ("game_directory", s(&inst.dir)),
        ("assets_root", s(&prep.assets_root)),
        ("assets_index_name", prep.assets_index.clone()),
        ("game_assets", s(&prep.game_assets)),
        ("auth_uuid", auth.uuid.clone()),
        ("auth_access_token", auth.access_token.clone()),
        ("auth_session", format!("token:{}:{}", auth.access_token, auth.uuid)),
        ("auth_xuid", auth.xuid.clone()),
        ("clientid", "0".into()),
        ("user_type", auth.user_type.clone()),
        ("user_properties", "{}".into()),
        ("version_type", "NyxClient".into()),
        ("natives_directory", s(&prep.natives_dir)),
        ("launcher_name", "NyxClient".into()),
        ("launcher_version", env!("CARGO_PKG_VERSION").into()),
        ("classpath", classpath),
        ("classpath_separator", sep.into()),
        ("library_directory", s(&prep.libraries_dir)),
        ("resolution_width", settings.width.to_string()),
        ("resolution_height", settings.height.to_string()),
    ]);
    let fill = |arg: &str| -> String {
        let mut out = arg.to_string();
        for (k, v) in &vars {
            out = out.replace(&format!("${{{k}}}"), v);
        }
        out
    };

    let mut args = vec![
        format!("-Xms{}M", settings.min_ram_mb.min(settings.max_ram_mb)),
        format!("-Xmx{}M", settings.max_ram_mb),
    ];
    args.extend(settings.jvm_args.split_whitespace().map(String::from));

    match prep.version.arguments.as_ref().filter(|a| !a.jvm.is_empty()) {
        Some(a) => args.extend(a.jvm.iter().flat_map(|v| v.resolve()).map(|a| fill(&a))),
        None => {
            if cfg!(target_os = "macos") {
                args.push("-XstartOnFirstThread".into());
            }
            args.push(fill("-Djava.library.path=${natives_directory}"));
            args.push(fill("-Dminecraft.launcher.brand=${launcher_name}"));
            args.push("-cp".into());
            args.push(fill("${classpath}"));
        }
    }

    args.push(prep.version.main_class.clone());

    match (&prep.version.arguments, &prep.version.minecraft_arguments) {
        (Some(a), _) if !a.game.is_empty() => {
            args.extend(a.game.iter().flat_map(|v| v.resolve()).map(|a| fill(&a)))
        }
        (_, Some(legacy)) => args.extend(legacy.split_whitespace().map(fill)),
        _ => {}
    }

    args.extend([
        "--width".into(),
        settings.width.to_string(),
        "--height".into(),
        settings.height.to_string(),
    ]);
    if settings.fullscreen {
        args.push("--fullscreen".into());
    }
    args.extend(settings.game_args.split_whitespace().map(String::from));
    args
}

/// Uruchom grę; logi z gry lecą do `sink` jako [`Event::Log`].
pub fn spawn(prep: &Prepared, inst: &Instance, auth: &LaunchAuth, settings: &Settings, sink: &Sink) -> Result<Child> {
    stage(sink, "Uruchamianie gry");
    let args = build_args(prep, inst, auth, settings);

    // Nie wypisujemy tokenu do konsoli.
    let shown: Vec<String> = args
        .iter()
        .map(|a| if a == &auth.access_token && auth.access_token.len() > 8 { "••••••".into() } else { a.clone() })
        .collect();
    sink(Event::Log(format!("[Nyx] {} {}", prep.java.display(), shown.join(" "))));

    if !settings.pre_launch_cmd.trim().is_empty() {
        sink(Event::Log(format!("[Nyx] Komenda przed startem: {}", settings.pre_launch_cmd)));
        let status = crate::settings::run_shell(&settings.pre_launch_cmd, &inst.dir)?;
        if !status.success() {
            anyhow::bail!("Komenda przed startem zakończyła się błędem ({status})");
        }
    }

    if settings.high_perf_gpu {
        prefer_dedicated_gpu(&prep.java);
    }

    // Wrapper (np. `prime-run`, `gamemoderun`) – java staje się jego argumentem.
    let mut wrapper = settings.wrapper_cmd.split_whitespace();
    let mut cmd = match wrapper.next() {
        Some(program) => {
            let mut c = Command::new(program);
            c.args(wrapper).arg(&prep.java);
            c
        }
        None => Command::new(&prep.java),
    };
    cmd.args(&args)
        .current_dir(&inst.dir)
        .stdin(Stdio::null())
        .stdout(Stdio::piped())
        .stderr(Stdio::piped());
    #[cfg(windows)]
    {
        use std::os::windows::process::CommandExt;
        cmd.creation_flags(0x0800_0000); // CREATE_NO_WINDOW
    }

    let mut child = cmd.spawn().with_context(|| format!("Nie można uruchomić {}", prep.java.display()))?;
    if let Some(out) = child.stdout.take() {
        pipe(out, sink.clone());
    }
    if let Some(err) = child.stderr.take() {
        pipe(err, sink.clone());
    }
    Ok(child)
}

fn pipe(stream: impl Read + Send + 'static, sink: Sink) {
    std::thread::spawn(move || {
        for line in BufReader::new(stream).lines().map_while(Result::ok) {
            sink(Event::Log(line));
        }
    });
}

/// Windows: każ uruchamiać tę Javę na mocnej karcie graficznej (jak „Ustawienia grafiki → Wysoka wydajność”).
/// Bez tego laptopy z dwiema kartami często odpalają grę na zintegrowanej – kilka razy mniej FPS.
#[cfg(windows)]
fn prefer_dedicated_gpu(java: &std::path::Path) {
    use winreg::enums::HKEY_CURRENT_USER;
    let Ok((key, _)) = winreg::RegKey::predef(HKEY_CURRENT_USER).create_subkey(r"Software\Microsoft\DirectX\UserGpuPreferences") else {
        return;
    };
    for exe in [java.to_path_buf(), java.with_file_name("javaw.exe")] {
        if exe.exists() {
            let name = exe.display().to_string();
            let cur: Option<String> = key.get_value(&name).ok();
            // nie nadpisuj, jeśli gracz sam ustawił coś w Windowsie
            if cur.is_none() {
                let _ = key.set_value(&name, &"GpuPreference=2;");
            }
        }
    }
}

#[cfg(not(windows))]
fn prefer_dedicated_gpu(_: &std::path::Path) {}
